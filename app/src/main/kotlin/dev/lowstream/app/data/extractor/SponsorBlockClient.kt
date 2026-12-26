package dev.lowstream.app.data.extractor

import dev.lowstream.app.model.SponsorSegment
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

class SponsorBlockClient(private val client: OkHttpClient) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetchSegments(videoId: String): List<SponsorSegment> = withContext(Dispatchers.IO) {
        if (!isValidVideoId(videoId)) return@withContext emptyList()
        val prefix = hashPrefix(videoId)
        val url = "https://sponsor.ajay.app/api/skipSegments/$prefix?categories=%5B%22sponsor%22,%22selfpromo%22,%22intro%22,%22outro%22%5D"
        val req = Request.Builder().url(url).get().build()
        runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val raw = resp.body?.string().orEmpty()
                parseHashPrefixResponse(raw, videoId)
            }
        }.getOrDefault(emptyList())
    }

    internal fun parseHashPrefixResponse(raw: String, videoId: String): List<SponsorSegment> {
        if (raw.isBlank() || videoId.isBlank()) return emptyList()
        return runCatching {
            val entries = json.parseToJsonElement(raw).jsonArray
            val matched = entries.firstOrNull { entry ->
                entry.jsonObject["videoID"]?.jsonPrimitive?.content == videoId
            }?.jsonObject ?: return@runCatching emptyList()

            val segments = matched["segments"]?.jsonArray ?: return@runCatching emptyList()
            segments.mapNotNull { el ->
                val obj = el.jsonObject
                val seg = obj["segment"]?.jsonArray ?: return@mapNotNull null
                if (seg.size < 2) return@mapNotNull null
                val startSec = seg[0].jsonPrimitive.content.toDoubleOrNull() ?: return@mapNotNull null
                val endSec = seg[1].jsonPrimitive.content.toDoubleOrNull() ?: return@mapNotNull null
                if (startSec < 0.0 || endSec <= startSec) return@mapNotNull null
                val cat = obj["category"]?.jsonPrimitive?.content ?: "sponsor"
                SponsorSegment((startSec * 1000.0).toLong(), (endSec * 1000.0).toLong(), cat)
            }.sortedBy { it.startMs }
        }.getOrDefault(emptyList())
    }

    companion object {
        private val VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")

        internal fun isValidVideoId(videoId: String): Boolean = VIDEO_ID_REGEX.matches(videoId)

        /** 4-hex-character SHA-256 prefix for SponsorBlock's k-anonymous privacy endpoint. */
        internal fun hashPrefix(videoId: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(videoId.toByteArray(Charsets.UTF_8))
            return buildString(4) {
                for (i in 0 until 2) {
                    val b = digest[i].toInt() and 0xFF
                    append("0123456789abcdef"[b ushr 4])
                    append("0123456789abcdef"[b and 0x0F])
                }
            }
        }
    }
}
