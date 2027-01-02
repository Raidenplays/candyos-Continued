package org.candyos.experience.setup

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.ThemeManager
import android.util.Log
import android.widget.RadioButton
import android.widget.RadioGroup

/**
 * "Look": CandyOS's own theme (Candy Stripe: candy pink and gold, its icons, wallpapers
 * and the Candy Glow boot animation) or Android 4.4's classic Holo blue. CandyOS's is
 * applied through CyanogenMod 11's theme engine when setup finishes; Android 4.4 is the
 * system's own look, so it needs nothing. Either can be changed later in Themes.
 */
class ThemeStep(private val context: Context, private val group: RadioGroup,
        private val candyLabel: CharSequence, private val androidLabel: CharSequence) {

    fun populate() {
        if (group.childCount > 0) return
        val candyInstalled = isInstalled(CANDY_THEME)
        val dp = context.resources.displayMetrics.density
        group.addView(RadioButton(context).apply {
            id = ID_CANDY
            text = candyLabel
            textSize = 18f
            minHeight = (64 * dp).toInt()
            isEnabled = candyInstalled
        })
        group.addView(RadioButton(context).apply {
            id = ID_ANDROID
            text = androidLabel
            textSize = 18f
            minHeight = (64 * dp).toInt()
        })
        group.check(if (candyInstalled) ID_CANDY else ID_ANDROID)
    }

    /** Applies CandyOS's theme if it was picked. */
    fun apply() {
        if (group.checkedRadioButtonId != ID_CANDY || !isInstalled(CANDY_THEME)) return
        try {
            ThemeManager.get(context).requestThemeChange(CANDY_THEME)
        } catch (e: RuntimeException) {
            Log.w(TAG, "could not apply $CANDY_THEME", e)
        }
    }

    private fun isInstalled(pkg: String) = try {
        context.packageManager.getPackageInfo(pkg, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    companion object {
        private const val TAG = "CandySetupTheme"
        const val CANDY_THEME = "org.candyos.theme.candystripe"
        private const val ID_CANDY = 1
        private const val ID_ANDROID = 2
    }
}
