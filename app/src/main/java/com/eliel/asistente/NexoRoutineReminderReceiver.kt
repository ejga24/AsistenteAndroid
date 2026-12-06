package com.eliel.asistente

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object NexoRoutineReminders {
    private const val CHANNEL = "nexo_routine_reminders"
    private const val PREFS = "nexo_routine_reminder_schedule"
    private const val NOTIFICATION_ID = 31
    private const val URI_SCHEME = "nexo-routine"
    const val DUE_STEP = "com.eliel.asistente.action.ROUTINE_REMINDER"
    const val EXTRA_ID = "routine_id"

    fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return false
        val manager = context.getSystemService(NotificationManager::class.java)
        return NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    private fun bootCount(context: Context): Int =
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)

    private fun baseIntent(context: Context, id: String) =
        Intent(context, NexoRoutineReminderReceiver::class.java)
            .setAction(DUE_STEP)
            .setData(Uri.fromParts(URI_SCHEME, id, null))

    fun schedule(context: Context, id: String, minutes: Int): Boolean {
        if (!NexoRoutineStore.validId(id) || minutes !in 1..1440 || !canNotify(context)) return false
        if (NexoRoutineStore.all(context).none { it.id == id }) return false
        val boot = bootCount(context)
        if (boot < 0) return false
        val delay = minutes * 60_000L
        val due = System.currentTimeMillis() + delay
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val pi = PendingIntent.getBroadcast(
            context, 0, baseIntent(context, id), PendingIntent.FLAG_IMMUTABLE
        )
        return runCatching {
            context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + delay, pi
            )
            // Only a routine ID and schedule metadata are saved here, never its name or steps.
            prefs.edit().putLong(id, due).putInt(id + "_boot", boot).commit()
        }.getOrDefault(false).also { if (!it) cancel(context, id) }
    }

    fun pendingTime(context: Context, id: String): Long? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val whenMs = prefs.getLong(id, 0L)
        val expectedBoot = prefs.getInt(id + "_boot", -1)
        return whenMs.takeIf { it > 0L && expectedBoot >= 0 && expectedBoot == bootCount(context) }
    }

    fun cancel(context: Context, id: String) {
        if (!NexoRoutineStore.validId(id)) return
        PendingIntent.getBroadcast(
            context, 0, baseIntent(context, id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE
        )?.let {
            context.getSystemService(AlarmManager::class.java).cancel(it)
            it.cancel()
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(id).remove(id + "_boot").apply()
        NotificationManagerCompat.from(context).cancel(id, NOTIFICATION_ID)
    }

    fun showNotification(context: Context, id: String) {
        if (!NexoRoutineStore.validId(id) || pendingTime(context, id) == null) return
        cancel(context, id)
        if (!canNotify(context) || NexoRoutineStore.all(context).none { it.id == id }) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(
            CHANNEL, "Recordatorios de NEXO", NotificationManager.IMPORTANCE_DEFAULT
        ))
        val review = Intent(context, NexoAutomationActivity::class.java)
            .setData(Uri.fromParts(URI_SCHEME, id, null))
            .putExtra(EXTRA_ID, id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val content = PendingIntent.getActivity(
            context, 0, review, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Recordatorio de NEXO")
            .setContentText("Abre NEXO para revisar tu rutina.")
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setContentIntent(content)
            .setAutoCancel(true)
            .build()
        // Permission can be revoked between check and dispatch.
        runCatching { manager.notify(id, NOTIFICATION_ID, notification) }
    }
}

class NexoRoutineReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != NexoRoutineReminders.DUE_STEP) return
        val uri = intent.data ?: return
        if (uri.scheme != "nexo-routine") return
        NexoRoutineReminders.showNotification(context, uri.schemeSpecificPart ?: return)
    }
}
