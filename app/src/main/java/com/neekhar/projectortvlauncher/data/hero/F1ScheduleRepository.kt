package com.neekhar.projectortvlauncher.data.hero

import android.content.Context
import java.io.File
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.Request

data class RaceSession(val race: String, val venue: String, val name: String, val start: Long, val end: Long)

// Ergast supplies start times only. Use scheduled session lengths for the live indicator.
private val sessions = mapOf(
    "FirstPractice" to "FP1", "SecondPractice" to "FP2", "ThirdPractice" to "FP3",
    "SprintQualifying" to "Sprint Qualifying", "SprintShootout" to "Sprint Shootout",
    "Sprint" to "Sprint", "Qualifying" to "Qualifying", "Race" to "Race",
)

fun parseSchedule(raw: String): List<RaceSession> {
    val races = Json.parseToJsonElement(raw).jsonObject.getValue("MRData").jsonObject
        .getValue("RaceTable").jsonObject.getValue("Races").jsonArray
    fun JsonObject.field(key: String) = getValue(key).jsonPrimitive.content
    return races.flatMap { entry ->
        sessions.mapNotNull { (key, name) ->
            runCatching {
                val race = entry.jsonObject
                val circuit = race.getValue("Circuit").jsonObject
                val slot = if (key == "Race") race else race.getValue(key).jsonObject
                val start = Instant.parse(slot.field("date") + "T" + slot.field("time")).toEpochMilli()
                val minutes = when (key) {
                    "Race" -> 120
                    "SprintQualifying", "SprintShootout" -> 45
                    else -> 60
                }
                RaceSession(
                    "Round ${race.field("round")} · ${race.field("raceName")}",
                    "${circuit.field("circuitName")} · ${circuit.getValue("Location").jsonObject.field("country")}",
                    name, start, start + minutes * 60000L,
                )
            }.getOrNull()
        }
    }.sortedBy { it.start }
}

class F1ScheduleRepository(context: Context, private val client: OkHttpClient) {
    private val file = File(context.filesDir, "f1.json")

    suspend fun load() = withContext(Dispatchers.IO) {
        val cached = runCatching { parseSchedule(file.readText()) }.getOrDefault(emptyList())
        if (cached.isNotEmpty() && System.currentTimeMillis() - file.lastModified() in 0L until 43_200_000L) {
            return@withContext cached
        }
        runCatching {
            val request = Request.Builder().url("https://api.jolpi.ca/ergast/f1/current.json").build()
            val raw = client.newCall(request).execute().use {
                check(it.isSuccessful)
                requireNotNull(it.body).string()
            }
            val parsed = parseSchedule(raw)
            check(parsed.isNotEmpty())
            File(file.parentFile, "f1.tmp").apply { writeText(raw) }.renameTo(file)
            parsed
        }.getOrDefault(cached)
    }
}
