package com.eliel.asistente

import android.os.SystemClock

/** Last in-memory timing sample. No transcript, recording, persistent history, or network. */
object NexoVoiceTrace {
    data class Sample(
        val surface: String,
        val local: Boolean,
        val finalizedAfterEndMs: Long
    )

    @Volatile
    var lastSample: Sample? = null
        private set

    fun record(surface: String, locale: String?, speechEndedAt: Long?) {
        val duration = NexoVoiceTiming.finalizationMs(speechEndedAt, SystemClock.elapsedRealtime()) ?: return
        lastSample = Sample(surface, locale != null, duration)
    }
}
