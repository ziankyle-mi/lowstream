package dev.lowstream.app.playback

import androidx.media3.common.C
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChunkedRangeDataSourceTest {

    private class FakeRangeUpstream(private val payload: ByteArray) : RangeUpstream {
        val openedRanges = mutableListOf<Pair<Long, Long>>()
        private var pos = 0
        private var end = 0
        private var headers: Map<String, List<String>> = emptyMap()

        override fun openRange(position: Long, length: Long): Long {
            val start = position.toInt().coerceIn(0, payload.size)
            val reqEnd = if (length == C.LENGTH_UNSET.toLong()) {
                payload.size
            } else {
                (start + length.toInt()).coerceAtMost(payload.size)
            }
            openedRanges += position to length
            pos = start
            end = reqEnd
            val len = (end - pos).toLong()
            headers = if (len > 0) {
                mapOf("Content-Range" to listOf("bytes $start-${end - 1}/${payload.size}"))
            } else {
                emptyMap()
            }
            return len
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (pos >= end) return C.RESULT_END_OF_INPUT
            val toCopy = minOf(length, end - pos)
            System.arraycopy(payload, pos, buffer, offset, toCopy)
            pos += toCopy
            return toCopy
        }

        override fun responseHeaders(): Map<String, List<String>> = headers
        override fun close() = Unit
    }

    @Test fun parsesContentRangeTotalLengthCaseInsensitively() {
        assertEquals(
            12345678L,
            ChunkedRangeDataSource.parseTotalLength(
                mapOf("content-range" to listOf("bytes 0-524287/12345678")),
            ),
        )
        assertEquals(
            null,
            ChunkedRangeDataSource.parseTotalLength(mapOf("Content-Type" to listOf("video/mp4"))),
        )
    }

    @Test fun chunksOnlyLargeOrUnboundedGooglevideoStreams() {
        assertTrue(
            ChunkedRangeDataSource.shouldChunkHostPath(
                host = "rr1---sn-example.googlevideo.com",
                path = "/videoplayback",
                length = C.LENGTH_UNSET.toLong(),
            ),
        )
        assertTrue(
            ChunkedRangeDataSource.shouldChunkHostPath(
                host = "rr2.googlevideo.com",
                path = "/videoplayback",
                length = 5L * 1024L * 1024L,
            ),
        )
        assertFalse(
            ChunkedRangeDataSource.shouldChunkHostPath(
                host = "rr2.googlevideo.com",
                path = "/videoplayback",
                length = 256L * 1024L,
            ),
        )
        assertFalse(
            ChunkedRangeDataSource.shouldChunkHostPath(
                host = "rr1.googlevideo.com",
                path = "/api/manifest/hls_playlist/playlist.m3u8",
                length = C.LENGTH_UNSET.toLong(),
            ),
        )
        assertFalse(
            ChunkedRangeDataSource.shouldChunkHostPath(
                host = "example.com",
                path = "/video.mp4",
                length = C.LENGTH_UNSET.toLong(),
            ),
        )
    }

    @Test fun readsFullPayloadAcrossMultipleChunksWithoutLossOrDuplication() {
        val payload = ByteArray(1000) { (it % 251).toByte() }
        val fake = FakeRangeUpstream(payload)
        val engine = ChunkedRangeEngine(fake, firstChunkBytes = 120L, nextChunkBytes = 300L)

        val totalLen = engine.open(position = 0L, length = C.LENGTH_UNSET.toLong())
        assertEquals(1000L, totalLen)

        val out = ByteArrayOutputStream()
        val buf = ByteArray(137)
        while (true) {
            val n = engine.read(buf, 0, buf.size)
            if (n == C.RESULT_END_OF_INPUT) break
            out.write(buf, 0, n)
        }

        assertArrayEquals(payload, out.toByteArray())
        // Expect 4 chunk opens: [0,120), [120,420), [420,720), [720,1000)
        assertEquals(4, fake.openedRanges.size)
        assertEquals(0L to 120L, fake.openedRanges[0])
        assertEquals(120L to 300L, fake.openedRanges[1])
        assertEquals(420L to 300L, fake.openedRanges[2])
        assertEquals(720L to 280L, fake.openedRanges[3])
    }

    @Test fun respectsSeekPositionAndBoundedRequestLength() {
        val payload = ByteArray(1000) { (it % 199).toByte() }
        val fake = FakeRangeUpstream(payload)
        val engine = ChunkedRangeEngine(fake, firstChunkBytes = 100L, nextChunkBytes = 200L)

        val len = engine.open(position = 250L, length = 350L)
        assertEquals(350L, len)

        val out = ByteArrayOutputStream()
        val buf = ByteArray(64)
        while (true) {
            val n = engine.read(buf, 0, buf.size)
            if (n == C.RESULT_END_OF_INPUT) break
            out.write(buf, 0, n)
        }

        assertArrayEquals(payload.copyOfRange(250, 600), out.toByteArray())
        assertEquals(listOf(250L to 100L, 350L to 200L, 550L to 50L), fake.openedRanges)
    }
}
