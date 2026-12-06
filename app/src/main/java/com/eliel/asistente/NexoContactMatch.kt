package com.eliel.asistente

import java.text.Normalizer
import java.util.Locale

internal object NexoContactMatch {
    data class Entry(val name: String, val phone: String)
    sealed interface Result {
        data class Unique(val digits: String) : Result
        data object None : Result
        data object Ambiguous : Result
    }

    fun resolve(name: String, entries: Iterable<Entry>): Result {
        val query = normalize(name)
        if (query.isBlank()) return Result.None
        val exact = linkedSetOf<String>()
        val partial = linkedSetOf<String>()
        entries.forEach { (candidate, phone) ->
            val canonical = normalize(candidate)
            val digits = phone.filter { it in '0'..'9' }.let {
                when {
                    it.length == 8 -> "507" + it
                    phone.trimStart().startsWith("00") -> it.drop(2)
                    else -> it
                }
            }
            if (digits.length !in 7..15) return@forEach
            if (canonical == query) exact += digits
            else if (" $canonical ".contains(" $query ")) partial += digits
        }
        val candidates = exact.ifEmpty { partial }
        return when (candidates.size) {
            0 -> Result.None
            1 -> Result.Unique(candidates.single())
            else -> Result.Ambiguous
        }
    }

    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
}
