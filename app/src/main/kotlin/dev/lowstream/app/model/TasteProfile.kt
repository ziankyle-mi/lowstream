package dev.lowstream.app.model

import java.util.Locale
import kotlin.math.ceil
import kotlin.math.exp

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
    val isFollowed: Boolean = false,
)

data class RecoQuery(
    val query: String,
    val weight: Double,
)

/**
 * Purely local, on-device interest-point profile derived from watch history,
 * Watch Later, bookmarks, and locally followed creators. No accounts or external tracking.
 */
data class TasteProfile(
    val topics: List<InterestTopic>,
    val channels: List<ChannelAffinity>,
    val watchedIds: Set<String>,
    val dismissedIds: Set<String> = emptySet(),
    val penalizedTopics: Map<String, Double> = emptyMap(),
    val penalizedChannels: Set<String> = emptySet(),
    val followedChannels: List<ChannelAffinity> = emptyList(),
    val signalUnits: Double = 0.0,
    val personalizationShare: Double = 0.0,
) {
    val isPersonalized: Boolean get() = topics.isNotEmpty() || channels.isNotEmpty() || followedChannels.isNotEmpty()

    /** Top human-readable labels for the quiet "for you" bar on the Top feed. */
    fun summaryLabels(max: Int = 3): List<String> {
        val labels = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        for (ch in followedChannels.take(2)) {
            val clean = ch.name.trim()
            if (clean.isNotBlank() && seen.add(clean.lowercase(Locale.US))) {
                labels += clean
                if (labels.size >= max) return labels
            }
        }
        for (topic in topics) {
            if (seen.add(topic.label.lowercase(Locale.US))) {
                labels += topic.label
                if (labels.size >= max) return labels
            }
        }
        for (ch in channels) {
            val clean = ch.name.trim()
            if (clean.isNotBlank() && seen.add(clean.lowercase(Locale.US))) {
                labels += clean
                if (labels.size >= max) return labels
            }
        }
        return labels
    }

    /**
     * Weighted search queries proportional to accumulated interest points and followed creators.
     * On a cold-start profile (e.g. 1 watched video), keeps queries restrained so a single click
     * never spawns a wall of identical topic searches.
     */
    fun recommendationQueries(maxQueries: Int = 4): List<RecoQuery> {
        if (!isPersonalized) return emptyList()
        val picked = mutableListOf<RecoQuery>()

        // Followed creators always earn explicit discovery queries so similar/related creators appear.
        val followedQuota = when {
            followedChannels.isEmpty() -> 0
            topics.isEmpty() -> maxQueries
            followedChannels.size == 1 -> 1
            else -> 2.coerceAtMost(maxQueries)
        }
        val topFollowed = followedChannels.take(followedQuota)
        topFollowed.forEachIndexed { idx, ch ->
            val w = if (idx == 0) 0.42 else 0.28
            picked += RecoQuery(ch.name, w)
        }

        val topicSlots = (maxQueries - picked.size).coerceAtLeast(0)
        val topTopics = topics.take(topicSlots.coerceAtLeast(1))
        val totalPts = topTopics.sumOf { it.points }.coerceAtLeast(1.0)

        if (topicSlots > 0 && topTopics.isNotEmpty()) {
            val lead = topTopics.first()
            val leadShare = lead.points / totalPts
            val isRepeatedFocus = lead.videoCount >= 3 && signalUnits >= 3.0 &&
                leadShare >= 0.62 && (topTopics.size == 1 || lead.points >= topTopics[1].points * 2.2)

            if (isRepeatedFocus) {
                picked += RecoQuery(lead.key, 0.56)
                val topChannel = channels.firstOrNull { !it.name.equals(lead.label, ignoreCase = true) }
                val second = topTopics.getOrNull(1)
                if (topicSlots >= 2) {
                    if (second != null && second.points >= lead.points * 0.22) {
                        picked += RecoQuery("${lead.key} ${second.key}", 0.26)
                        if (topicSlots >= 3) picked += RecoQuery(second.key, 0.18)
                    } else if (topChannel != null) {
                        picked += RecoQuery("${lead.key} ${topChannel.name}", 0.26)
                        if (topicSlots >= 3) picked += RecoQuery(topChannel.name, 0.18)
                    } else {
                        picked += RecoQuery("${lead.key} highlights", 0.26)
                    }
                }
            } else {
                // Cold-start protection: with 1–2 watched videos and no follows, emit at most 2 concise queries.
                val limit = if (signalUnits < 2.2 && followedChannels.isEmpty()) topicSlots.coerceAtMost(2) else topicSlots
                topTopics.take(limit).forEach { t ->
                    picked += RecoQuery(t.key, (t.points / totalPts).coerceIn(0.18, 0.65))
                }
            }
        } else if (picked.isEmpty()) {
            val topCh = channels.take(maxQueries)
            val chTotal = topCh.sumOf { it.points }.coerceAtLeast(1.0)
            topCh.forEach { ch ->
                picked += RecoQuery(ch.name, (ch.points / chTotal).coerceIn(0.2, 0.7))
            }
        }

        val distinct = picked.distinctBy { it.query.lowercase(Locale.US) }.take(maxQueries)
        val sum = distinct.sumOf { it.weight }.coerceAtLeast(0.01)
        return distinct.map { it.copy(weight = it.weight / sum) }
    }

    /** Scores how strongly a candidate video matches the user's accumulated taste & followed creators. */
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
        val followedMatch = followedChannels.firstOrNull {
            (it.url.isNotBlank() && it.url.equals(video.channelUrl, ignoreCase = true)) ||
                (normChannel.isNotBlank() && it.name.lowercase(Locale.US) == normChannel)
        }
        if (followedMatch != null) {
            score += 24.0 + followedMatch.points * 0.5
        } else {
            val chMatch = channels.firstOrNull {
                (it.url.isNotBlank() && it.url.equals(video.channelUrl, ignoreCase = true)) ||
                    (normChannel.isNotBlank() && it.name.lowercase(Locale.US) == normChannel)
            }
            if (chMatch != null) {
                score += chMatch.points * 0.65
            }
        }
        if (normChannel.isNotBlank() && normChannel in penalizedChannels) {
            score -= 22.0
        }
        return score
    }

    /**
     * Merges candidates from weighted personalized buckets alongside a diverse discovery bucket,
     * scaling personalization by profile confidence so 1 watched video never hijacks the feed.
     * Enforces per-channel caps and prevents consecutive duplicate creators.
     */
    fun rankRecommendations(
        buckets: List<Pair<Double, List<VideoItem>>>,
        limit: Int = 24,
        discoveryBucket: List<VideoItem> = emptyList(),
    ): List<VideoItem> {
        val seen = HashSet<String>(watchedIds + dismissedIds)

        val personalBuckets = buckets.mapNotNull { (weight, items) ->
            val fresh = items
                .filter { it.id !in seen && (it.durationSec == 0L || it.durationSec >= 60L) }
                .distinctBy { it.id }
                .sortedByDescending { scoreVideo(it) }
                .filter { scoreVideo(it) > -20.0 }
            if (fresh.isEmpty() || weight <= 0.0) null else Triple(weight, fresh.toMutableList(), true)
        }

        // Preserve natural diversity order inside the discovery bucket (filter out watched/dismissed/penalized only).
        val cleanDiscovery = discoveryBucket
            .filter { v ->
                v.id !in seen &&
                    (v.durationSec == 0L || v.durationSec >= 60L) &&
                    !isPenalizedCandidate(v)
            }
            .distinctBy { it.id }
            .toMutableList()

        val allBuckets = mutableListOf<Triple<Double, MutableList<VideoItem>, Boolean>>()
        val personalWeightSum = personalBuckets.sumOf { it.first }.coerceAtLeast(0.01)

        if (personalBuckets.isNotEmpty() && cleanDiscovery.isNotEmpty()) {
            val pShare = personalizationShare.coerceIn(0.24, 0.80)
            val dShare = (1.0 - pShare).coerceAtLeast(0.20)
            personalBuckets.forEach { (w, list, isPersonal) ->
                allBuckets += Triple((w / personalWeightSum) * pShare, list, isPersonal)
            }
            allBuckets += Triple(dShare, cleanDiscovery, false)
        } else if (personalBuckets.isNotEmpty()) {
            personalBuckets.forEach { (w, list, isPersonal) ->
                allBuckets += Triple(w / personalWeightSum, list, isPersonal)
            }
        } else if (cleanDiscovery.isNotEmpty()) {
            allBuckets += Triple(1.0, cleanDiscovery, false)
        } else {
            return emptyList()
        }

        val maxPersonalSlots = if (cleanDiscovery.isNotEmpty() && personalizationShare > 0.0) {
            ceil(limit * personalizationShare.coerceIn(0.24, 0.80)).toInt().coerceAtLeast(2)
        } else {
            limit
        }
        val maxPerChannel = (limit / 7).coerceIn(2, 4)

        val result = mutableListOf<VideoItem>()
        val credits = DoubleArray(allBuckets.size)
        val channelCounts = mutableMapOf<String, Int>()
        var lastChannel = ""
        var personalPicked = 0

        while (result.size < limit) {
            var bestIdx = -1
            var bestCredit = Double.NEGATIVE_INFINITY
            val personalCapped = personalPicked >= maxPersonalSlots &&
                allBuckets.any { !it.third && it.second.isNotEmpty() }

            for (i in allBuckets.indices) {
                val (weight, list, isPersonal) = allBuckets[i]
                if (list.isEmpty()) continue
                if (personalCapped && isPersonal) continue
                credits[i] += weight
                if (credits[i] > bestCredit) {
                    bestCredit = credits[i]
                    bestIdx = i
                }
            }
            if (bestIdx == -1) break
            credits[bestIdx] -= 1.0

            val (_, list, isPersonal) = allBuckets[bestIdx]
            // Prefer an unseen video that isn't from the immediately previous creator and respects per-channel cap.
            val pickIdx = list.indexOfFirst { v ->
                val chKey = v.channelName.trim().lowercase(Locale.US)
                v.id !in seen &&
                    (chKey.isEmpty() || chKey != lastChannel) &&
                    (chKey.isEmpty() || (channelCounts[chKey] ?: 0) < maxPerChannel)
            }.takeIf { it >= 0 }
                ?: list.indexOfFirst { v ->
                    val chKey = v.channelName.trim().lowercase(Locale.US)
                    v.id !in seen && (chKey.isEmpty() || chKey != lastChannel)
                }.takeIf { it >= 0 }
                ?: list.indexOfFirst { it.id !in seen }

            if (pickIdx < 0) {
                list.clear()
                continue
            }
            val chosen = list.removeAt(pickIdx)
            seen.add(chosen.id)
            result.add(chosen)
            if (isPersonal) personalPicked++
            val chKey = chosen.channelName.trim().lowercase(Locale.US)
            if (chKey.isNotBlank()) {
                channelCounts[chKey] = (channelCounts[chKey] ?: 0) + 1
                lastChannel = chKey
            } else {
                lastChannel = ""
            }
        }
        return result
    }

    private fun isPenalizedCandidate(video: VideoItem): Boolean {
        val normChannel = video.channelName.trim().lowercase(Locale.US)
        if (normChannel.isNotBlank() && normChannel in penalizedChannels) return true
        val normTitle = normalizeText(video.title)
        var penaltySum = 0.0
        for ((term, penalty) in penalizedTopics) {
            if (containsPhrase(normTitle, term)) penaltySum += penalty
        }
        return penaltySum >= 28.0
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
            val followedKeys = mutableSetOf<String>()
            val dismissedIds = notInterested.map { it.videoId }.toSet()
            val penalizedTopics = mutableMapOf<String, Double>()
            val penalizedChannels = mutableSetOf<String>()

            var signalUnits = 0.0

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
                if (video.id !in dismissedIds) {
                    val recency = 1.0 / (1.0 + idx * 0.10)
                    val completion = video.watchedProgress.coerceIn(0f, 1f)
                    val engagement = 1.0 + completion * 1.5
                    addVideoSignal(video, 10.0 * recency * engagement)
                    signalUnits += (0.55 + completion * 0.45) * recency
                }
            }

            // Explicit saves & bookmarks carry strong intent
            watchLater.take(25).forEach {
                if (it.id !in dismissedIds) {
                    addVideoSignal(it, 11.0)
                    signalUnits += 0.9
                }
            }
            bookmarks.take(25).forEach {
                if (it.video.id !in dismissedIds) {
                    addVideoSignal(it.video, 13.0)
                    signalUnits += 1.0
                }
            }

            // Followed creators carry high deliberate affinity + strong signal weight
            subscriptions.take(30).forEachIndexed { idx, ch ->
                val chName = ch.name.trim()
                if (chName.isNotBlank()) {
                    val key = chName.lowercase(Locale.US)
                    followedKeys.add(key)
                    val recency = 1.0 / (1.0 + idx * 0.04)
                    val prev = channelPoints[key]?.second ?: 0.0
                    channelPoints[key] = chName to (prev + 28.0 * recency)
                    if (ch.url.isNotBlank()) channelUrls[key] = ch.url
                    signalUnits += 2.4 * recency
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

            // Reward repeated topics while dropping any topic containing an explicitly rejected term.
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
                .filter { it.value.second >= 6.0 && it.key !in penalizedChannels }
                .map { (key, pair) ->
                    ChannelAffinity(
                        name = pair.first,
                        url = channelUrls[key].orEmpty(),
                        points = pair.second,
                        isFollowed = key in followedKeys,
                    )
                }
                .sortedByDescending { it.points }
                .take(10)

            val followedChannels = rankedChannels.filter { it.isFollowed }
            val hasSignals = filteredTopics.isNotEmpty() || rankedChannels.isNotEmpty()
            val personalizationShare = if (!hasSignals) 0.0
            else (1.0 - exp(-signalUnits * 0.28)).coerceIn(0.26, 0.78)

            val watchedIds = history.map { it.id }.toSet()
            return TasteProfile(
                topics = filteredTopics,
                channels = rankedChannels,
                watchedIds = watchedIds,
                dismissedIds = dismissedIds,
                penalizedTopics = penalizedTopics,
                penalizedChannels = penalizedChannels,
                followedChannels = followedChannels,
                signalUnits = signalUnits,
                personalizationShare = personalizationShare,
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
