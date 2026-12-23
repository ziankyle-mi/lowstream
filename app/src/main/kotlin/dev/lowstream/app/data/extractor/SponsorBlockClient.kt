package dev.lowstream.app.data.extractor

import dev.lowstream.app.model.SponsorSegment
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
        if (videoId.isBlank()) return@withContext emptyList()
        val url = "https://sponsor.ajay.app/api/skipSegments?videoID=$videoId&categories=%5B%22sponsor%22,%22selfpromo%22,%22intro%22,%22outro%22%5D"
        val req = Request.Builder().url(url).get().build()
        runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val raw = resp.body?.string().orEmpty()
                val arr = json.parseToJsonElement(raw).jsonArray
                arr.mapNotNull { el ->
                    val obj = el.jsonObject
                    val seg = obj["segment"]?.jsonArray ?: return@mapNotNull null
                    if (seg.size < 2) return@mapNotNull null
                    val startMs = (seg[0].jsonPrimitive.content.toDoubleOrNull() ?: return@mapNotNull null) * 1000.0
                    val endMs = (seg[1].jsonPrimitive.content.toDoubleOrNull() ?: return@mapNotNull null) * 1000.0
                    val cat = obj["category"]?.jsonPrimitive?.content ?: "sponsor"
                    if (endMs > startMs) SponsorSegment(startMs.toLong(), endMs.toLong(), cat) else null
                }.sortedBy { it.startMs }
            }
        }.getOrDefault(emptyList())
    }
}
