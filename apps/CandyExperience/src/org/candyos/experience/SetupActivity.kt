package org.candyos.experience

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.ArrayAdapter
import android.widget.Spinner
import android.widget.AdapterView
import android.widget.Toast
import android.widget.ViewFlipper
import android.app.KeyguardManager
import android.hardware.biometrics.BiometricManager
import com.android.internal.app.LocalePicker
import org.candyos.experience.setup.LauncherStep
import org.candyos.experience.setup.WifiStep

class SetupActivity : Activity() {

    private lateinit var flipper: ViewFlipper
    private lateinit var back: Button
    private lateinit var next: Button
    private lateinit var networkIcon: ImageView
    private lateinit var networkStatus: TextView
    private lateinit var lockStatus: TextView
    private var appRows: Map<String, android.widget.CheckBox> = emptyMap()
    private var playRows: Map<String, android.widget.CheckBox> = emptyMap()
    private lateinit var wifiStep: WifiStep
    private lateinit var launcherStep: LauncherStep
    private lateinit var themeStep: org.candyos.experience.setup.ThemeStep
    private lateinit var ownerStep: org.candyos.experience.setup.OwnerStep

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // The wizard runs exactly once per data image, tracked by a private
        // flag rather than DEVICE_PROVISIONED: the emulator products ship
        // com.android.sdksetup (device/generic/goldfish), whose HOME
        // activity auto-provisions the device at boot before this wizard
        // can run - on a fresh boot it has already set DEVICE_PROVISIONED,
        // so gating on it would bounce straight to the menu and the OTE
        // would never show. The flag is written in finishSetup; if this
        // activity is reached with the flag set, it is a stale HOME
        // resolution (or a manual component re-enable): the wizard is
        // done, the menu is the app.
        if (getSharedPreferences(PREFS_SETUP, MODE_PRIVATE)
                .getBoolean(KEY_SETUP_COMPLETE, false)) {
            startActivity(Intent(this, MenuActivity::class.java))
            finish()
            return
        }

        // The wizard runs exactly once per device: pin the Google-services
        // preloads off until the user opts in on the play step (they boot
        // enabled straight out of the image).
        PlayConfig.ensureFreshDefaults(this)

        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
        setContentView(R.layout.setup_activity)

        flipper = requireViewById(R.id.steps)
        back = requireViewById(R.id.back)
        next = requireViewById(R.id.next)
        networkIcon = requireViewById(R.id.network_icon)
        networkStatus = requireViewById(R.id.network_status)
        lockStatus = requireViewById(R.id.setup_lock_status)

        applyKitKatProportions()
        setUpLanguagePicker()
        requireViewById<View>(R.id.start).setOnClickListener {
            flipper.showNext()
            updateChrome()
        }

        // The setup's own Holo Wi-Fi list (no jump into Android 17's Wi-Fi page)
        wifiStep = WifiStep(this, requireViewById(R.id.wifi_rows)) { updateNetworkStatus() }
        launcherStep = LauncherStep(this, requireViewById(R.id.launcher_rows))
        themeStep = org.candyos.experience.setup.ThemeStep(this, requireViewById(R.id.theme_rows),
                getText(R.string.setup_theme_candy), getText(R.string.setup_theme_android))
        ownerStep = org.candyos.experience.setup.OwnerStep(this,
                requireViewById(R.id.owner_photo),
                requireViewById(R.id.owner_first_name),
                requireViewById(R.id.owner_last_name),
                requireViewById(R.id.owner_take_photo),
                requireViewById(R.id.owner_choose_photo))
        setUpLockStep()

        back.setOnClickListener {
            if (flipper.displayedChild > 0) {
                flipper.showPrevious()
                updateChrome()
            } else {
                moveTaskToBack(true)
            }
        }
        next.setOnClickListener {
            if (flipper.displayedChild < flipper.childCount - 1) {
                flipper.showNext()
                updateChrome()
            } else {
                finishSetup()
            }
        }

        appRows = AppsConfig.addRows(this, requireViewById(R.id.apps_rows))
        playRows = PlayConfig.addRows(this, requireViewById(R.id.play_rows))
        updateChrome()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        }
    }

    override fun onResume() {
        super.onResume()
        appRows = AppsConfig.addRows(this, requireViewById(R.id.apps_rows))
        if (::flipper.isInitialized) {
            playRows = PlayConfig.addRows(this, requireViewById(R.id.play_rows))
            updateNetworkStatus()
            updateLockStatus()
            if (flipper.displayedChild == STEP_NETWORK) wifiStep.start()
        }
    }

    override fun onPause() {
        super.onPause()
        if (::wifiStep.isInitialized) wifiStep.stop()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        back.performClick()
    }

    /**
     * 4.4's setup proportions (AOSP 4.4 Settings WifiSettings.ProportionalOuterFrame):
     * 5% side margins, and each page title sits at the bottom of the top 15% of
     * the screen.
     */
    private fun applyKitKatProportions() {
        val metrics = resources.displayMetrics
        val side = (metrics.widthPixels *
            resources.getFraction(R.dimen.setup_border_width, 1, 1)).toInt()
        val titleHeight = (metrics.heightPixels *
            resources.getFraction(R.dimen.setup_title_height, 1, 1)).toInt()
        flipper.setPaddingRelative(side, 0, side, 0)
        for (i in 0 until flipper.childCount) {
            flipper.getChildAt(i).findViewWithTag<TextView>("setup_header")?.minHeight = titleHeight
        }
    }

    /** KitKat's welcome screen language list: the system's locales, current one selected. */
    private fun setUpLanguagePicker() {
        val spinner = requireViewById<Spinner>(R.id.language)
        val current = resources.configuration.locales[0]
        // Platform API: CandyOS Experience is a platform app. If the list is ever
        // unavailable, show the current language rather than failing the wizard.
        val locales: List<Pair<String, java.util.Locale>> = try {
            LocalePicker.getAllAssetLocales(this, false).map { it.label to it.locale }
        } catch (e: LinkageError) {
            listOf(current.getDisplayName(current) to current)
        }
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item,
            locales.map { it.first })
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinner.adapter = adapter
        val selected = locales.indexOfFirst { it.second == current }
            .takeIf { it >= 0 } ?: locales.indexOfFirst { it.second.language == current.language }
        if (selected >= 0) spinner.setSelection(selected, false)
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                val locale = locales[pos].second
                if (locale != resources.configuration.locales[0]) {
                    try {
                        // Restarts this activity in the new language, as 4.4 did.
                        LocalePicker.updateLocale(locale)
                    } catch (e: SecurityException) {
                        Toast.makeText(this@SetupActivity, e.message, Toast.LENGTH_SHORT).show()
                    } catch (e: LinkageError) {
                        Toast.makeText(this@SetupActivity, e.message, Toast.LENGTH_SHORT).show()
                    }
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    /** Screen lock and fingerprint, through Settings' own setup screens. */
    private fun setUpLockStep() {
        val fingerprint = requireViewById<Button>(R.id.setup_fingerprint)
        val hasFingerprint = packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
        if (!hasFingerprint) {
            fingerprint.visibility = View.GONE
            requireViewById<View>(R.id.setup_fingerprint_divider).visibility = View.GONE
        }
        fingerprint.setOnClickListener {
            launchSetup(Intent(ACTION_FINGERPRINT_SETUP).setPackage(SETTINGS))
        }
        requireViewById<Button>(R.id.setup_screen_lock).setOnClickListener {
            launchSetup(Intent(ACTION_SETUP_LOCK_SCREEN).setPackage(SETTINGS))
        }
        updateLockStatus()
    }

    private fun launchSetup(intent: Intent) {
        // Settings shows its setup-wizard versions of these screens for a setup flow.
        intent.putExtra(EXTRA_IS_SETUP_FLOW, true).putExtra(EXTRA_IS_FIRST_RUN, true)
        try {
            startActivity(intent)
        } catch (e: RuntimeException) {
            Toast.makeText(this, e.message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateLockStatus() {
        val secure = getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
        val enrolled = packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT) &&
            try {
                getSystemService(BiometricManager::class.java)
                    ?.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
                    BiometricManager.BIOMETRIC_SUCCESS
            } catch (e: SecurityException) {
                false
            }
        lockStatus.setText(when {
            secure && enrolled -> R.string.setup_lock_status_fingerprint
            secure -> R.string.setup_lock_status_set
            else -> R.string.setup_lock_status_none
        })
    }

    private fun updateChrome() {
        val step = flipper.displayedChild
        // Every page, the welcome page too, has the plain Holo button bar along the
        // bottom; the welcome page has only its Start button (nothing to go back to).
        requireViewById<View>(R.id.button_bar).visibility = View.VISIBLE
        back.visibility = if (step == 0) View.INVISIBLE else View.VISIBLE
        if (step == 0 || step == flipper.childCount - 1) {
            next.setText(R.string.start_label)
        } else {
            next.setText(R.string.next_label)
        }
        if (step == STEP_NETWORK) wifiStep.start() else wifiStep.stop()
        when (step) {
            STEP_NETWORK -> updateNetworkStatus()
            STEP_LAUNCHER -> launcherStep.populate()
            STEP_THEME -> themeStep.populate()
            STEP_LOCK -> updateLockStatus()
            STEP_APPS -> appRows = AppsConfig.addRows(this, requireViewById(R.id.apps_rows))
            STEP_PLAY -> playRows = PlayConfig.addRows(this, requireViewById(R.id.play_rows))
        }
    }

    private fun updateNetworkStatus() {
        val cm = getSystemService(ConnectivityManager::class.java)
        val network = cm?.activeNetwork
        val info = network?.let { cm.getNetworkInfo(it) }
        if (info != null && info.isConnected) {
            val name = info.extraInfo?.takeIf { it.isNotBlank() } ?: info.typeName
            networkStatus.text = getString(R.string.setup_network_connected, name)
            networkIcon.setImageResource(R.drawable.ic_wifi_on)
        } else {
            networkStatus.setText(R.string.setup_network_not_connected)
            networkIcon.setImageResource(R.drawable.ic_wifi_off)
        }
    }

    @Deprecated("Activity result API kept for the plain framework Activity")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (::ownerStep.isInitialized && ownerStep.onActivityResult(requestCode, resultCode, data)) {
            return
        }
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
    }

    private fun finishSetup() {
        // Mark setup done first: if applying a choice below fails, the phone must still
        // count as set up (a half-provisioned phone keeps the shade, Home and the lock
        // screen in their setup-time limits).
        Settings.Global.putInt(contentResolver, Settings.Global.DEVICE_PROVISIONED, 1)
        Settings.Secure.putInt(contentResolver, Settings.Secure.USER_SETUP_COMPLETE, 1)
        // Android 12+ also tracks the "personalization" part of setup (10 = complete).
        Settings.Secure.putInt(contentResolver, "user_setup_personalization_state", 10)

        for ((what, step) in listOf<Pair<String, () -> Unit>>(
                "owner" to { ownerStep.apply() },
                "launcher" to { launcherStep.apply() },
                "theme" to { themeStep.apply() },
                "apps" to { AppsConfig.applySelections(this, appRows) },
                "play" to { PlayConfig.applySelections(this, playRows) })) {
            try {
                step()
            } catch (e: RuntimeException) {
                android.util.Log.e("CandySetup", "applying the $what choice failed", e)
            }
        }

        // Pin the once-per-data-image wizard flag synchronously (commit, not
        // apply): nothing else may observe the wizard as unfinished after
        // this point, even if the process is killed right after.
        getSharedPreferences(PREFS_SETUP, MODE_PRIVATE).edit()
            .putBoolean(KEY_SETUP_COMPLETE, true)
            .commit()

        // Retire the wizard: with DEVICE_PROVISIONED set this component must
        // stop answering HOME, or the system resolves Home straight back into
        // the finished wizard (the reported reopen bug). Disabling our own
        // setup activity is what the stock SUWs do post-provisioning too; the
        // MenuActivity (the drawer entry) carries the app from here on.
        packageManager.setComponentEnabledSetting(
            ComponentName(this, SetupActivity::class.java),
            android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            android.content.pm.PackageManager.DONT_KILL_APP)

        // Land on the Launcher - the menu is only reached when the user
        // explicitly opens CandyOS Experience from the drawer afterwards.
        finishAndRemoveTask()
    }

    companion object {
        private const val PREFS_SETUP = "candy_setup"
        private const val KEY_SETUP_COMPLETE = "setup_complete"
        private const val STEP_NETWORK = 1
        private const val STEP_OWNER = 2
        private const val STEP_LOCK = 3
        private const val STEP_LAUNCHER = 4
        private const val STEP_THEME = 5
        private const val STEP_APPS = 6
        private const val STEP_PLAY = 7
        private const val SETTINGS = "com.android.settings"
        private const val ACTION_FINGERPRINT_SETUP = "android.settings.FINGERPRINT_SETUP"
        private const val ACTION_SETUP_LOCK_SCREEN = "com.android.settings.SETUP_LOCK_SCREEN"
        private const val EXTRA_IS_SETUP_FLOW = "isSetupFlow"
        private const val EXTRA_IS_FIRST_RUN = "firstRun"
    }
}