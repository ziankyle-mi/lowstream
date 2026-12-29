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
        assertEquals(0.0, profile.personalizationShare, 0.001)
        assertTrue(profile.recommendationQueries().isEmpty())
    }

    @Test fun singleGtaVideoDoesNotTakeOverNewUserFeed() {
        val history = listOf(
            vid("gta0", "GTA 5 Chaos Mod Episode 1", "DarkViperAU", progress = 0.85f),
        )
        val profile = TasteProfile.build(history)
        assertTrue(profile.isPersonalized)
        assertTrue(
            "Single video should keep personalization share restrained, got ${profile.personalizationShare}",
            profile.personalizationShare <= 0.32,
        )

        val gtaBucket = (1..20).map { vid("g$it", "GTA 5 Challenge #$it", "GtaCh$it") }
        val discoveryBucket = (1..24).map { vid("d$it", "Architecture Documentary #$it", "DiscCh$it") }
        val ranked = profile.rankRecommendations(
            buckets = listOf(1.0 to gtaBucket),
            limit = 24,
            discoveryBucket = discoveryBucket,
        )
        assertEquals(24, ranked.size)
        val gtaCount = ranked.count { it.title.contains("GTA 5") }
        val discoveryCount = ranked.count { it.title.contains("Architecture") }
        assertTrue("Expected GTA to be sprinkled (4..8/24), got $gtaCount", gtaCount in 4..8)
        assertTrue("Expected majority diverse discovery (>=16/24), got $discoveryCount", discoveryCount >= 16)
    }

    @Test fun watchingAndFollowingCreatorSteersAlgorithmWithoutLockingOutDiscovery() {
        val pewds = ChannelItem("pew", "https://youtube.com/@PewDiePie", "PewDiePie")
        val history = listOf(
            vid("p0", "PewDiePie Reacts to Funny Memes", "PewDiePie", progress = 0.9f),
        )
        val profile = TasteProfile.build(history = history, subscriptions = listOf(pewds))
        assertTrue(profile.isPersonalized)
        assertEquals(1, profile.followedChannels.size)
        assertEquals("PewDiePie", profile.followedChannels.first().name)
        assertEquals("PewDiePie", profile.summaryLabels().first())
        assertTrue(
            "Following + watching should raise personalization share above 0.50, got ${profile.personalizationShare}",
            profile.personalizationShare >= 0.50,
        )

        val queries = profile.recommendationQueries()
        assertTrue(
            "Expected followed creator in recommendation queries: $queries",
            queries.any { it.query.equals("PewDiePie", ignoreCase = true) },
        )

        val pewdsUploads = (1..6).map { vid("pu$it", "PewDiePie Vlog #$it", "PewDiePie") }
        val relatedBucket = (1..12).map { vid("rel$it", "Comedy Gaming Commentary #$it", "RelatedCh$it") }
        val discoveryBucket = (1..20).map { vid("disc$it", "Science Space Explained #$it", "SciCh$it") }
        val ranked = profile.rankRecommendations(
            buckets = listOf(0.45 to pewdsUploads, 0.55 to relatedBucket),
            limit = 20,
            discoveryBucket = discoveryBucket,
        )
        assertEquals(20, ranked.size)
        assertTrue("Expected PewDiePie uploads in feed", ranked.any { it.channelName == "PewDiePie" })
        assertTrue("Expected related creators in feed", ranked.any { it.channelName.startsWith("RelatedCh") })
        assertTrue("Expected discovery breathing room (>=5/20)", ranked.count { it.channelName.startsWith("SciCh") } >= 5)
    }

    @Test fun fiveGta5VideosConcentrateFeedOnGta5WhileKeepingDiscovery() {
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
        assertTrue(queries.first().weight >= 0.45)

        val gtaBucket = (1..16).map { vid("g$it", "GTA 5 New Challenge #$it", "Ch$it") }
        val discoveryBucket = (1..16).map { vid("o$it", "Cooking Pasta From Scratch #$it", "Chef$it") }
        val ranked = profile.rankRecommendations(
            buckets = listOf(1.0 to gtaBucket),
            limit = 10,
            discoveryBucket = discoveryBucket,
        )
        val gtaCount = ranked.count { it.title.contains("GTA 5") }
        val discoveryCount = ranked.count { it.title.contains("Cooking") }
        assertTrue("Expected mostly GTA 5 videos (6..8/10), got $gtaCount/10", gtaCount in 6..8)
        assertTrue("Expected discovery cushion (>=2/10), got $discoveryCount/10", discoveryCount >= 2)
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

    @Test fun preventsConsecutiveDuplicateCreatorsWhenAlternativesExist() {
        val profile = TasteProfile.build(listOf(vid("h1", "Architecture Concrete Essay", "ArchCh")))
        val bucket = listOf(
            vid("a1", "Architecture Concrete 1", "SameCh"),
            vid("a2", "Architecture Concrete 2", "SameCh"),
            vid("a3", "Architecture Concrete 3", "SameCh"),
            vid("b1", "Architecture Concrete 4", "OtherCh"),
            vid("c1", "Architecture Concrete 5", "ThirdCh"),
        )
        val ranked = profile.rankRecommendations(listOf(1.0 to bucket), limit = 5)
        assertEquals(5, ranked.size)
        assertFalse(
            "SameCh should not appear back-to-back at start when alternatives exist",
            ranked[0].channelName == "SameCh" && ranked[1].channelName == "SameCh",
        )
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
