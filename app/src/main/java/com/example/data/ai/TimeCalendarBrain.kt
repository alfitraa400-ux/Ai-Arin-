package com.example.data.ai

import com.example.model.ArinClockSnapshot
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

object TimeCalendarBrain {
    private val indonesiaLocale = Locale("id", "ID")

    fun nowSnapshot(): ArinClockSnapshot {
        val tz = TimeZone.getDefault()
        val cal = Calendar.getInstance(tz)

        val timeFmt = SimpleDateFormat("HH:mm:ss", indonesiaLocale).apply { timeZone = tz }
        val dateFmt = SimpleDateFormat("d MMMM yyyy", indonesiaLocale).apply { timeZone = tz }
        val dayFmt = SimpleDateFormat("EEEE", indonesiaLocale).apply { timeZone = tz }

        val rawOffsetHours = tz.getOffset(cal.timeInMillis) / 3_600_000
        val zoneLabel = when {
            tz.id.equals("Asia/Jakarta", ignoreCase = true) || rawOffsetHours == 7 -> "WIB (UTC+7)"
            tz.id.equals("Asia/Makassar", ignoreCase = true) || rawOffsetHours == 8 -> "WITA (UTC+8)"
            tz.id.equals("Asia/Jayapura", ignoreCase = true) || rawOffsetHours == 9 -> "WIT (UTC+9)"
            else -> {
                val sign = if (rawOffsetHours >= 0) "+" else ""
                "${tz.displayName} (UTC$sign$rawOffsetHours)"
            }
        }

        return ArinClockSnapshot(
            formattedTime = timeFmt.format(cal.time),
            formattedDate = dateFmt.format(cal.time),
            dayOfWeek = dayFmt.format(cal.time).replaceFirstChar { it.uppercase(indonesiaLocale) },
            zoneLabel = zoneLabel,
            hourOfDay = cal.get(Calendar.HOUR_OF_DAY)
        )
    }
}
