package com.example.core.time

import com.example.domain.model.DeviceTimeContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/**
 * Captures the actual device system clock, time zone, DST state, UTC offset,
 * UTC timestamp, and locale strictly at message-send time.
 */
class DeviceTimeService(
    private val clockMillisProvider: () -> Long = { System.currentTimeMillis() },
    private val timeZoneProvider: () -> TimeZone = { TimeZone.getDefault() },
    private val localeProvider: () -> Locale = { Locale.getDefault() },
) {
    fun captureCurrentTimeContext(): DeviceTimeContext {
        return try {
            val nowMs = clockMillisProvider()
            require(nowMs > 0L) { "Device system clock returned an invalid epoch timestamp." }
            val tz = timeZoneProvider()
            val locale = localeProvider()
            val now = Date(nowMs)

            val localDateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }
            val localTimeFmt = SimpleDateFormat("HH:mm:ss", Locale.US).apply { timeZone = tz }
            val utcIsoFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }

            // Use getOffset(nowMs) so Daylight Saving Time (DST) is accurately reflected
            val offsetMs = tz.getOffset(nowMs)
            val sign = if (offsetMs >= 0) "+" else "-"
            val totalMinutes = abs(offsetMs) / 60_000
            val offsetHours = totalMinutes / 60
            val offsetMinutes = totalMinutes % 60
            val utcOffsetStr = String.format(Locale.US, "UTC%s%02d:%02d", sign, offsetHours, offsetMinutes)

            val cal = Calendar.getInstance(tz).apply { time = now }
            val jalali = gregorianToJalali(
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH),
            )

            DeviceTimeContext(
                localDate = localDateFmt.format(now),
                localTime = localTimeFmt.format(now),
                timeZoneId = tz.id,
                utcOffset = utcOffsetStr,
                utcTimestampIso = utcIsoFmt.format(now),
                localeTag = locale.toLanguageTag(),
                jalaliDate = jalali,
                isDstActive = tz.inDaylightTime(now),
            )
        } catch (e: Exception) {
            DeviceTimeContext(
                localDate = "Unavailable",
                localTime = "Unavailable",
                timeZoneId = "Unknown",
                utcOffset = "Unknown",
                utcTimestampIso = "Unavailable",
                localeTag = Locale.getDefault().toLanguageTag(),
                unavailableReason = e.message ?: "Device clock could not be read.",
            )
        }
    }

    private fun gregorianToJalali(gy: Int, gm: Int, gd: Int): String {
        val gdm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + (365 * gy) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) + ((gy2 + 399) / 400) + gd + gdm[gm - 1]
        var jy = -1595 + (33 * (days / 12053))
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        val jm: Int
        val jd: Int
        if (days < 186) {
            jm = 1 + (days / 31)
            jd = 1 + (days % 31)
        } else {
            jm = 7 + ((days - 186) / 30)
            jd = 1 + ((days - 186) % 30)
        }
        return String.format(Locale.US, "%04d/%02d/%02d", jy, jm, jd)
    }
}
