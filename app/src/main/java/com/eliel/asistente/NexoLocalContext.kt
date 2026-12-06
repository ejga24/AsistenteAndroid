package com.eliel.asistente

import android.app.KeyguardManager
import android.content.Context

internal object NexoLocalContext {
    private const val PREFS = "nexo_context_consent"
    private const val OPT_IN = "enabled"
    private const val LAST_APP = "conversation.last_allowed_app.v1"

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(OPT_IN, false)

    @Synchronized
    fun setEnabled(context: Context, enabled: Boolean) {
        if (isEnabled(context) != enabled) {
            // Neither opting in nor out restores a previously retained context.
            clear(context)
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(OPT_IN, enabled).apply()
        }
    }

    @Synchronized
    fun clear(context: Context) {
        NexoPrivateStore.remove(context, LAST_APP)
    }

    fun isReopenRequest(command: String): Boolean = NexoContextPolicy.isReopenRequest(command)

    @Synchronized
    fun recordOpenedApp(context: Context, packageName: String) {
        if (!isEnabled(context) || !isUnlocked(context)) return
        val record = NexoContextPolicy.encode(packageName, System.currentTimeMillis())
        if (record == null || !NexoPrivateStore.putString(context, LAST_APP, record)) {
            // Never interpret "same app" as an older allowed app after a new app opens.
            clear(context)
        }
    }

    @Synchronized
    fun lastOpenedApp(context: Context): NexoContextPolicy.KnownApp? {
        if (!isEnabled(context) || !isUnlocked(context)) return null
        val record = NexoPrivateStore.getString(context, LAST_APP) ?: return null
        return NexoContextPolicy.resolve(record, System.currentTimeMillis())
            .also { if (it == null) clear(context) }
    }

    private fun isUnlocked(context: Context): Boolean =
        context.getSystemService(KeyguardManager::class.java)?.isDeviceLocked == false
}
