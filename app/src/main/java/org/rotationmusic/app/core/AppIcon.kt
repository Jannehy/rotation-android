package org.rotationmusic.app.core

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * The icon on the home screen, in the colour of the app.
 *
 * Android has no call for this. Every colour is a launcher entry of its own in
 * the manifest, all of them open the same activity, and exactly one is switched on.
 */
object AppIcon {

    /** By accent; the first is the one that is on in a fresh installation. */
    private val entries = listOf("sunset", "mint", "violet", "ocean", "gold", "rose")

    /** The first keeps the name the app's only entry had up to 1.2, so an update leaves it where it is on the home screen. */
    private fun component(context: Context, id: String) = ComponentName(
        context.packageName,
        "org.rotationmusic.app." + if (id == entries.first()) "MainActivity" else id.replaceFirstChar { it.uppercase() } + "Icon",
    )

    /**
     * Puts the icon on that belongs to [accent]. Called as the app leaves the
     * screen: the home screen draws itself anew after a change, and the app
     * loses its place among the recent ones.
     */
    fun wear(context: Context, accent: String) {
        if (accent !in entries) return
        val manager = context.packageManager
        fun isOn(id: String) = when (manager.getComponentEnabledSetting(component(context, id))) {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> id == entries.first()
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            else -> false
        }
        fun turn(id: String, on: Boolean) {
            if (isOn(id) == on) return
            val state = if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            manager.setComponentEnabledSetting(component(context, id), state, PackageManager.DONT_KILL_APP)
        }
        // The new one first: there is no moment without a way into the app.
        runCatching {
            turn(accent, true)
            entries.forEach { if (it != accent) turn(it, false) }
        }
    }
}
