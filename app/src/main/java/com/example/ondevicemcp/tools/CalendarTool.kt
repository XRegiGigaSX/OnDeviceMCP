package com.example.ondevicemcp.tools

import android.content.ContentValues
import android.content.Context
import android.provider.CalendarContract
import android.util.Log
import com.example.ondevicemcp.agent.AgentTool
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject

class CalendarTool @Inject constructor(
    @ApplicationContext private val context: Context
) : AgentTool {
    override val name = "create_calendar_event"
    override val description = "Creates a calendar event. Parameters: title (string), startTime (long, epoch milliseconds)."

    override suspend fun execute(params: JSONObject): String {
        return try {
            val title = params.optString("title", "").trim()
            val nowEpochMs = params.optLong("nowEpochMs", System.currentTimeMillis())
            val zoneId = params.optString("zoneId", ZoneId.systemDefault().id)

            // Prefer structured date/time fields if provided by the model
            val dateText = params.optString("date", "").trim() // e.g., 2025-01-20 or "tomorrow"
            val timeText = params.optString("time", "").trim() // e.g., 20:00 or 8pm
            val datetimeText = params.optString("datetime", "").trim() // e.g., 2025-01-20T20:00

            val rawStart = params.opt("startTime")
            val startTime = computeStartTime(rawStart, dateText, timeText, datetimeText, nowEpochMs, zoneId)
                ?: return "Invalid parameters: require 'startTime' as epoch millis or a parsable date/time."

            // Sanity window: avoid creating events with wildly wrong epochs
            val nowMs = System.currentTimeMillis()
            val minAllowed = nowMs - 24L * 60 * 60 * 1000 // yesterday
            val maxAllowed = nowMs + 2L * 365 * 24 * 60 * 60 * 1000 // ~2 years ahead
            if (startTime < minAllowed || startTime > maxAllowed) {
                Log.w("CalendarTool", "startTime out of bounds. raw=$rawStart interpreted=$startTime now=$nowMs")
                return "Invalid startTime: please provide a time near today (epoch millis) or a clear phrase like 'today 8pm' or 'tomorrow 10:30am'."
            }
            if (title.isEmpty() || startTime <= 0L) {
                return "Invalid parameters: require 'title' (string) and 'startTime' (epoch millis)."
            }

            val calendarId = findWritableCalendarId()
                ?: return "No writable calendar found. Ensure a calendar account exists and permissions are granted."

            println("Calendar ID: $calendarId")

            val values = ContentValues().apply {
                put(CalendarContract.Events.DTSTART, startTime)
                put(CalendarContract.Events.DTEND, startTime + 3600 * 1000) // 1 hour
                put(CalendarContract.Events.TITLE, title)
                put(CalendarContract.Events.DESCRIPTION, "Event created by OnDeviceMCP Agent")
                put(CalendarContract.Events.CALENDAR_ID, calendarId)
                put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
            }

            println("Values: $values")

            val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
            if (uri != null) {
                "Successfully created event '$title'."
            } else {
                "Failed to create event '$title'."
            }
        } catch (e: SecurityException) {
            "Missing calendar permissions. Please grant READ_CALENDAR and WRITE_CALENDAR."
        } catch (e: Exception) {
            Log.e("CalendarTool", "Error creating event", e)
            "Encountered error while creating calendar event: ${e.message}"
        }
    }

    private fun computeStartTime(
        raw: Any?,
        dateText: String,
        timeText: String,
        datetimeText: String,
        nowEpochMs: Long,
        zoneId: String
    ): Long? {
        // 1) If datetime provided, parse that directly
        if (datetimeText.isNotEmpty()) {
            parseDateTimeToMillis(datetimeText)?.let { return it }
        }
        // 2) If both date and time provided, combine using zone
        if (dateText.isNotEmpty() && timeText.isNotEmpty()) {
            combineDateTime(dateText, timeText, zoneId)?.let { return it }
        }
        // 3) If only time with relative date words, interpret relative to now
        if (timeText.isNotEmpty() || dateText.isNotEmpty()) {
            val phrase = listOf(dateText, timeText).filter { it.isNotEmpty() }.joinToString(" ")
            parseRelativePhrase(phrase, nowEpochMs, zoneId)?.let { return it }
        }
        // 4) Fall back to raw startTime normalization (numbers or strings)
        return normalizeStartTime(raw)
    }

    private fun normalizeStartTime(raw: Any?): Long? {
        when (raw) {
            is Number -> {
                val v = raw.toLong()
                return scaleEpoch(v)
            }
            is String -> {
                val text = raw.trim()
                // numeric string
                text.toLongOrNull()?.let { return scaleEpoch(it) }
                // date-time formats
                parseDateTimeToMillis(text)?.let { return it }
            }
        }
        return null
    }

    private fun scaleEpoch(value: Long): Long {
        // Heuristics to determine unit (s, ms, μs)
        return when (value) {
            in 1_000_000_000_000L..99_999_999_999_999L -> value // millis
            in 1_000_000_000L..99_999_999_999L -> value * 1000 // seconds
            in 1_000_000_000_000_000L..99_999_999_999_999_999L -> value / 1000 // micros
            else -> value // fallback
        }
    }

    private fun parseRelativePhrase(text: String, nowEpochMs: Long, zoneId: String): Long? {
        val lc = text.lowercase()
        val zone = ZoneId.of(zoneId)
        val now = ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowEpochMs), zone)
        return try {
            when {
                lc.contains("tomorrow") -> {
                    val t = extractHourMinute(lc)
                    val date = now.plusDays(1).withHour(t.first).withMinute(t.second).withSecond(0).withNano(0)
                    date.toInstant().toEpochMilli()
                }
                lc.contains("today") -> {
                    val t = extractHourMinute(lc)
                    val date = now.withHour(t.first).withMinute(t.second).withSecond(0).withNano(0)
                    if (date.isBefore(now)) now.plusDays(1).withHour(t.first).withMinute(t.second).withSecond(0).withNano(0).toInstant().toEpochMilli()
                    else date.toInstant().toEpochMilli()
                }
                else -> null
            }
        } catch (_: Exception) { null }
    }

    private fun combineDateTime(dateText: String, timeText: String, zoneId: String): Long? {
        return try {
            val zone = ZoneId.of(zoneId)
            // Support multiple date formats
            val date = run {
                val patterns = listOf("yyyy-MM-dd", "yyyy/MM/dd", "MMM d, yyyy")
                for (p in patterns) {
                    try {
                        val fmt = DateTimeFormatter.ofPattern(p, Locale.getDefault())
                        return@run LocalDate.parse(dateText, fmt)
                    } catch (_: Exception) { }
                }
                LocalDate.parse(dateText) // ISO fallback
            }
            val hm = extractHourMinute(timeText)
            val ldt = LocalDateTime.of(date, LocalTime.of(hm.first, hm.second))
            ldt.atZone(zone).toInstant().toEpochMilli()
        } catch (_: Exception) { null }
    }

    private fun extractHourMinute(text: String): Pair<Int, Int> {
        // Very simple patterns like "8pm", "8 pm", "20:00", "8:30pm"
        val regex = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?|((?:[01]?\\d|2[0-3]):[0-5]\\d)")
        val match = regex.find(text) ?: return 9 to 0 // default 09:00 if not found
        return if (match.groupValues[4].isNotEmpty()) {
            val parts = match.groupValues[4].split(":")
            parts[0].toInt() to parts[1].toInt()
        } else {
            var hour = match.groupValues[1].toInt()
            val minute = match.groupValues[2].takeIf { it.isNotEmpty() }?.toInt() ?: 0
            val ampm = match.groupValues[3]
            if (ampm.equals("pm", true) && hour < 12) hour += 12
            if (ampm.equals("am", true) && hour == 12) hour = 0
            hour to minute
        }
    }

    private fun parseDateTimeToMillis(input: String): Long? {
        if (input.isEmpty()) return null
        val patterns = listOf(
            "yyyy-MM-dd HH:mm",
            "yyyy-MM-dd'T'HH:mm",
            "yyyy-MM-dd'T'HH:mmXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy/MM/dd HH:mm",
            "MMM d, yyyy h:mm a",
            "MMM d h:mm a",
            "h:mm a MMM d, yyyy",
            "h:mm a MMM d"
        )
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.getDefault())
                sdf.timeZone = TimeZone.getDefault()
                val date = sdf.parse(input)
                if (date != null) return date.time
            } catch (_: Exception) { }
        }
        return null
    }
    private fun findWritableCalendarId(): Long? {
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.VISIBLE,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
            CalendarContract.Calendars.IS_PRIMARY
        )
        val selection = "${CalendarContract.Calendars.VISIBLE}=?"
        val selectionArgs = arrayOf("1")

        context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            null
        ).use { cursor ->
            if (cursor == null) return null

            var fallbackId: Long? = null
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val accessLevel = cursor.getInt(2)
                val isPrimary = if (!cursor.isNull(3)) cursor.getInt(3) != 0 else false

                // Writable if owner/editor (>= Calendars.CAL_ACCESS_CONTRIBUTOR)
                val isWritable = accessLevel >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR
                if (isWritable && isPrimary) return id
                if (isWritable && fallbackId == null) fallbackId = id
            }
            return fallbackId
        }
    }
}