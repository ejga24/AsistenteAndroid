package com.eliel.asistente

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object NexoRoutineStore {
    private const val KEY = "automation_routines_v1"

    fun validId(value: String): Boolean =
        runCatching { UUID.fromString(value).toString() == value }.getOrDefault(false)

    fun all(context: Context): List<NexoRoutine> {
        val raw = NexoPrivateStore.getString(context, KEY) ?: return emptyList()
        return runCatching {
            val items = JSONArray(raw)
            (0 until minOf(items.length(), NexoRoutineRunner.MAX_ROUTINES)).mapNotNull { i ->
                val item = items.optJSONObject(i) ?: return@mapNotNull null
                val id = item.optString("id")
                val name = item.optString("name")
                val array = item.optJSONArray("steps") ?: return@mapNotNull null
                if (!validId(id) || name.isBlank() || name.length > NexoRoutineRunner.MAX_NAME ||
                    array.length() !in 1..NexoRoutineRunner.MAX_STEPS
                ) return@mapNotNull null
                // Fail closed: a corrupt/unknown action invalidates the whole routine.
                val steps = (0 until array.length()).map { n ->
                    NexoRoutineStep.values().firstOrNull { it.name == array.optString(n) }
                        ?: return@mapNotNull null
                }
                if (!NexoRoutineRunner.valid(steps)) return@mapNotNull null
                NexoRoutine(id, name, steps)
            }
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, routine: NexoRoutine): Boolean {
        if (!validId(routine.id) || routine.name.isBlank() ||
            routine.name.length > NexoRoutineRunner.MAX_NAME || !NexoRoutineRunner.valid(routine.steps)
        ) return false
        val existing = all(context)
        val index = existing.indexOfFirst { it.id == routine.id }
        if (index < 0 && existing.size >= NexoRoutineRunner.MAX_ROUTINES) return false
        return write(context, existing.toMutableList().apply {
            if (index < 0) add(routine) else set(index, routine)
        })
    }

    fun delete(context: Context, id: String): Boolean =
        write(context, all(context).filterNot { it.id == id })

    private fun write(context: Context, routines: List<NexoRoutine>): Boolean {
        val json = JSONArray()
        routines.forEach { routine ->
            json.put(JSONObject().apply {
                put("id", routine.id)
                put("name", routine.name)
                put("steps", JSONArray().apply { routine.steps.forEach { put(it.name) } })
            })
        }
        return NexoPrivateStore.putString(context, KEY, json.toString())
    }
}
