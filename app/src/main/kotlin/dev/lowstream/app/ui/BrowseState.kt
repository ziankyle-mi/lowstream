package dev.lowstream.app.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.lowstream.app.data.extractor.Results
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

class BrowseState(private val scope: CoroutineScope) {
    var results by mutableStateOf(Results())
        private set
    var loading by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    private var job: Job? = null

    fun clear() {
        job?.cancel()
        results = Results()
        loading = false
        failed = false
    }

    fun load(request: suspend () -> Results) {
        clear()
        fetch(request)
    }

    fun more() {
        if (!loading) results.next?.let { fetch(it) }
    }

    private fun fetch(request: suspend () -> Results) {
        loading = true
        failed = false
        job = scope.launch {
            try {
                val page = request()
                ensureActive()
                results = results.append(page)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ensureActive()
                failed = true
            }
            loading = false
        }
    }
}

@Composable
fun MoreResults(state: BrowseState) {
    if (state.results.next != null) {
        TextButton(onClick = state::more, enabled = !state.loading, modifier = Modifier.fillMaxWidth()) {
            Text(when {
                state.loading -> "Loading…"
                state.failed -> "Retry"
                else -> "Load more"
            })
        }
    }
}
