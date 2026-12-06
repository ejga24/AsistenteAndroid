package com.eliel.asistente

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Prefers Android's already installed on-device Spanish speech recognizer when Android can
 * verify support. This is speech-to-text, not the still-pending dedicated low-power hotword.
 * No automatic model download and no change to the media-protection gate.
 * Used only on the main thread.
 */
class NexoSpeechBackend(context: Context) {
    private val app = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private var probe: SpeechRecognizer? = null
    private var checked = false
    private var localLanguage: String? = null
    private var permanentFallback = false
    private var localFailures = 0

    val desiredLocale: String? get() = localLanguage.takeUnless { permanentFallback }

    fun preflight() {
        if (checked) return
        checked = true
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (!runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(app) }.getOrDefault(false)) return
        val recognizer = runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(app) }.getOrNull() ?: return
        probe = recognizer
        fun finish(language: String?) {
            if (probe !== recognizer) return
            localLanguage = language
            probe = null
            runCatching { recognizer.destroy() }
        }
        handler.postDelayed({ finish(null) }, 3_000L)
        runCatching {
            recognizer.checkRecognitionSupport(
                intentFor(null, probeOnly = true),
                app.mainExecutor,
                object : RecognitionSupportCallback {
                    override fun onSupportResult(support: RecognitionSupport) {
                        finish(NexoVoiceTiming.chooseInstalledSpanish(support.installedOnDeviceLanguages))
                    }

                    override fun onError(errorCode: Int) = finish(null)
                }
            )
        }.onFailure { finish(null) }
    }

    fun create(locale: String?): SpeechRecognizer? {
        if (locale != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(app) }
                .onFailure { permanentFallback = true }
                .getOrNull()
        }
        return runCatching { SpeechRecognizer.createSpeechRecognizer(app) }.getOrNull()
    }

    fun recordSuccess() { localFailures = 0 }

    /** Returns true only when the caller should discard the local recognizer before retrying. */
    fun fallBackIfNeeded(locale: String?, error: Int): Boolean {
        if (locale == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        val permanent = error in setOf(
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
        )
        val unhealthy = error in setOf(
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
            SpeechRecognizer.ERROR_SERVER, SpeechRecognizer.ERROR_SERVER_DISCONNECTED,
            SpeechRecognizer.ERROR_CLIENT, SpeechRecognizer.ERROR_AUDIO
        )
        if (unhealthy) localFailures++
        if (!permanent && localFailures < 2) return false
        permanentFallback = true
        return true
    }

    fun close() {
        handler.removeCallbacksAndMessages(null)
        val activeProbe = probe
        probe = null
        runCatching { activeProbe?.destroy() }
    }

    companion object {
        fun intentFor(locale: String?, probeOnly: Boolean = false): Intent =
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                if (!probeOnly) putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale ?: "es-PA")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, NexoVoiceTiming.MINIMUM_INPUT_MS)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, NexoVoiceTiming.END_SILENCE_MS)
                putExtra(
                    RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                    NexoVoiceTiming.POSSIBLE_END_SILENCE_MS
                )
            }
    }
}
