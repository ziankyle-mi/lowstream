package dev.lowstream.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TasteProfileTest {

    private fun vid(
        id: String,
        title: String,
        channel: String = "Creator",
        progress: Float = 0.8f,
        durationSec: Long = 600L,
    ) = VideoItem(
        id = id,
        url = "https://youtube.com/watch?v=$id",
        title = title,
        channelName = channel,
        channelUrl = "https://youtube.com/@$channel",
        durationSec = durationSec,
        watchedProgress = progress,
    )

    @Test fun emptyHistoryReturnsUnpersonalizedProfile() {
        val profile = TasteProfile.build(emptyList())
        assertFalse(profile.isPersonalized)
        assertTrue(profile.recommendationQueries().isEmpty())
    }

    @Test fun fiveGta5VideosConcentrateFeedOnGta5() {
        val history = listOf(
            vid("1", "GTA 5 Chaos Mod Episode 12", "DarkViperAU"),
            vid("2", "GTA 5 Speedrun Any% World Record", "DarkViperAU"),
            vid("3", "GTA 5 Online Heist Guide Solo", "TGG"),
            vid("4", "GTA 5 Facts and Glitches You Missed", "DarkViperAU"),
            vid("5", "GTA 5 Story Mode Best Missions", "GTASeries"),
        )
        val profile = TasteProfile.build(history)
        assertTrue(profile.isPersonalized)
        assertEquals("gta 5", profile.topics.first().key)
        assertEquals("GTA 5", profile.summaryLabels().first())

        val queries = profile.recommendationQueries()
        assertTrue(queries.isNotEmpty())
        assertTrue(queries.first().query.contains("gta 5"))
        assertTrue(queries.first().weight >= 0.5)

        val gtaBucket = (1..10).map { vid("g$it", "GTA 5 New Challenge #$it", "Ch$it") }
        val otherBucket = (1..10).map { vid("o$it", "Cooking Pasta From Scratch #$it", "Chef$it") }
        val ranked = profile.rankRecommendations(
            listOf(0.85 to gtaBucket, 0.15 to otherBucket),
            limit = 10,
        )
        val gtaCount = ranked.count { it.title.contains("GTA 5") }
        assertTrue("Expected mostly GTA 5 videos, got $gtaCount/10", gtaCount >= 8)
        assertTrue(ranked.none { it.id in profile.watchedIds })
    }

    @Test fun mixedPodcastAndCodingBlendsProportionally() {
        val history = listOf(
            vid("p1", "Lex Fridman Podcast with Andrew Huberman", "Lex Fridman", progress = 0.9f),
            vid("p2", "Joe Rogan Podcast Full Conversation", "JRE", progress = 0.85f),
            vid("p3", "The Huberman Podcast Sleep Protocol", "Huberman Lab", progress = 0.8f),
            vid("c1", "Kotlin Compose Coding Tutorial", "Philipp Lackner", progress = 0.9f),
            vid("c2", "Android Coding Architecture Deep Dive", "Philipp Lackner", progress = 0.8f),
        )
        val profile = TasteProfile.build(history)
        val keys = profile.topics.take(4).map { it.key }
        assertTrue("Expected podcast in top topics: $keys", keys.any { it.contains("podcast") })
        assertTrue("Expected coding in top topics: $keys", keys.any { it.contains("coding") })
    }

    @Test fun higherCompletionEarnsMorePoints() {
        val history = listOf(
            vid("a", "Blacksmith Forging Sword", "Forge", progress = 0.95f),
            vid("b", "Origami Crane Folding", "Paper", progress = 0.05f),
        )
        val profile = TasteProfile.build(history)
        val smithScore = profile.scoreVideo(vid("x1", "Blacksmith Anvil Restoration", "Other"))
        val origamiScore = profile.scoreVideo(vid("x2", "Origami Dragon Folding", "Other"))
        assertTrue("Watched-through topic ($smithScore) should outrank glanced topic ($origamiScore)", smithScore > origamiScore)
    }

    @Test fun ignoresPunctuationAndUrlsAndFiltersOutShortCandidates() {
        val history = listOf(
            vid("1", "https://example.com !!! ??? ---", ""),
            vid("2", "the and for with", ""),
        )
        val profile = TasteProfile.build(history)
        assertFalse(profile.isPersonalized)

        val subscribed = TasteProfile.build(
            history = emptyList(),
            subscriptions = listOf(ChannelItem("c1", "https://youtube.com/@synth", "SynthLab")),
        )
        assertTrue(subscribed.isPersonalized)
        assertEquals(listOf("SynthLab"), subscribed.summaryLabels())

        val candidates = listOf(
            vid("short1", "SynthLab Short Clip", "SynthLab", durationSec = 30L),
            vid("long1", "SynthLab Modular Patch", "SynthLab", durationSec = 600L),
            vid("long1", "SynthLab Modular Patch Dup", "SynthLab", durationSec = 600L),
        )
        val ranked = subscribed.rankRecommendations(listOf(1.0 to candidates), limit = 10)
        assertEquals(listOf("long1"), ranked.map { it.id })
    }

    @Test fun limitsConsecutiveChannelStreakWhenAlternativesExist() {
        val profile = TasteProfile.build(listOf(vid("h1", "Architecture Concrete Essay", "ArchCh")))
        val bucket = listOf(
            vid("a1", "Architecture Concrete 1", "SameCh"),
            vid("a2", "Architecture Concrete 2", "SameCh"),
            vid("a3", "Architecture Concrete 3", "SameCh"),
            vid("b1", "Architecture Concrete 4", "OtherCh"),
        )
        val ranked = profile.rankRecommendations(listOf(1.0 to bucket), limit = 4)
        assertEquals(4, ranked.size)
        // SameCh should not appear 3 times in a row when OtherCh is available
        assertFalse(ranked[0].channelName == "SameCh" && ranked[1].channelName == "SameCh" && ranked[2].channelName == "SameCh")
    }

    @Test fun notInterestedHidesExactVideoAndDemotesSimilarTopicAndChannel() {
        val history = listOf(
            vid("h1", "Origami Crane Folding Tutorial", "PaperLab"),
            vid("h2", "Origami Frog Easy Folding", "PaperLab"),
            vid("h3", "Kotlin Coroutines Deep Dive", "CodeLab"),
            vid("h4", "Kotlin Compose State Guide", "CodeLab"),
        )
        val dismissed = listOf(
            DismissedVideo("o1", "Origami Crane Folding Tutorial", "PaperLab", "https://youtube.com/@PaperLab", 100L),
            DismissedVideo("o2", "Origami Boat Easy Tutorial", "PaperLab", "https://youtube.com/@PaperLab", 200L),
        )
        val profile = TasteProfile.build(history, notInterested = dismissed)
        assertTrue("o1" in profile.dismissedIds)
        assertTrue("paperlab" in profile.penalizedChannels)
        assertFalse(profile.topics.any { it.key.contains("origami") })

        val candidates = listOf(
            vid("o1", "Origami Crane Folding Tutorial", "PaperLab"),
            vid("o3", "Origami Dragon Advanced", "PaperLab"),
            vid("k1", "Kotlin Flow Architecture", "CodeLab"),
        )
        val ranked = profile.rankRecommendations(listOf(1.0 to candidates), limit = 10)
        assertFalse(ranked.any { it.id == "o1" })
        assertFalse(ranked.any { it.id == "o3" })
        assertEquals(listOf("k1"), ranked.map { it.id })
    }
}
