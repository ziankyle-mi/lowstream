package dev.lowstream.app.model

import org.junit.Assert.assertEquals
import org.junit.Test

class FormattersTest {

    @Test
    fun durationFormatting() {
        assertEquals("00:00", Formatters.duration(0))
        assertEquals("00:00", Formatters.duration(-5))
        assertEquals("00:45", Formatters.duration(45))
        assertEquals("14:22", Formatters.duration(14 * 60 + 22))
        assertEquals("1:05:09", Formatters.duration(3600 + 5 * 60 + 9))
    }

    @Test
    fun viewsAndCounts() {
        assertEquals("", Formatters.views(-1))
        assertEquals("420 views", Formatters.views(420))
        assertEquals("184K views", Formatters.views(184_200))
        assertEquals("2.4M views", Formatters.views(2_410_000))
        assertEquals("1.2B views", Formatters.views(1_200_000_000))
        assertEquals("412K", Formatters.countShort(412_000))
    }

    @Test
    fun bytesAndSpeedAndInitials() {
        assertEquals("512 B", Formatters.bytes(512))
        assertEquals("64 KB", Formatters.bytes(64 * 1024))
        assertEquals("64.2 MB", Formatters.bytes((64.2 * 1024 * 1024).toLong()))
        assertEquals("4.2 GB", Formatters.bytes((4.2 * 1024 * 1024 * 1024).toLong()))
        assertEquals("1.25×", Formatters.speedLabel(1.25f))
        assertEquals("1.0×", Formatters.speedLabel(1.0f))
        assertEquals("SK", Formatters.initials("Studio Kengo"))
        assertEquals("T", Formatters.initials("T"))
        assertEquals("?", Formatters.initials("   "))
    }

    @Test
    fun videoIdExtraction() {
        assertEquals("dQw4w9WgXcQ", Formatters.videoIdFromUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", Formatters.videoIdFromUrl("https://youtu.be/dQw4w9WgXcQ?t=12"))
        assertEquals("dQw4w9WgXcQ", Formatters.videoIdFromUrl("https://youtube.com/shorts/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", Formatters.videoIdFromUrl("https://www.youtube.com/embed/dQw4w9WgXcQ"))
    }

    @Test
    fun remainingTotalFormatting() {
        val list = listOf(
            VideoItem("1", "", "", "", "", durationSec = 3600),
            VideoItem("2", "", "", "", "", durationSec = 1680),
        )
        assertEquals("1H 28M REMAINING", Formatters.remainingTotal(list))
    }
}
