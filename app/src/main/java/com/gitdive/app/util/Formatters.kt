package com.gitdive.app.util

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

object Fmt {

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
        else if (v >= 10) String.format("%.1f", v)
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

    /** ISO-8601 -> "2024-05-12" */
    fun date(iso: String?): String {
        if (iso.isNullOrBlank()) return ""
        return try {
            val instant = Instant.parse(iso)
            val local = LocalDate.ofInstant(instant, ZoneId.systemDefault())
            local.format(DateTimeFormatter.ISO_LOCAL_DATE)
        } catch (e: Exception) {
            iso.take(10)
        }
    }

    /** Relative time in minutes/hours/days. Returns null when undecodable. */
    fun relativeParts(iso: String?): Pair<Long, ChronoUnit>? {
        if (iso.isNullOrBlank()) return null
        return try {
            val t = Instant.parse(iso)
            val now = Instant.now()
            val minutes = ChronoUnit.MINUTES.between(t, now)
            when {
                minutes < 1 -> 0L to ChronoUnit.MINUTES
                minutes < 60 -> minutes to ChronoUnit.MINUTES
                minutes < 60 * 24 -> minutes / 60 to ChronoUnit.HOURS
                minutes < 60 * 24 * 30 -> minutes / (60 * 24) to ChronoUnit.DAYS
                minutes < 60 * 24 * 365 -> minutes / (60 * 24 * 30) to ChronoUnit.MONTHS
                else -> minutes / (60 * 24 * 365) to ChronoUnit.YEARS
            }
        } catch (e: Exception) {
            null
        }
    }
}
