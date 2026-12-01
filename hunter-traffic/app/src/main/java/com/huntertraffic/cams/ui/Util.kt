package com.huntertraffic.cams.ui

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun timeAgo(ms: Long, now: Long = System.currentTimeMillis()): String {
    val s = ((now - ms) / 1000).coerceAtLeast(0)
    return when {
        s < 60 -> "just now"
        s < 3600 -> "${s / 60} min ago"
        s < 86_400 -> "${s / 3600} h ago"
        else -> SimpleDateFormat("d MMM, h:mm a", Locale("en", "AU")).format(Date(ms))
    }
}

fun clockTime(ms: Long): String = SimpleDateFormat("h:mm:ss a", Locale("en", "AU")).format(Date(ms))
