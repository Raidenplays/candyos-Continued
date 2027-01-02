package org.candyos.experience.setup

import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.ScanResult
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiManager
import android.text.InputType
import android.util.Log
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import org.candyos.experience.R

/**
 * The setup's own Wi-Fi list, in 4.4's SetupWizardWifiTheme look: one Holo row per
 * network (name, security and signal underneath), tap to join, a password dialog for
 * secured networks. It replaces the jump into Android 17's Wi-Fi settings page.
 *
 * Joining uses WifiManager.connect, the same system API Settings uses; the app is
 * platform-signed, so it holds NETWORK_SETTINGS (which also lifts the location
 * requirement on scan results).
 */
class WifiStep(private val context: Context, private val rows: LinearLayout,
        private val onChanged: () -> Unit) {

    private val wifi = context.getSystemService(WifiManager::class.java)
    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            refresh()
            onChanged()
        }
    }

    fun start() {
        if (wifi == null) return
        if (!registered) {
            val filter = IntentFilter().apply {
                addAction(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
                addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION)
                addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            }
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            registered = true
        }
        try {
            if (!wifi.isWifiEnabled) {
                @Suppress("DEPRECATION")
                wifi.setWifiEnabled(true)
            }
            @Suppress("DEPRECATION")
            wifi.startScan()
        } catch (e: RuntimeException) {
            Log.w(TAG, "could not start a Wi-Fi scan", e)
        }
        refresh()
    }

    fun stop() {
        if (registered) {
            context.unregisterReceiver(receiver)
            registered = false
        }
    }

    private fun refresh() {
        rows.removeAllViews()
        val results: List<ScanResult> = try {
            wifi?.scanResults.orEmpty()
        } catch (e: SecurityException) {
            Log.w(TAG, "no access to scan results", e)
            emptyList()
        }
        @Suppress("DEPRECATION")
        val connectedSsid = wifi?.connectionInfo?.ssid?.removeSurrounding("\"")
        // One row per network name, strongest access point first.
        val networks = results
            .filter { ssidOf(it).isNotBlank() }
            .groupBy { ssidOf(it) }
            .map { (_, aps) -> aps.maxByOrNull { it.level }!! }
            .sortedWith(compareByDescending<ScanResult> { ssidOf(it) == connectedSsid }
                .thenByDescending { it.level })
        if (networks.isEmpty()) {
            rows.addView(TextView(context).apply {
                setText(if (wifi?.isWifiEnabled == true) R.string.setup_wifi_scanning
                        else R.string.setup_wifi_turning_on)
                setTextAppearance(android.R.style.TextAppearance_Holo_Medium)
                setPadding(0, dp(16), 0, dp(16))
            })
            return
        }
        for (ap in networks) {
            val ssid = ssidOf(ap)
            val secured = isSecured(ap)
            val connected = ssid == connectedSsid
            rows.addView(row(ssid, summary(ap, secured, connected)) {
                if (connected) return@row
                if (secured) askPassword(ssid, ap) else join(ssid, null, ap)
            })
            rows.addView(divider())
        }
    }

    private fun summary(ap: ScanResult, secured: Boolean, connected: Boolean): String {
        val bars = WifiManager.calculateSignalLevel(ap.level, 4)
        val signal = context.resources.getStringArray(R.array.setup_wifi_signal)[bars]
        return when {
            connected -> context.getString(R.string.setup_wifi_connected)
            secured -> context.getString(R.string.setup_wifi_secured, securityName(ap), signal)
            else -> context.getString(R.string.setup_wifi_open, signal)
        }
    }

    private fun askPassword(ssid: String, ap: ScanResult) {
        val field = EditText(context).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setHint(R.string.setup_wifi_password)
            setSingleLine(true)
        }
        val frame = LinearLayout(context).apply {
            setPadding(dp(16), dp(8), dp(16), 0)
            addView(field, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        @Suppress("DEPRECATION") AlertDialog.Builder(context, AlertDialog.THEME_HOLO_DARK)
            .setTitle(ssid)
            .setView(frame)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.setup_wifi_connect) { _, _ ->
                join(ssid, field.text.toString(), ap)
            }
            .show()
    }

    @Suppress("DEPRECATION")
    private fun join(ssid: String, password: String?, ap: ScanResult) {
        val config = WifiConfiguration().apply {
            SSID = "\"" + ssid + "\""
            when {
                password == null -> setSecurityParams(WifiConfiguration.SECURITY_TYPE_OPEN)
                isSae(ap) && !ap.capabilities.contains("PSK") -> {
                    setSecurityParams(WifiConfiguration.SECURITY_TYPE_SAE)
                    preSharedKey = "\"" + password + "\""
                }
                ap.capabilities.contains("WEP") -> {
                    setSecurityParams(WifiConfiguration.SECURITY_TYPE_WEP)
                    wepKeys[0] = "\"" + password + "\""
                }
                else -> {
                    setSecurityParams(WifiConfiguration.SECURITY_TYPE_PSK)
                    preSharedKey = "\"" + password + "\""
                }
            }
        }
        try {
            wifi?.connect(config, null)
        } catch (e: RuntimeException) {
            Log.w(TAG, "could not join $ssid", e)
        }
    }

    private fun row(title: String, summary: String, onClick: () -> Unit): View {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(64)
            setPadding(0, dp(8), 0, dp(8))
            isClickable = true
            val attrs = context.obtainStyledAttributes(
                intArrayOf(android.R.attr.selectableItemBackground))
            background = attrs.getDrawable(0)
            attrs.recycle()
            setOnClickListener { onClick() }
        }
        box.addView(TextView(context).apply {
            text = title
            setTextAppearance(android.R.style.TextAppearance_Holo_Medium)
            setSingleLine(true)
        })
        box.addView(TextView(context).apply {
            text = summary
            setTextAppearance(android.R.style.TextAppearance_Holo_Small)
            setTextColor(context.getColor(R.color.setup_text_dim))
        })
        return box
    }

    private fun divider() = View(context).apply {
        setBackgroundColor(context.getColor(R.color.setup_divider))
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
    }

    private fun dp(v: Int) = (v * context.resources.displayMetrics.density).toInt()

    companion object {
        private const val TAG = "CandySetupWifi"

        @Suppress("DEPRECATION")
        private fun ssidOf(ap: ScanResult): String = ap.SSID ?: ""

        private fun isSae(ap: ScanResult) = ap.capabilities.contains("SAE")

        private fun isSecured(ap: ScanResult) = ap.capabilities.let {
            it.contains("WEP") || it.contains("PSK") || it.contains("SAE") || it.contains("EAP")
        }

        private fun securityName(ap: ScanResult) = ap.capabilities.let {
            when {
                it.contains("EAP") -> "802.1x EAP"
                it.contains("SAE") && !it.contains("PSK") -> "WPA3"
                it.contains("WPA2") || it.contains("RSN") -> "WPA2 PSK"
                it.contains("WPA") -> "WPA PSK"
                it.contains("WEP") -> "WEP"
                else -> "PSK"
            }
        }
    }
}
