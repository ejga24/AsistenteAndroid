package com.eliel.asistente

/** Shared voice thresholds. Android providers may ignore endpointing hints. */
object NexoVoiceTiming {
    const val MINIMUM_INPUT_MS = 450L
    const val POSSIBLE_END_SILENCE_MS = 450L
    const val END_SILENCE_MS = 650L
    const val AFTER_GREETING_MS = 80L
    const val GREETING_TIMEOUT_MS = 2_500L
    const val COMMAND_WINDOW_MS = 9_000L
    const val CAPTURE_WATCHDOG_MS = 18_000L
    // A provider that signalled endpoint but never delivered a final result
    // must not keep the UI in Processing for the entire capture window.
    const val FINAL_RESULT_WATCHDOG_MS = 3_000L
    const val MEDIA_RETRY_MS = 1_800L

    fun chooseInstalledSpanish(tags: List<String>): String? =
        tags.asSequence()
            .map { it.replace('_', '-') }
            .filter { tag -> tag.substringBefore('-').equals("es", ignoreCase = true) }
            .sortedBy { tag ->
                when (tag.lowercase()) {
                    "es-pa" -> 0
                    "es-419", "es-mx", "es-us" -> 1
                    "es" -> 2
                    else -> 3
                }
            }
            .firstOrNull()

    fun finalizationMs(endOfSpeech: Long?, finalized: Long): Long? =
        endOfSpeech?.let { (finalized - it).takeIf { elapsed -> elapsed >= 0L } }
}
