package dev.lowstream.app.model

import java.util.Locale

data class InterestTopic(
    val key: String,
    val label: String,
    val points: Double,
    val videoCount: Int,
)

data class ChannelAffinity(
    val name: String,
    val url: String,
    val points: Double,
)

data class RecoQuery(
    val query: String,
    val weight: Double,
)

/**
 * Purely local, on-device interest-point profile derived from watch history,
 * Watch Later, bookmarks, and subscriptions. No accounts or external tracking.
 */
data class TasteProfile(
    val topics: List<InterestTopic>,
    val channels: List<ChannelAffinity>,
    val watchedIds: Set<String>,
    val dismissedIds: Set<String> = emptySet(),
    val penalizedTopics: Map<String, Double> = emptyMap(),
    val penalizedChannels: Set<String> = emptySet(),
) {
    val isPersonalized: Boolean get() = topics.isNotEmpty() || channels.isNotEmpty()

    /** Top human-readable labels for the quiet "Tuned to" bar on the Top feed. */
    fun summaryLabels(max: Int = 3): List<String> =
        topics.take(max).map { it.label }.ifEmpty { channels.take(max).map { it.name } }

    /**
     * Weighted search queries proportional to accumulated interest points.
     * Example: watching 5 GTA 5 videos concentrates ~85% of feed weight on GTA 5
     * and related channels/topics instead of generic trending videos.
     */
    fun recommendationQueries(maxQueries: Int = 3): List<RecoQuery> {
        if (!isPersonalized) return emptyList()
        val picked = mutableListOf<RecoQuery>()
        val topTopics = topics.take(maxQueries)
        val totalPts = topTopics.sumOf { it.points }.coerceAtLeast(1.0)

        if (topTopics.isNotEmpty()) {
            val lead = topTopics.first()
            val leadShare = lead.points / totalPts
            if (leadShare >= 0.62 && (topTopics.size == 1 || lead.points >= topTopics[1].points * 2.2)) {
                // Strongly focused interest (e.g. 5 GTA 5 videos): fill most of the feed with it + related.
                picked += RecoQuery(lead.key, 0.58)
                val topChannel = channels.firstOrNull { !it.name.equals(lead.label, ignoreCase = true) }
                val second = topTopics.getOrNull(1)
                if (second != null && second.points >= lead.points * 0.22) {
                    picked += RecoQuery("${lead.key} ${second.key}", 0.27)
                    picked += RecoQuery(second.key, 0.15)
                } else if (topChannel != null) {
                    picked += RecoQuery("${lead.key} ${topChannel.name}", 0.27)
                    picked += RecoQuery(topChannel.name, 0.15)
                } else {
                    picked += RecoQuery("${lead.key} gameplay", 0.27)
                    picked += RecoQuery("${lead.key} highlights", 0.15)
                }
            } else {
                topTopics.forEach { t ->
                    picked += RecoQuery(t.key, (t.points / totalPts).coerceIn(0.15, 0.70))
                }
            }
        } else {
            val topCh = channels.take(maxQueries)
            val chTotal = topCh.sumOf { it.points }.coerceAtLeast(1.0)
            topCh.forEach { ch ->
                picked += RecoQuery(ch.name, (ch.points / chTotal).coerceIn(0.2, 0.7))
            }
        }

        val sum = picked.sumOf { it.weight }.coerceAtLeast(0.01)
        return picked
            .distinctBy { it.query.lowercase(Locale.US) }
            .take(maxQueries)
            .map { it.copy(weight = it.weight / sum) }
    }

    /** Scores how strongly a candidate video matches the user's accumulated taste points. */
    fun scoreVideo(video: VideoItem): Double {
        val normTitle = normalizeText(video.title)
        val normChannel = video.channelName.trim().lowercase(Locale.US)
        var score = 0.0
        for (topic in topics) {
            if (containsPhrase(normTitle, topic.key)) {
                score += topic.points
            }
        }
        for ((term, penalty) in penalizedTopics) {
            if (containsPhrase(normTitle, term)) {
                score -= penalty
            }
        }
        val chMatch = channels.firstOrNull {
            (it.url.isNotBlank() && it.url == video.channelUrl) ||
                (normChannel.isNotBlank() && it.name.lowercase(Locale.US) == normChannel)
        }
        if (chMatch != null) {
            score += chMatch.points * 0.65
        }
        if (normChannel.isNotBlank() && normChannel in penalizedChannels) {
            score -= 18.0
        }
        return score
    }

    /**
     * Merges candidates from weighted query buckets, excludes already-watched and dismissed videos,
     * and interleaves proportionally to each bucket's weight while prioritizing
     * highest-scoring matches.
     */
    fun rankRecommendations(
        buckets: List<Pair<Double, List<VideoItem>>>,
        limit: Int = 24,
    ): List<VideoItem> {
        val seen = HashSet<String>(watchedIds + dismissedIds)
        val rankedBuckets = buckets.mapNotNull { (weight, items) ->
            val fresh = items
                .filter { it.id !in seen && (it.durationSec == 0L || it.durationSec >= 60L) }
                .distinctBy { it.id }
                .sortedByDescending { scoreVideo(it) }
                .filter { scoreVideo(it) > -20.0 }
            if (fresh.isEmpty()) null else weight to fresh.toMutableList()
        }
        if (rankedBuckets.isEmpty()) return emptyList()

        // Weighted round-robin proportional to bucket weights so dominant interests fill most slots.
        val result = mutableListOf<VideoItem>()
        val credits = DoubleArray(rankedBuckets.size)
        val channelStreak = mutableMapOf<String, Int>()

        while (result.size < limit) {
            var bestIdx = -1
            var bestCredit = Double.NEGATIVE_INFINITY
            for (i in rankedBuckets.indices) {
                if (rankedBuckets[i].second.isEmpty()) continue
                credits[i] += rankedBuckets[i].first
                if (credits[i] > bestCredit) {
                    bestCredit = credits[i]
                    bestIdx = i
                }
            }
            if (bestIdx == -1) break
            credits[bestIdx] -= 1.0

            val list = rankedBuckets[bestIdx].second
            // Prefer a fresh unseen item without repeating the same channel >2 times in a row if avoidable.
            val pickIdx = list.indexOfFirst { v ->
                v.id !in seen && (channelStreak[v.channelName] ?: 0) < 2
            }.takeIf { it >= 0 } ?: list.indexOfFirst { it.id !in seen }

            if (pickIdx < 0) {
                list.clear()
                continue
            }
            val chosen = list.removeAt(pickIdx)
            seen.add(chosen.id)
            result.add(chosen)
            val prevStreak = channelStreak[chosen.channelName] ?: 0
            channelStreak.clear()
            if (chosen.channelName.isNotBlank()) channelStreak[chosen.channelName] = prevStreak + 1
        }
        return result
    }

    companion object {
        val EMPTY = TasteProfile(emptyList(), emptyList(), emptySet())

        fun build(
            history: List<VideoItem>,
            watchLater: List<VideoItem> = emptyList(),
            subscriptions: List<ChannelItem> = emptyList(),
            bookmarks: List<BookmarkItem> = emptyList(),
            notInterested: List<DismissedVideo> = emptyList(),
        ): TasteProfile {
            val topicPoints = mutableMapOf<String, Double>()
            val topicDocs = mutableMapOf<String, MutableSet<String>>()
            val channelPoints = mutableMapOf<String, Pair<String, Double>>() // key -> (displayName, pts)
            val channelUrls = mutableMapOf<String, String>()
            val dismissedIds = notInterested.map { it.videoId }.toSet()
            val penalizedTopics = mutableMapOf<String, Double>()
            val penalizedChannels = mutableSetOf<String>()

            fun addVideoSignal(video: VideoItem, weight: Double) {
                if (video.id in dismissedIds) return
                val terms = extractTerms(video.title)
                for ((term, isBigram) in terms) {
                    val mult = if (isBigram) 1.35 else 1.0
                    topicPoints[term] = (topicPoints[term] ?: 0.0) + weight * mult
                    topicDocs.getOrPut(term) { mutableSetOf() }.add(video.id)
                }
                val chName = video.channelName.trim()
                if (chName.isNotBlank()) {
                    val key = chName.lowercase(Locale.US)
                    val prev = channelPoints[key]?.second ?: 0.0
                    channelPoints[key] = chName to (prev + weight)
                    if (video.channelUrl.isNotBlank()) channelUrls[key] = video.channelUrl
                }
            }

            // Recent history carries recency + completion weight
            history.take(40).forEachIndexed { idx, video ->
                val recency = 1.0 / (1.0 + idx * 0.10)
                val engagement = 1.0 + video.watchedProgress.coerceIn(0f, 1f) * 1.5
                addVideoSignal(video, 10.0 * recency * engagement)
            }

            // Explicit saves & bookmarks carry strong intent
            watchLater.take(25).forEach { addVideoSignal(it, 11.0) }
            bookmarks.take(25).forEach { addVideoSignal(it.video, 13.0) }

            // Subscriptions boost channel affinity
            subscriptions.take(25).forEach { ch ->
                val chName = ch.name.trim()
                if (chName.isNotBlank()) {
                    val key = chName.lowercase(Locale.US)
                    val prev = channelPoints[key]?.second ?: 0.0
                    channelPoints[key] = chName to (prev + 12.0)
                    if (ch.url.isNotBlank()) channelUrls[key] = ch.url
                }
            }

            // "Not interested" penalizes exact video, its keywords, and its channel strongly
            notInterested.take(80).forEach { item ->
                val terms = extractTerms(item.title)
                for ((term, isBigram) in terms) {
                    val penalty = if (isBigram) 34.0 else 28.0
                    topicPoints[term] = (topicPoints[term] ?: 0.0) - penalty
                    penalizedTopics[term] = (penalizedTopics[term] ?: 0.0) + penalty
                }
                val chName = item.channelName.trim()
                if (chName.isNotBlank()) {
                    val key = chName.lowercase(Locale.US)
                    penalizedChannels.add(key)
                    channelPoints[key]?.let { (display, prev) ->
                        channelPoints[key] = display to (prev - 30.0)
                    }
                }
            }

            // Reward repeated topics (e.g. watching 5 GTA 5 videos rockets "gta 5" to the top)
            // Drop any topic containing a word explicitly rejected via "Not interested".
            val scoredTopics = topicPoints.mapNotNull { (term, rawPts) ->
                val words = term.split(' ')
                if (words.any { (penalizedTopics[it] ?: 0.0) >= 28.0 }) return@mapNotNull null
                val docs = topicDocs[term]?.size ?: 1
                val repeatBoost = 1.0 + 0.40 * (docs - 1).coerceAtMost(6)
                val finalPts = rawPts * repeatBoost
                if (finalPts < 8.0) null
                else InterestTopic(term, formatTopicLabel(term), finalPts, docs)
            }.sortedByDescending { it.points }

            // Suppress redundant unigrams covered by strong bigrams AND overlapping bigrams sharing a word
            val strongBigrams = scoredTopics.filter { ' ' in it.key && it.videoCount >= 2 }
            val chosen = mutableListOf<InterestTopic>()
            val usedWords = mutableSetOf<String>()
            for (candidate in scoredTopics) {
                val words = candidate.key.split(' ')
                if (words.size == 1 && strongBigrams.any { bg ->
                        candidate.key in bg.key.split(' ') && bg.videoCount >= (candidate.videoCount * 0.65)
                    }
                ) continue
                if (words.size == 2 && words.any { it in usedWords }) continue
                chosen += candidate
                usedWords += words
                if (chosen.size >= 8) break
            }
            val filteredTopics = chosen

            val rankedChannels = channelPoints.entries
                .filter { it.value.second >= 6.0 }
                .map { (key, pair) -> ChannelAffinity(pair.first, channelUrls[key].orEmpty(), pair.second) }
                .sortedByDescending { it.points }
                .take(8)

            val watchedIds = history.map { it.id }.toSet()
            return TasteProfile(
                topics = filteredTopics,
                channels = rankedChannels,
                watchedIds = watchedIds,
                dismissedIds = dismissedIds,
                penalizedTopics = penalizedTopics,
                penalizedChannels = penalizedChannels,
            )
        }

        internal fun extractTerms(title: String): List<Pair<String, Boolean>> {
            val tokens = normalizeText(title)
                .split(' ')
                .filter { it.isNotBlank() }
            if (tokens.isEmpty()) return emptyList()

            val result = LinkedHashMap<String, Boolean>() // term -> isBigram
            for (i in tokens.indices) {
                val tok = tokens[i]
                if (isMeaningfulUnigram(tok)) {
                    result.putIfAbsent(tok, false)
                }
                if (i + 1 < tokens.size) {
                    val next = tokens[i + 1]
                    if (isMeaningfulBigram(tok, next)) {
                        result["$tok $next"] = true
                    }
                }
            }
            return result.entries.map { it.key to it.value }
        }

        private fun normalizeText(text: String): String =
            text.lowercase(Locale.US)
                .replace(Regex("""https?://\S+"""), " ")
                .replace(Regex("""[^a-z0-9+#\s]"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()

        private fun containsPhrase(normalizedText: String, phrase: String): Boolean {
            if (normalizedText.isEmpty() || phrase.isEmpty()) return false
            val paddedText = " $normalizedText "
            val paddedPhrase = " $phrase "
            return paddedText.contains(paddedPhrase)
        }

        private fun isMeaningfulUnigram(tok: String): Boolean {
            if (tok in STOP_WORDS) return false
            if (tok in SHORT_ACRO) return true
            if (tok.length < 3) return false
            if (tok.all { it.isDigit() }) return false
            return true
        }

        private fun isMeaningfulBigram(a: String, b: String): Boolean {
            if (a in STOP_WORDS) return false
            val aOk = a.length >= 2 && !a.all { it.isDigit() }
            if (!aOk) return false
            val bIsVersion = b in VERSION_TOKENS
            if (bIsVersion) return a.length >= 2 && a !in GENERIC_VERSION_PREFIX
            if (b in STOP_WORDS) return false
            return b.length >= 3 || b in SHORT_ACRO
        }

        private fun formatTopicLabel(key: String): String =
            key.split(' ').joinToString(" ") { part ->
                when {
                    part in UPPERCASE_LABELS -> part.uppercase(Locale.US)
                    part.all { it.isDigit() } -> part
                    else -> part.replaceFirstChar { it.titlecase(Locale.US) }
                }
            }

        private val SHORT_ACRO = setOf("ai", "f1", "cs", "vr", "uk", "us", "pc", "js", "ts", "go", "c++", "c#", "ui", "ux", "dj")

        private val UPPERCASE_LABELS = setOf(
            "gta", "ai", "f1", "cs", "cs2", "vr", "pc", "ps5", "rpg", "fps", "mmo", "diy",
            "ui", "ux", "ios", "api", "sql", "css", "html", "nba", "nfl", "ufc", "wwe", "bmw",
            "v", "vi", "iv", "iii", "ii", "hd", "dj", "asmr", "ted", "bbc", "nyc", "la",
        )

        private val VERSION_TOKENS = setOf(
            "1", "2", "3", "4", "5", "6", "7", "8", "9", "10",
            "ii", "iii", "iv", "v", "vi", "2d", "3d",
        )

        private val GENERIC_VERSION_PREFIX = setOf(
            "part", "ep", "episode", "day", "week", "month", "year", "chapter",
            "season", "top", "best", "level", "rank", "round", "stage", "vol", "no",
        )

        private val STOP_WORDS = setOf(
            "the", "and", "for", "with", "from", "that", "this", "what", "when", "where",
            "why", "how", "who", "you", "your", "are", "was", "were", "have", "has", "had",
            "not", "but", "all", "can", "will", "just", "about", "into", "over", "after",
            "out", "off", "more", "most", "very", "too", "only", "new", "best", "top",
            "official", "video", "videos", "full", "free", "live", "stream", "watch",
            "clip", "clips", "shorts", "short", "part", "episode", "feat", "ft", "vs",
            "ever", "really", "actually", "every", "never", "always", "make", "made",
            "get", "got", "one", "two", "three", "day", "days", "week", "weeks", "year",
            "years", "2023", "2024", "2025", "2026", "2027", "its", "they", "them", "their",
            "our", "his", "her", "she", "him", "dont", "cant", "wont", "didnt", "isnt",
            "need", "hear", "show", "boss", "please", "try", "trying", "tried", "now",
            "here", "there", "then", "than", "also", "like", "know", "want", "good", "bad",
            "big", "real", "first", "last", "next", "back", "still", "being", "been",
            "doing", "done", "going", "went", "come", "came", "take", "took", "look",
        )
    }
}
