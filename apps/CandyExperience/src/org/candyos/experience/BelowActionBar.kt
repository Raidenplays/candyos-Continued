package org.candyos.experience

import android.app.Activity
import android.view.View
import android.view.ViewGroup

/**
 * Keeps an activity's content below its Holo action bar.
 *
 * The app targets the current SDK, so Android draws it edge to edge and the first row
 * of a screen could sit under the action bar (the Experience menu's first entry was
 * hidden). Whatever the window does, this measures how far the action bar reaches into
 * the content and pads the content by exactly that much.
 */
object BelowActionBar {
    fun apply(activity: Activity) {
        val content = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        val bar = activity.window.decorView.findViewById<View>(
            com.android.internal.R.id.action_bar_container)
        val basePadding = content.paddingTop
        val fix = {
            val barBottom = if (bar != null && bar.isShown) bottomInWindow(bar) else 0
            val contentTop = IntArray(2).also { content.getLocationInWindow(it) }[1]
            val overlap = (barBottom - contentTop).coerceAtLeast(0)
            if (content.paddingTop != basePadding + overlap) {
                content.setPadding(content.paddingLeft, basePadding + overlap,
                    content.paddingRight, content.paddingBottom)
            }
        }
        content.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> content.post(fix) }
        bar?.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> content.post(fix) }
        content.post(fix)
    }

    private fun bottomInWindow(v: View): Int {
        val loc = IntArray(2)
        v.getLocationInWindow(loc)
        return loc[1] + v.height
    }
}
