package com.eliel.asistente

data class NexoWakeMatch(
    val found: Boolean,
    val command: String = ""
)

object NexoWakePhrase {
    // Only a direct address starts a cycle. Incidental mentions of the name, or
    // a recognizer's partial command, must not execute anything.
    private val pattern = Regex(
        """^\s*[¿¡"“]*(?:(?:oye|hola|hey)[\s,.:;!?¿¡-]+)?nexo(?=$|[\s,.:;!?¿¡-])""",
        setOf(RegexOption.IGNORE_CASE)
    )

    fun extract(normalizedSpeech: String): NexoWakeMatch {
        val match = pattern.find(normalizedSpeech) ?: return NexoWakeMatch(false)
        val command = normalizedSpeech
            .substring(match.range.last + 1)
            .trim()
            .trimStart(',', '.', ':', ';', '!', '?', '¿', '¡', '-', ' ')
        return NexoWakeMatch(true, command)
    }
}
