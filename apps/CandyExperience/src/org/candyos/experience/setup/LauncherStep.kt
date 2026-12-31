package org.candyos.experience.setup

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Process
import android.util.Log
import android.widget.RadioButton
import android.widget.RadioGroup

/**
 * "Pick your launcher": every installed home app as a Holo radio row. The choice is
 * made the default Home app (RoleManager ROLE_HOME, the same call Settings' "Home
 * app" screen makes) when setup finishes.
 */
class LauncherStep(private val context: Context, private val group: RadioGroup) {

    private var homes: List<ResolveInfo> = emptyList()

    fun populate() {
        val pm = context.packageManager
        val selected = selectedPackage()
        homes = pm.queryIntentActivities(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                PackageManager.MATCH_DEFAULT_ONLY)
            .filter { it.activityInfo.packageName !in HIDDEN }
            .filter { it.activityInfo.packageName != context.packageName }
            .distinctBy { it.activityInfo.packageName }
            .sortedBy { it.loadLabel(pm).toString().lowercase() }
        group.removeAllViews()
        homes.forEachIndexed { i, info ->
            group.addView(RadioButton(context).apply {
                id = i + 1
                text = info.loadLabel(pm)
                textSize = 18f
                minHeight = (64 * context.resources.displayMetrics.density).toInt()
                val icon = info.loadIcon(pm)
                val size = (40 * context.resources.displayMetrics.density).toInt()
                icon.setBounds(0, 0, size, size)
                setCompoundDrawablesRelative(null, null, icon, null)
            })
        }
        val keep = homes.indexOfFirst { it.activityInfo.packageName == selected }
        if (keep >= 0) group.check(keep + 1) else if (homes.isNotEmpty()) group.check(1)
    }

    fun hasChoice() = homes.size > 1

    private fun selectedPackage(): String? {
        val checked = group.checkedRadioButtonId
        return if (checked > 0) homes.getOrNull(checked - 1)?.activityInfo?.packageName
        else null
    }

    /** Makes the picked launcher the default Home app. */
    fun apply() {
        val pkg = selectedPackage() ?: return
        val roles = context.getSystemService(RoleManager::class.java) ?: return
        try {
            roles.addRoleHolderAsUser(RoleManager.ROLE_HOME, pkg, 0, Process.myUserHandle(),
                context.mainExecutor) { ok: Boolean ->
                if (!ok) Log.w(TAG, "could not make $pkg the Home app")
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "could not make $pkg the Home app", e)
        }
    }

    companion object {
        private const val TAG = "CandySetupLauncher"
        // Settings' FallbackHome only covers boot; it is never a real choice.
        private val HIDDEN = setOf("com.android.settings", "com.android.provision")
    }
}
