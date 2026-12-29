package com.gitdive.app.util

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

object Fmt {

    private val DATE_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    private val instantLock = Any()
    private val instantCache = object : LinkedHashMap<String, Long>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean = size > 512
    }

    /** Fast cached ISO-8601 -> epoch millis (returns 0L if blank or invalid). */
    fun parseEpochMs(iso: String?): Long {
        if (iso.isNullOrBlank()) return 0L
        synchronized(instantLock) {
            instantCache[iso]?.let { return it }
        }
        val parsed = try {
            Instant.parse(iso).toEpochMilli()
        } catch (_: Exception) {
            -1L
        }
        synchronized(instantLock) {
            instantCache[iso] = parsed
        }
        return if (parsed > 0L) parsed else 0L
    }

    /** 1,234 -> "1.2K" / 5,600,000 -> "5.6M" */
    fun count(n: Long): String {
        if (n < 1000) return n.toString()
        if (n < 1_000_000) {
            val v = n / 1000.0
            return trim(v) + "K"
        }
        val v = n / 1_000_000.0
        return trim(v) + "M"
    }

    private fun trim(v: Double): String =
        if (v >= 100) String.format("%.0f", v)
        else String.format("%.1f", v)

    /** bytes -> "3.4 MB" */
    fun size(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format("%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format("%.1f MB", mb)
        return String.format("%.1f GB", mb / 1024.0)
    }

    /** bytes/sec -> "4.2 MB/s" */
    fun speed(bytesPerSecond: Long): String {
        if (bytesPerSecond <= 0L) return ""
        return "${size(bytesPerSecond)}/s"
    }

    /** seconds -> "12s", "2m 05s", "1h 12m" */
    fun eta(seconds: Long): String {
        val s = seconds.coerceAtLeast(0L)
        if (s < 60L) return "${s}s"
        val m = s / 60L
        val remS = s % 60L
        if (m < 60L) return String.format("%dm %02ds", m, remS)
        val h = m / 60L
        val remM = m % 60L
        return String.format("%dh %02dm", h, remM)
    }

    /** ISO-8601 -> "2024-05-12" */
    fun date(iso: String?): String {
        if (iso.isNullOrBlank()) return ""
        val ms = parseEpochMs(iso)
        if (ms <= 0L) return iso.take(10)
        val local = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
        return local.format(DateTimeFormatter.ISO_LOCAL_DATE)
    }

    /** ISO-8601 -> "2024-05-12 14:35" */
    fun dateTime(iso: String?): String {
        if (iso.isNullOrBlank()) return ""
        val ms = parseEpochMs(iso)
        if (ms <= 0L) return iso.take(16).replace('T', ' ')
        val local = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault())
        return local.format(DATE_TIME_FMT)
    }

    /** Relative time in minutes/hours/days. Returns null when undecodable. */
    fun relativeParts(iso: String?, now: Instant = Instant.now()): Pair<Long, ChronoUnit>? {
        if (iso.isNullOrBlank()) return null
        val ms = parseEpochMs(iso)
        if (ms <= 0L) return null
        val minutes = ((now.toEpochMilli() - ms) / 60_000L).coerceAtLeast(0L)
        return when {
            minutes < 1 -> 0L to ChronoUnit.MINUTES
            minutes < 60 -> minutes to ChronoUnit.MINUTES
            minutes < 60 * 24 -> minutes / 60 to ChronoUnit.HOURS
            minutes < 60 * 24 * 30 -> minutes / (60 * 24) to ChronoUnit.DAYS
            minutes < 60 * 24 * 365 -> minutes / (60 * 24 * 30) to ChronoUnit.MONTHS
            else -> minutes / (60 * 24 * 365) to ChronoUnit.YEARS
        }
    }
}
