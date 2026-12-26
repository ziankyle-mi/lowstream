package dev.lowstream.app.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

fun VideoItem.uploadGroup(today: LocalDate, zone: ZoneId): String {
    if (uploadedTimestamp <= 0) return "Earlier"
    val date = Instant.ofEpochMilli(uploadedTimestamp).atZone(zone).toLocalDate()
    return when {
        date == today -> "Today"
        date.isAfter(today) -> "Upcoming"
        date.isAfter(today.minusDays(7)) -> "Past week"
        else -> "Earlier"
    }
}
