package me.zhanghai.android.files.mix69

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Sizes and dates written the way MiXplorer does it. */
object MixFormat {
    private val units = arrayOf("B", "KiB", "MiB", "GiB", "TiB", "PiB")

    fun size(bytes: Long): String {
        if (bytes < 0) return "?"
        var v = bytes.toDouble()
        var u = 0
        while (v >= 1024 && u < units.size - 1) {
            v /= 1024
            u++
        }
        if (u == 0) return "$bytes B"
        val s = String.format(Locale.US, if (v >= 100) "%.1f" else "%.2f", v).trimEnd('0').trimEnd('.')
        return "$s ${units[u]}"
    }

    private var cachedPattern: Pair<String, SimpleDateFormat>? = null
    private fun fmt(p: String, ms: Long): String = SimpleDateFormat(p, Locale.getDefault()).format(Date(ms))

    /** Date in the file list: "Just now", "57 minutes ago", "Thursday, 12:49", "Oct 23, 18:13", "Jun 24, 2025, 12:43". */
    fun date(ms: Long, now: Long = System.currentTimeMillis()): String {
        val own = MixPrefs.datePattern
        if (own.isNotEmpty()) {
            val c = cachedPattern?.takeIf { it.first == own }
                ?: runCatching { own to SimpleDateFormat(own, Locale.getDefault()) }.getOrNull()?.also { cachedPattern = it }
            if (c != null) return c.second.format(Date(ms))
        }
        val age = now - ms
        val min = 60_000L
        val hour = 60 * min
        return when {
            age < -min -> full(ms, now)
            age < min -> "Just now"
            age < 2 * min -> "Last minute"
            age < hour -> "${age / min} minutes ago"
            age < 2 * hour -> "One hour ago, " + fmt("HH:mm", ms)
            age < 24 * hour -> "${age / hour} hours ago, " + fmt("HH:mm", ms)
            age < 6 * 24 * hour -> fmt("EEEE, HH:mm", ms)
            else -> full(ms, now)
        }
    }

    private fun full(ms: Long, now: Long): String {
        val a = Calendar.getInstance().apply { timeInMillis = ms }
        val b = Calendar.getInstance().apply { timeInMillis = now }
        return fmt(if (a.get(Calendar.YEAR) == b.get(Calendar.YEAR)) "MMM d, HH:mm" else "MMM d, yyyy, HH:mm", ms)
    }

    /** Short date for the one-line view modes. */
    fun dateShort(ms: Long): String {
        if (MixPrefs.datePattern.isNotEmpty()) return date(ms)
        return fmt("MMM d, yyyy", ms)
    }

    fun dateLong(ms: Long): String = fmt("MMM d, yyyy HH:mm", ms)

    fun ago(ms: Long, now: Long = System.currentTimeMillis()): String {
        val d = (now - ms) / 86_400_000L
        return when {
            now - ms < 0 -> ""
            now - ms < 3_600_000L -> "${(now - ms) / 60_000L} minutes ago"
            d < 1 -> "${(now - ms) / 3_600_000L} hours ago"
            d < 2 -> "One day ago"
            d < 7 -> "$d days ago"
            d < 14 -> "One week ago"
            d < 31 -> "${d / 7} weeks ago"
            d < 61 -> "One month ago"
            d < 365 -> "${d / 30} months ago"
            d < 730 -> "One year ago"
            else -> "${d / 365} years ago"
        }
    }

    /** 65 s -> "1m 5s" */
    fun time(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return when {
            s < 60 -> "${s}s"
            s < 3600 -> "${s / 60}m ${s % 60}s"
            else -> "${s / 3600}h ${s % 3600 / 60}m"
        }
    }

    /** Playing time 00:01:05 */
    fun clock(ms: Long): String {
        val s = ms / 1000
        return String.format(Locale.US, "%02d:%02d:%02d", s / 3600, s % 3600 / 60, s % 60)
    }

    fun count(folders: Int, files: Int): String {
        val a = when (folders) {
            0 -> null
            1 -> "One folder"
            else -> "$folders folders"
        }
        val b = when (files) {
            0 -> null
            1 -> if (a == null) "One file" else "one file"
            else -> "$files files"
        }
        return listOfNotNull(a, b).joinToString(", ").ifEmpty { "No item" }
    }

    fun items(n: Int): String = if (n == 1) "1 item" else "$n items"
}
