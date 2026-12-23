package dev.lowstream.app

import dev.lowstream.app.data.extractor.Results
import dev.lowstream.app.model.VideoItem
import dev.lowstream.app.ui.BrowseState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BrowseStateTest {
    private val video = VideoItem("v", "url", "Title", "Author", "channel")

    @Test fun oldCompletionCannotOverwriteNewSearch() = runTest {
        val state = BrowseState(this)
        val gate = CompletableDeferred<Unit>()
        state.load {
            withContext(NonCancellable) { gate.await() }
            Results(listOf(video))
        }
        runCurrent()
        state.load { Results(listOf(video.copy(id = "new"))) }
        runCurrent()
        gate.complete(Unit)
        runCurrent()
        assertEquals("new", state.results.videos.single().id)
        assertFalse(state.loading)
        assertFalse(state.failed)
    }

    @Test fun failedPageKeepsResultsAndRetryDeduplicates() = runTest {
        val state = BrowseState(this)
        var attempts = 0
        state.load {
            Results(listOf(video), next = {
                if (++attempts == 1) error("offline")
                Results(listOf(video, video.copy(id = "next")))
            })
        }
        runCurrent()
        state.more()
        runCurrent()
        assertTrue(state.failed)
        assertEquals(listOf(video), state.results.videos)
        state.more()
        runCurrent()
        assertEquals(listOf("v", "next"), state.results.videos.map { it.id })
        assertFalse(state.failed)
        state.clear()
        assertTrue(state.results.videos.isEmpty())
        assertNull(state.results.next)
    }
}
