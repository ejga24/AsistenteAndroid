package com.eliel.asistente

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.SearchManager
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.util.Locale

class AssistantWakeService : Service(), TextToSpeech.OnInitListener {

    companion object {
        const val ACTION_START = "com.eliel.asistente.START"
        const val ACTION_PAUSE_LISTENING = "com.eliel.asistente.PAUSE_LISTENING"
        const val ACTION_RESUME_LISTENING = "com.eliel.asistente.RESUME_LISTENING"
        const val ACTION_STOP_VOICE = "com.eliel.asistente.STOP_VOICE"
        const val ACTION_COMMAND_ACCEPTED = "com.eliel.asistente.COMMAND_ACCEPTED"
        const val EXTRA_VOICE_COMMAND = "voice_command"
        const val EXTRA_COMMAND_TOKEN = "voice_command_token"
        const val EXTRA_BACKGROUND_LISTEN = "start_background_listen"

        private const val CHANNEL_ID = "nexo_wake_channel"
        private const val NOTIFICATION_ID = 2001
    }

    private val handler = Handler(Looper.getMainLooper())
    private val listenHandler = Handler(Looper.getMainLooper())
    private val commandWindowHandler = Handler(Looper.getMainLooper())
    private val ackHandler = Handler(Looper.getMainLooper())
    private val captureHandler = Handler(Looper.getMainLooper())
    private val greetingHandler = Handler(Looper.getMainLooper())
    private lateinit var speechBackend: NexoSpeechBackend
    private var speechRecognizer: SpeechRecognizer? = null
    private var recognizerLocale: String? = null
    private var speechEndedAt: Long? = null
    private var greetingSequence = 0
    private var activeGreeting: String? = null

    private var shouldListen = false
    private var isListening = false
    private var waitingForCommand = false
    private var pendingCommand: String? = null
    private var awaitingCommandAck = false
    private var fallbackCommand: String? = null
    private var fallbackCommandToken: String? = null
    private var recognitionErrorStreak = 0
    private var duckedMusicVolume: Int? = null
    private var wakeTts: TextToSpeech? = null
    private var wakeTtsReady = false

    override fun onCreate() {
        super.onCreate()

        if (!NexoVoiceState.isEnabled(this)) {
            stopSelf()
            return
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            stopSelf()
            return
        }

        createNotificationChannel()
        try {
            startForeground(NOTIFICATION_ID, buildNotification())
        } catch (_: SecurityException) {
            stopSelf()
            return
        }

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            NexoRuntimeState.markIssue(
                this,
                "Voice Core",
                "Reconocimiento de voz Android no disponible"
            )
            stopSelf()
            return
        }

        speechBackend = NexoSpeechBackend(this).also { it.preflight() }
        wakeTts = TextToSpeech(this, this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_COMMAND_ACCEPTED -> {
                awaitingCommandAck = false
                fallbackCommand = null
                fallbackCommandToken = null
                NexoCommandAuth.clear(this)
                ackHandler.removeCallbacksAndMessages(null)
                shouldListen = false
                cancelRecognition()
                refreshNotification()
            }
            ACTION_STOP_VOICE -> {
                restoreMediaVolume()
                fallbackCommand = null
                fallbackCommandToken = null
                NexoCommandAuth.clear(this)
                NexoVoiceState.setEnabled(this, false)
                shouldListen = false
                cancelRecognition()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE_LISTENING -> {
                shouldListen = false
                abandonVoiceCycle()
            }
            ACTION_RESUME_LISTENING, ACTION_START, null -> {
                if (!NexoVoiceState.isEnabled(this)) {
                    shouldListen = false
                    stopSelf()
                    return START_NOT_STICKY
                }
                shouldListen = intent?.action != ACTION_START ||
                    intent?.getBooleanExtra(EXTRA_BACKGROUND_LISTEN, true) != false
                if (shouldListen) scheduleListening(180) else abandonVoiceCycle()
            }
        }
        return START_NOT_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "NEXO en segundo plano",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Mantiene a NEXO atento a la palabra de activación."
                setSound(null, null)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(
        pendingVoiceCommand: String? = fallbackCommand,
        pendingCommandToken: String? = fallbackCommandToken
    ): android.app.Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (!pendingVoiceCommand.isNullOrBlank() && !pendingCommandToken.isNullOrBlank()) {
                putExtra(EXTRA_VOICE_COMMAND, pendingVoiceCommand)
                putExtra(EXTRA_COMMAND_TOKEN, pendingCommandToken)
            }
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            if (pendingVoiceCommand.isNullOrBlank()) 0 else 2,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseVoiceIntent = Intent(this, AssistantWakeService::class.java).apply {
            action = ACTION_STOP_VOICE
        }
        val pauseVoicePendingIntent = PendingIntent.getService(
            this,
            1,
            pauseVoiceIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nexo_notification)
            .setContentTitle(
                if (pendingVoiceCommand.isNullOrBlank()) {
                    "NEXO está atento"
                } else {
                    "NEXO te escuchó"
                }
            )
            .setContentText(
                if (pendingVoiceCommand.isNullOrBlank()) {
                    "Di “NEXO” para activarlo cuando no haya música."
                } else {
                    "Toca para continuar la orden de forma segura."
                }
            )
            .setContentIntent(pendingIntent)
            .addAction(
                R.drawable.ic_nexo_notification,
                "Pausar escucha",
                pauseVoicePendingIntent
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)

        if (!pendingVoiceCommand.isNullOrBlank()) {
            builder.addAction(
                R.drawable.ic_nexo_notification,
                "Continuar",
                pendingIntent
            )
        }

        return builder.build()
    }

    private fun refreshNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ||
            NexoVoiceState.isEnabled(this)
        ) {
            getSystemService(NotificationManager::class.java)
                .notify(NOTIFICATION_ID, buildNotification())
        }
    }

    private fun recognizerForCycle(): SpeechRecognizer? {
        if (!::speechBackend.isInitialized) return null
        val desiredLocale = speechBackend.desiredLocale
        val current = speechRecognizer
        if (current != null && recognizerLocale == desiredLocale) return current
        releaseRecognizer()
        val created = speechBackend.create(desiredLocale)
        val locale = if (created != null) desiredLocale else null
        val recognizer = created ?: (if (desiredLocale != null) speechBackend.create(null) else null) ?: return null
        recognizerLocale = locale
        speechRecognizer = recognizer
        recognizer.setRecognitionListener(object : RecognitionListener {
                fun active(): Boolean =
                    speechRecognizer === recognizer && shouldListen && isListening

                override fun onReadyForSpeech(params: Bundle?) {
                    if (!active()) return
                    MiaAccessibilityService.showNexoVoiceOverlay(if (waitingForCommand) "listening" else "ready")
                }

                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) {
                    // Audio levels are only displayed after the wake phrase; no pre-wake overlay.
                    if (active() && waitingForCommand) {
                        MiaAccessibilityService.updateNexoAudioLevel(
                            ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        )
                    }
                }
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() {
                    if (!active()) return
                    speechEndedAt = SystemClock.elapsedRealtime()
                    captureHandler.removeCallbacksAndMessages(null)
                    captureHandler.postDelayed({
                        if (active()) {
                            speechBackend.fallBackIfNeeded(locale, SpeechRecognizer.ERROR_SERVER)
                            cancelRecognition()
                            if (waitingForCommand) MiaAccessibilityService.showNexoVoiceOverlay("listening")
                            scheduleListening(350)
                        }
                    }, NexoVoiceTiming.FINAL_RESULT_WATCHDOG_MS)
                }

                override fun onError(error: Int) {
                    if (!active()) return
                    finishCapture()
                    if (speechBackend.fallBackIfNeeded(locale, error)) {
                        releaseRecognizer()
                        scheduleListening(180)
                        return
                    }

                    val normalSilence = error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    recognitionErrorStreak =
                        if (normalSilence) 0 else (recognitionErrorStreak + 1).coerceAtMost(6)

                    // A busy/disconnected provider can stay wedged if we reuse its instance.
                    if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                        error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED
                    ) {
                        releaseRecognizer()
                    }

                    if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        NexoRuntimeState.markIssue(
                            this@AssistantWakeService,
                            "Voice Core",
                            "El permiso de micrófono dejó de estar disponible"
                        )
                        shouldListen = false
                        stopSelf()
                        return
                    }

                    val delay = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 500L

                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 1200L

                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                        SpeechRecognizer.ERROR_SERVER,
                        SpeechRecognizer.ERROR_SERVER_DISCONNECTED ->
                            (1500L * recognitionErrorStreak).coerceAtMost(9000L)

                        else -> (700L * recognitionErrorStreak).coerceAtMost(4200L)
                    }

                    if (recognitionErrorStreak >= 4) {
                        NexoRuntimeState.markIssue(
                            this@AssistantWakeService,
                            "Voice Core",
                            "Reconocimiento de voz inestable · reintento automático"
                        )
                    }

                    scheduleListening(delay)
                }

                override fun onResults(results: Bundle?) {
                    if (!active()) return
                    finishCapture()
                    recognitionErrorStreak = 0
                    speechBackend.recordSuccess()
                    NexoRuntimeState.clearIssue(this@AssistantWakeService, "Voice Core")
                    val spoken = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()

                    if (!spoken.isNullOrBlank()) {
                        processSpeech(spoken, locale)
                    } else {
                        scheduleListening(400)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (!active() || pendingCommand != null) return
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()?.trim().orEmpty()
                    if (partial.isBlank()) return
                    // Show responsiveness without talking over a one-shot command such as
                    // “Oye NEXO, abre Waze.” Only final results open a command window.
                    if (waitingForCommand || NexoWakePhrase.extract(normalize(partial)).found) {
                        MiaAccessibilityService.showNexoVoiceOverlay("listening")
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        return recognizer
    }

    override fun onInit(status: Int) {
        wakeTtsReady = status == TextToSpeech.SUCCESS
        if (wakeTtsReady) {
            wakeTts?.language = Locale("es", "PA")
            wakeTts?.setSpeechRate(1.02f)
            wakeTts?.setPitch(1.05f)
            val localVoices = wakeTts?.voices?.filter {
                it.locale.language == "es" && !it.isNetworkConnectionRequired
            }.orEmpty()
            val preferred = localVoices.sortedWith(
                compareByDescending<android.speech.tts.Voice> { it.locale.country == "PA" }
                    .thenByDescending { it.quality }
            ).firstOrNull()
            if (preferred != null) wakeTts?.voice = preferred
            wakeTts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit

                override fun onDone(utteranceId: String?) {
                    handler.post { completeGreeting(utteranceId) }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    handler.post { completeGreeting(utteranceId) }
                }
            })
        }
    }

    private fun completeGreeting(id: String?) {
        if (id == null || id != activeGreeting) return
        activeGreeting = null
        greetingHandler.removeCallbacksAndMessages(null)
        if (!waitingForCommand || !shouldListen) return
        scheduleListening(NexoVoiceTiming.AFTER_GREETING_MS)
        // The clock starts after “Dime,” including TTS-not-ready/error fallback.
        commandWindowHandler.removeCallbacksAndMessages(null)
        commandWindowHandler.postDelayed({
            abandonVoiceCycle()
            scheduleListening(180)
        }, NexoVoiceTiming.COMMAND_WINDOW_MS)
    }

    private fun wakeScreenForNexo() {
        val power = getSystemService(POWER_SERVICE) as PowerManager
        if (power.isInteractive) return
        @Suppress("DEPRECATION")
        val wakeLock = power.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                PowerManager.ACQUIRE_CAUSES_WAKEUP or
                PowerManager.ON_AFTER_RELEASE,
            "NEXO:WakeScreen"
        )
        runCatching {
            wakeLock.acquire(3500L)
            handler.postDelayed({ if (wakeLock.isHeld) wakeLock.release() }, 1200L)
        }
    }

    private fun sayDimeAndListen() {
        cancelRecognition()
        MiaAccessibilityService.showNexoVoiceOverlay("activated")
        val id = "nexo_dime_${++greetingSequence}"
        activeGreeting = id
        val result = if (wakeTtsReady) {
            runCatching { wakeTts?.speak("Dime", TextToSpeech.QUEUE_FLUSH, null, id) }.getOrNull()
        } else null
        if (result != TextToSpeech.SUCCESS) {
            completeGreeting(id)
            return
        }
        greetingHandler.postDelayed({
            if (activeGreeting == id) {
                wakeTts?.stop()
                completeGreeting(id)
            }
        }, NexoVoiceTiming.GREETING_TIMEOUT_MS)
    }

    private fun processSpeech(raw: String, locale: String?) {
        val normalized = normalize(raw)
        val wake = NexoWakePhrase.extract(normalized)

        if (waitingForCommand) {
            val command = if (wake.found) wake.command else normalized.trim()
            if (command.isBlank()) {
                scheduleListening(180)
                return
            }
            waitingForCommand = false
            commandWindowHandler.removeCallbacksAndMessages(null)
            NexoVoiceTrace.record("Segundo plano", locale, speechEndedAt)
            pendingCommand = command
            handler.post(::launchPendingCommand)
            return
        }

        if (!wake.found) {
            MiaAccessibilityService.showNexoVoiceOverlay("ready")
            scheduleListening(180)
            return
        }

        NexoVoiceTrace.record("Segundo plano", locale, speechEndedAt)
        playWakeTone()
        wakeScreenForNexo()
        duckMediaForCommand()
        MiaAccessibilityService.showNexoVoiceOverlay("listening")

        if (wake.command.isBlank()) {
            waitingForCommand = true
            pendingCommand = null
            sayDimeAndListen()
        } else {
            pendingCommand = wake.command
            handler.post(::launchPendingCommand)
        }
    }

    private fun launchPendingCommand() {
        val command = pendingCommand ?: run {
            scheduleListening(250)
            return
        }
        val commandToken = NexoCommandAuth.issue(this) ?: run {
            pendingCommand = null
            restoreMediaVolume()
            NexoRuntimeState.markIssue(
                this,
                "Voice Core",
                "No pude autorizar de forma segura la orden de voz"
            )
            shouldListen = true
            scheduleListening(700)
            return
        }
        MiaAccessibilityService.showNexoVoiceOverlay("processing")
        restoreMediaVolume()
        pendingCommand = null
        fallbackCommand = null
        fallbackCommandToken = null
        refreshNotification()
        shouldListen = false
        cancelRecognition()

        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_VOICE_COMMAND, command)
            putExtra(EXTRA_COMMAND_TOKEN, commandToken)
        }

        awaitingCommandAck = true
        try {
            startActivity(intent)
            ackHandler.removeCallbacksAndMessages(null)
            ackHandler.postDelayed({
                if (awaitingCommandAck && NexoVoiceState.isEnabled(this)) {
                    awaitingCommandAck = false
                    fallbackCommand = command
                    fallbackCommandToken = commandToken
                    NexoRuntimeState.markIssue(
                        this,
                        "Voice Core",
                        "Android no confirmó la apertura automática; orden disponible desde la notificación"
                    )
                    refreshNotification()
                    shouldListen = true
                    scheduleListening(350)
                }
            }, 5000)
        } catch (_: Exception) {
            awaitingCommandAck = false
            fallbackCommand = command
            fallbackCommandToken = commandToken
            NexoRuntimeState.markIssue(
                this,
                "Voice Core",
                "Android bloqueó la apertura automática; orden disponible desde la notificación"
            )
            refreshNotification()
            shouldListen = true
            scheduleListening(700)
        }
    }


    private fun duckMediaForCommand() {
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager
        if (!audio.isMusicActive || duckedMusicVolume != null) return
        val current = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        duckedMusicVolume = current
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val ducked = minOf(current, (max * 0.22f).toInt().coerceAtLeast(1))
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, ducked, 0)
    }

    private fun restoreMediaVolume() {
        val previous = duckedMusicVolume ?: return
        duckedMusicVolume = null
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager
        runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, previous, 0) }
    }

    private fun playWakeTone() {
        try {
            ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80).apply {
                startTone(ToneGenerator.TONE_PROP_BEEP2, 90)
                handler.postDelayed({ release() }, 130)
            }
        } catch (_: Exception) {
        }
    }

    private fun scheduleListening(delayMs: Long) {
        if (!shouldListen) return
        listenHandler.removeCallbacksAndMessages(null)
        listenHandler.postDelayed({ startListening() }, delayMs)
    }

    private fun startListening() {
        if (!shouldListen || isListening || activeGreeting != null || pendingCommand != null) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return
        }

        // Android's system SpeechRecognizer can repeatedly take/lose audio focus while
        // Spotify is playing, producing the 1-second play / several-second mute loop.
        // Until the dedicated local hotword engine lands, protect active media instead
        // of continuously reopening the recognizer over it.
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager
        if (!waitingForCommand && audio.isMusicActive) {
            scheduleListening(NexoVoiceTiming.MEDIA_RETRY_MS)
            return
        }

        val recognizer = recognizerForCycle() ?: run {
            scheduleListening(700)
            return
        }
        try {
            speechEndedAt = null
            isListening = true
            recognizer.startListening(NexoSpeechBackend.intentFor(recognizerLocale))
            captureHandler.removeCallbacksAndMessages(null)
            captureHandler.postDelayed({
                if (speechRecognizer === recognizer && isListening) {
                    speechBackend.fallBackIfNeeded(recognizerLocale, SpeechRecognizer.ERROR_SERVER)
                    cancelRecognition()
                    scheduleListening(350)
                }
            }, NexoVoiceTiming.CAPTURE_WATCHDOG_MS)
        } catch (_: Exception) {
            speechBackend.fallBackIfNeeded(recognizerLocale, SpeechRecognizer.ERROR_CLIENT)
            cancelRecognition()
            scheduleListening(700)
        }
    }

    private fun finishCapture() {
        isListening = false
        captureHandler.removeCallbacksAndMessages(null)
    }

    private fun releaseRecognizer() {
        val old = speechRecognizer
        speechRecognizer = null
        recognizerLocale = null
        runCatching { old?.destroy() }
    }

    private fun cancelRecognition() {
        val wasListening = isListening
        finishCapture()
        // Destroying an interrupted recognizer invalidates its listener identity.
        // A late final callback cannot be interpreted as the next command.
        if (wasListening) releaseRecognizer()
    }

    private fun abandonVoiceCycle() {
        val wasInCommandWindow = waitingForCommand || activeGreeting != null
        listenHandler.removeCallbacksAndMessages(null)
        commandWindowHandler.removeCallbacksAndMessages(null)
        greetingHandler.removeCallbacksAndMessages(null)
        if (activeGreeting != null) wakeTts?.stop()
        activeGreeting = null
        waitingForCommand = false
        pendingCommand = null
        cancelRecognition()
        restoreMediaVolume()
        if (wasInCommandWindow) MiaAccessibilityService.showNexoVoiceOverlay("ready")
    }

    private fun normalize(value: String): String = value.lowercase(Locale.getDefault())
        .replace("á", "a")
        .replace("é", "e")
        .replace("í", "i")
        .replace("ó", "o")
        .replace("ú", "u")

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        listenHandler.removeCallbacksAndMessages(null)
        commandWindowHandler.removeCallbacksAndMessages(null)
        ackHandler.removeCallbacksAndMessages(null)
        captureHandler.removeCallbacksAndMessages(null)
        greetingHandler.removeCallbacksAndMessages(null)
        releaseRecognizer()
        if (::speechBackend.isInitialized) speechBackend.close()
        wakeTts?.stop()
        wakeTts?.shutdown()
        wakeTts = null
        restoreMediaVolume()
        MiaAccessibilityService.hideNexoVoiceOverlay(0)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
