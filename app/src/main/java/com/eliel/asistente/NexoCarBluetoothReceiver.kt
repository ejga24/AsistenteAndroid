package com.eliel.asistente

import android.Manifest
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.util.Locale

object NexoCarBluetooth {
    data class Device(val address: String, val label: String)

    private const val PREFS = "nexo_car_bluetooth"
    private const val KEY_ADDRESS = "selected_address"
    private const val KEY_LABEL = "selected_label"
    private const val KEY_CONNECTED = "connection_seen"
    private const val KEY_BOOT = "boot_count"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun selected(context: Context): Device? {
        val prefs = prefs(context)
        val address = prefs.getString(KEY_ADDRESS, null) ?: return null
        return Device(address, prefs.getString(KEY_LABEL, null) ?: "Carro")
    }

    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun pairedDevices(context: Context): List<Device> {
        if (!hasPermission(context)) return emptyList()
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
        return try {
            adapter.bondedDevices.map { device ->
                // Include a short suffix to distinguish two matching names, never show the full ID.
                val address = device.address
                val suffix = address.takeLast(5)
                val label = device.name?.trim().orEmpty().ifBlank { "Dispositivo sin nombre" }
                Device(address, "$label · $suffix")
            }.sortedBy { it.label.lowercase(Locale.ROOT) }
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    fun select(context: Context, device: Device) {
        if (selected(context)?.address != device.address) {
            clear(context)
        }
        prefs(context).edit().putString(KEY_ADDRESS, device.address)
            .putString(KEY_LABEL, device.label).apply()
    }

    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
        NexoModeManager.exitAutomaticCarMode(context)
        NexoCarBluetoothReceiver.dismissNotification(context)
    }

    internal fun resetConnection(context: Context) {
        prefs(context).edit().remove(KEY_CONNECTED).apply()
        NexoModeManager.exitAutomaticCarMode(context)
        NexoCarBluetoothReceiver.dismissNotification(context)
    }

    internal fun isRadioGoingOff(state: Int): Boolean =
        state == BluetoothAdapter.STATE_TURNING_OFF || state == BluetoothAdapter.STATE_OFF

    @SuppressLint("MissingPermission")
    fun reconcileBoot(context: Context) {
        reconcileBootMarker(context)
        if (selected(context) == null) return
        val usable = hasPermission(context) && try {
            context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
        } catch (_: SecurityException) {
            false
        }
        if (!usable) resetConnection(context)
    }

    private fun reconcileBootMarker(context: Context) {
        val prefs = prefs(context)
        val boot = try {
            Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
        } catch (_: SecurityException) {
            -1
        }
        if (boot >= 0 && prefs.getInt(KEY_BOOT, -1) != boot) {
            prefs.edit().putInt(KEY_BOOT, boot).apply()
            resetConnection(context)
        }
    }

    internal fun updateConnection(context: Context, address: String, connected: Boolean): Event {
        val selected = selected(context) ?: return Event.IGNORE
        if (selected.address != address) return Event.IGNORE
        reconcileBootMarker(context)
        val prefs = prefs(context)
        val event = nextEvent(selected.address, address, prefs.getBoolean(KEY_CONNECTED, false), connected)
        when (event) {
            Event.CONNECTED -> prefs.edit().putBoolean(KEY_CONNECTED, true).apply()
            Event.DISCONNECTED -> prefs.edit().remove(KEY_CONNECTED).apply()
            Event.IGNORE -> Unit
        }
        return event
    }

    internal fun stillConnected(context: Context, address: String): Boolean =
        selected(context)?.address == address && prefs(context).getBoolean(KEY_CONNECTED, false)

    internal enum class Event { IGNORE, CONNECTED, DISCONNECTED }

    internal fun nextEvent(selected: String?, received: String, seenConnected: Boolean, nowConnected: Boolean): Event =
        when {
            selected == null || selected != received || seenConnected == nowConnected -> Event.IGNORE
            nowConnected -> Event.CONNECTED
            else -> Event.DISCONNECTED
        }
}

/** Receives only protected system Bluetooth broadcasts, guarded by a system-only sender permission. */
class NexoCarBluetoothReceiver : BroadcastReceiver() {
    companion object {
        private const val CHANNEL = "nexo_car_mode"
        private const val NOTIFICATION_ID = 2040
        private const val GREETING =
            "Bienvenido, Eliel, ¿cómo estás? ¿En qué te puedo ayudar el día de hoy? ¿Quieres que te abra Waze o Uber?"

        internal fun dismissNotification(context: Context) {
            context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
            val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
            if (NexoCarBluetooth.isRadioGoingOff(state)) {
                NexoCarBluetooth.resetConnection(context)
            }
            return
        }
        val connected = when (intent.action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> true
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> false
            else -> return
        }
        if (!NexoCarBluetooth.hasPermission(context)) {
            NexoCarBluetooth.resetConnection(context)
            return
        }
        val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        else intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
        val address = device?.address ?: return
        if (NexoCarBluetooth.selected(context)?.address != address) return
        if (connected) {
            val bonded = try {
                device.bondState == BluetoothDevice.BOND_BONDED
            } catch (_: SecurityException) {
                false
            }
            // A rejected event must not leave a false "already connected" marker.
            if (!bonded || !NexoSkillPolicy.isEnabled(context, "modes") ||
                !NexoModeManager.canSwitchToCar(NexoModeManager.current(context))) return
        }

        when (NexoCarBluetooth.updateConnection(context, address, connected)) {
            NexoCarBluetooth.Event.IGNORE -> return
            NexoCarBluetooth.Event.DISCONNECTED -> {
                NexoModeManager.exitAutomaticCarMode(context)
                dismissNotification(context)
            }
            NexoCarBluetooth.Event.CONNECTED -> {
                if (!NexoModeManager.enterAutomaticCarMode(context)) return
                // No automatic app launching, lock bypass, app focus, or volume change.
                notifyDriver(context)
                val audio = context.getSystemService(AudioManager::class.java) ?: return
                val locked = context.getSystemService(KeyguardManager::class.java)?.isDeviceLocked != false
                if (!locked && !audio.isMusicActive && audio.mode == AudioManager.MODE_NORMAL &&
                    NexoVoiceState.isEnabled(context)
                ) {
                    speakOnce(context.applicationContext, address, goAsync())
                }
            }
        }
    }

    private fun notifyDriver(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Modo carro", NotificationManager.IMPORTANCE_LOW))
        val tap = PendingIntent.getActivity(context, NOTIFICATION_ID, Intent(context, ModesActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val publicVersion = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_nexo_launcher)
            .setContentTitle("Modo carro activado")
            .build()
        manager.notify(NOTIFICATION_ID, NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_nexo_launcher)
            .setContentTitle("Modo carro activado")
            .setContentText("Abre NEXO para elegir Waze o Uber.")
            .setStyle(NotificationCompat.BigTextStyle().bigText(GREETING))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build())
    }

    private fun speakOnce(context: Context, address: String, result: PendingResult) {
        val handler = Handler(Looper.getMainLooper())
        var engine: TextToSpeech? = null
        var finished = false
        val finish = object : Runnable {
            override fun run() {
                if (finished) return
                finished = true
                handler.removeCallbacks(this)
                engine?.stop()
                engine?.shutdown()
                result.finish()
            }
        }
        // The broadcast's async work is bounded; the notification remains if TTS can't initialize.
        handler.postDelayed(finish, 9_000)
        engine = try {
            TextToSpeech(context) { status ->
                handler.post {
                    if (finished) return@post
                    val tts = engine
                    val audio = context.getSystemService(AudioManager::class.java)
                    val locked = context.getSystemService(KeyguardManager::class.java)?.isDeviceLocked != false
                    if (status != TextToSpeech.SUCCESS || tts == null || audio == null || audio.isMusicActive ||
                        audio.mode != AudioManager.MODE_NORMAL || locked || !NexoVoiceState.isEnabled(context) ||
                        NexoModeManager.current(context) != NexoMode.CAR ||
                        !NexoCarBluetooth.stillConnected(context, address)
                    ) {
                        finish.run()
                        return@post
                    }
                    val language = tts.setLanguage(Locale.forLanguageTag("es-PA"))
                    if (language < TextToSpeech.LANG_AVAILABLE && tts.setLanguage(Locale.forLanguageTag("es")) < TextToSpeech.LANG_AVAILABLE) {
                        finish.run()
                        return@post
                    }
                    tts.setSpeechRate(1.05f)
                    tts.setAudioAttributes(AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build())
                    tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit
                        override fun onDone(utteranceId: String?) { handler.post(finish) }
                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) { handler.post(finish) }
                    })
                    if (tts.speak(GREETING, TextToSpeech.QUEUE_FLUSH, null, "nexo_car_greeting") == TextToSpeech.ERROR) {
                        finish.run()
                    }
                }
            }
        } catch (_: RuntimeException) {
            finish.run()
            null
        }
    }
}
