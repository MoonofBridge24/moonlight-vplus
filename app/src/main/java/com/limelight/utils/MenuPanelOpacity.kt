package com.limelight.utils

import android.content.Context
import android.graphics.drawable.Drawable
import android.view.View
import com.limelight.gamemenu.GameMenuRenderingProfile
import com.limelight.preferences.PreferenceConfiguration
import java.lang.ref.WeakReference
import kotlin.math.roundToInt

/**
 * One transparency rule for every crown surface drawn on top of the stream.
 *
 * The V+ menu window already scales its own alpha from "Game menu opacity", but the
 * panels it opens (key editing, configuration picking, floating bars, popovers) drew
 * their own fully opaque backdrops, so the same setting looked inconsistent. This
 * holder applies the same multiplier to the **backdrop** of those panels: text, icons
 * and accents keep full contrast, only the glass behind them fades.
 *
 * Low-end devices stay opaque for the same reason the menu window does: a translucent
 * layer above a live SurfaceView forces GPU composition every frame.
 */
object MenuPanelOpacity {

    /** Drawables already scaled, so a live slider move can update open panels. */
    private val tracked = ArrayList<WeakReference<Drawable>>()

    /** Opacity percent as currently stored in preferences. */
    fun percent(context: Context): Int =
        PreferenceConfiguration.readPreferences(context).gameMenuOpacity

    /** Multiplier in 0f..1f for the current menu opacity, 1f on low-end devices. */
    fun factor(context: Context, percent: Int = percent(context)): Float =
        GameMenuRenderingProfile.from(context).windowAlpha(percent)

    fun alpha(context: Context, percent: Int = percent(context)): Int =
        (factor(context, percent) * 255f).roundToInt().coerceIn(0, 255)

    /**
     * Scales [drawable] and returns it. The drawable is mutated first: crown panels share
     * one ConstantState per resource, so setting alpha on the raw instance would leak the
     * value into every other panel inflated afterwards.
     */
    fun scale(drawable: Drawable?, context: Context, percent: Int = percent(context)): Drawable? {
        val target = drawable?.mutate() ?: return null
        target.alpha = alpha(context, percent)
        return target
    }

    /** Scales a drawable and keeps it in the live-refresh list. */
    fun track(drawable: Drawable?, context: Context, percent: Int = percent(context)) {
        val target = scale(drawable, context, percent) ?: return
        synchronized(tracked) {
            tracked.removeAll { ref -> ref.get()?.let { it === target } ?: true }
            tracked.add(WeakReference(target))
        }
    }

    /** Scales the backdrop already installed on [view] (background resource or XML drawable). */
    fun trackBackground(view: View, context: Context, percent: Int = percent(context)) {
        track(view.background, context, percent)
    }

    /** Re-applies the multiplier to every tracked backdrop; used while the slider moves. */
    fun refreshAll(context: Context, percent: Int = percent(context)) {
        val value = alpha(context, percent)
        synchronized(tracked) {
            tracked.removeAll { it.get() == null }
            tracked.forEach { it.get()?.alpha = value }
        }
    }

    /**
     * Drops a backdrop from the list and restores full opacity.
     *
     * The V+ menu fades its own window, so scaling its panel glass too would dim it twice
     * and drift away from the value the slider shows.
     */
    fun forget(drawable: Drawable?) {
        val target = drawable?.mutate() ?: return
        target.alpha = 255
        synchronized(tracked) {
            tracked.removeAll { ref -> ref.get()?.let { it === target } ?: true }
        }
    }
}
