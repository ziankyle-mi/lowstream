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

private val channelIdPattern = Regex("UC[A-Za-z0-9_-]{22}")

fun ChannelItem.knownId(): String? =
    listOf(id, url.substringAfter("/channel/", "").take(24)).firstOrNull { channelIdPattern.matches(it) }

fun subscriptionsOpml(channels: List<ChannelItem>): String = buildString {
    appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
    appendLine("""<opml version="2.0"><head><title>lowstream</title></head><body>""")
    channels.forEach { channel ->
        val id = requireNotNull(channel.knownId())
        val name = channel.name.replace("&", "&amp;").replace("<", "&lt;")
            .replace(">", "&gt;").replace("\"", "&quot;")
        val feed = "https://www.youtube.com/feeds/videos.xml?channel_id=$id"
        appendLine("""<outline text="$name" title="$name" type="rss" xmlUrl="$feed" htmlUrl="https://www.youtube.com/channel/$id"/>""")
    }
    appendLine("</body></opml>")
}
