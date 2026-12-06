package com.eliel.asistente

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.view.WindowManager

enum class NexoMode(val id: String, val displayName: String) {
    NORMAL("normal", "Normal"),
    CAR("car", "Modo carro"),
    HOME("home", "Casa"),
    WORK("work", "Trabajo"),
    KIOSK("kiosk", "Kiosco");

    companion object {
        fun fromId(id: String?): NexoMode = entries.firstOrNull { it.id == id } ?: NORMAL
    }
}

object NexoModeManager {
    private const val PREFS = "nexo_modes"
    private const val KEY_CURRENT = "current_mode"
    private const val KEY_BEFORE_CAR = "before_bluetooth_car"
    private const val KEY_BEFORE_KIOSK = "before_kiosk"

    private fun preferences(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun current(context: Context): NexoMode =
        NexoMode.fromId(preferences(context).getString(KEY_CURRENT, null))

    fun set(context: Context, mode: NexoMode) {
        val previous = current(context)
        val editor = preferences(context).edit().remove(KEY_BEFORE_CAR)
        if (mode == NexoMode.KIOSK && previous != NexoMode.KIOSK) {
            val restore = if (previous == NexoMode.CAR) {
                NexoMode.fromId(preferences(context).getString(KEY_BEFORE_CAR, NexoMode.CAR.id))
            } else previous
            editor.putString(KEY_BEFORE_KIOSK, restore.id)
        } else if (mode != NexoMode.KIOSK) {
            editor.remove(KEY_BEFORE_KIOSK)
        }
        save(context, editor, previous, mode)
    }

    fun exitKiosk(context: Context) {
        if (current(context) != NexoMode.KIOSK) return
        val previous = NexoMode.fromId(preferences(context).getString(KEY_BEFORE_KIOSK, null))
        set(context, if (previous == NexoMode.KIOSK) NexoMode.NORMAL else previous)
    }

    fun enterAutomaticCarMode(context: Context): Boolean {
        val previous = current(context)
        if (!canSwitchToCar(previous)) return false
        if (previous != NexoMode.CAR) {
            save(context, preferences(context).edit().putString(KEY_BEFORE_CAR, previous.id),
                previous, NexoMode.CAR)
        }
        return true
    }

    fun exitAutomaticCarMode(context: Context) {
        val prefs = preferences(context)
        val previous = prefs.getString(KEY_BEFORE_CAR, null) ?: return
        save(context, prefs.edit().remove(KEY_BEFORE_CAR), current(context),
            if (current(context) == NexoMode.CAR) NexoMode.fromId(previous) else current(context))
    }

    internal fun canSwitchToCar(mode: NexoMode): Boolean = mode != NexoMode.WORK && mode != NexoMode.KIOSK

    private fun save(
        context: Context,
        editor: SharedPreferences.Editor,
        previous: NexoMode,
        mode: NexoMode
    ) {
        editor.putString(KEY_CURRENT, mode.id).apply()
        if (previous != mode) NexoActionLog.add(context, "Modo", mode.displayName)
    }

    fun observe(context: Context, onChange: (NexoMode) -> Unit): AutoCloseable {
        val prefs = preferences(context)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_CURRENT) onChange(current(context))
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        return AutoCloseable { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun applyWindowProfile(activity: Activity, mode: NexoMode = current(activity)) {
        if (mode == NexoMode.CAR) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        activity.window.attributes = activity.window.attributes.apply {
            screenBrightness = if (mode == NexoMode.CAR) 0.85f
                else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
    }

    fun isProductionEnabled(mode: NexoMode): Boolean = mode in NexoMode.entries
}
