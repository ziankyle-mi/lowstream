package dev.lowstream.app.model

import java.io.StringReader
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.xml.sax.InputSource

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
private val feedChannelIdQuery = Regex("""[?&]channel_id=(UC[A-Za-z0-9_-]{22})(?:&|$)""")
private val channelPathId = Regex("""/channel/(UC[A-Za-z0-9_-]{22})(?:[/?#]|$)""")
private val allowedOpmlHosts = setOf("youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com")

fun ChannelItem.knownId(): String? =
    listOf(id, url.substringAfter("/channel/", "").take(24)).firstOrNull { channelIdPattern.matches(it) }

fun subscriptionsOpml(channels: List<ChannelItem>): String = buildString {
    appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
    appendLine("""<opml version="2.0"><head><title>lowstream</title></head><body>""")
    channels.forEach { channel ->
        val id = requireNotNull(channel.knownId())
        val name = escapeXml(sanitizeChannelName(channel.name, id))
        val feed = "https://www.youtube.com/feeds/videos.xml?channel_id=$id"
        appendLine("""<outline text="$name" title="$name" type="rss" xmlUrl="$feed" htmlUrl="https://www.youtube.com/channel/$id"/>""")
    }
    appendLine("</body></opml>")
}

/**
 * Safely parses YouTube OPML subscriptions (lowstream, NewPipe, FreeTube, Takeout).
 * Hardened against XXE/DTD expansion, rejects non-YouTube or malformed URLs, and deduplicates by channel ID.
 */
fun parseSubscriptionsOpml(xml: String): List<ChannelItem> {
    if (xml.isBlank() || xml.length > 2 * 1024 * 1024) return emptyList()
    // Reject DOCTYPE declarations upfront to block XXE / entity-expansion attacks across all JVM XML parsers.
    if (xml.contains("<!DOCTYPE", ignoreCase = true) || xml.contains("<!ENTITY", ignoreCase = true)) {
        return emptyList()
    }
    val doc = runCatching {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isXIncludeAware = false
            isExpandEntityReferences = false
            runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        }
        val builder = factory.newDocumentBuilder()
        builder.setErrorHandler(null)
        builder.parse(InputSource(StringReader(xml)))
    }.getOrNull() ?: return emptyList()

    val nodes = doc.getElementsByTagName("outline")
    val seen = LinkedHashSet<String>()
    val result = mutableListOf<ChannelItem>()

    for (i in 0 until nodes.length) {
        val el = nodes.item(i) as? Element ?: continue
        val xmlUrl = el.getAttribute("xmlUrl").trim()
        val htmlUrl = el.getAttribute("htmlUrl").trim()
        val channelId = extractYouTubeChannelId(xmlUrl) ?: extractYouTubeChannelId(htmlUrl) ?: continue
        if (!seen.add(channelId)) continue

        val rawTitle = el.getAttribute("title").ifBlank { el.getAttribute("text") }
        val name = sanitizeChannelName(rawTitle, channelId)
        result.add(
            ChannelItem(
                id = channelId,
                url = "https://www.youtube.com/channel/$channelId",
                name = name,
            ),
        )
    }
    return result
}

private fun extractYouTubeChannelId(rawUrl: String): String? {
    if (rawUrl.isBlank() || rawUrl.length > 1024 || rawUrl.any { it.isISOControl() }) return null
    val uri = runCatching { java.net.URI(rawUrl) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase(java.util.Locale.US) ?: return null
    if (scheme != "https" && scheme != "http") return null
    val host = uri.host?.lowercase(java.util.Locale.US) ?: return null
    if (host !in allowedOpmlHosts) return null

    feedChannelIdQuery.find(rawUrl)?.groupValues?.getOrNull(1)?.let { return it }
    channelPathId.find(rawUrl)?.groupValues?.getOrNull(1)?.let { return it }
    return null
}

private fun sanitizeChannelName(raw: String, fallbackId: String): String {
    val clean = raw
        .filterNot { it.isISOControl() }
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(120)
    return clean.ifBlank { fallbackId }
}

private fun escapeXml(value: String): String =
    value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
