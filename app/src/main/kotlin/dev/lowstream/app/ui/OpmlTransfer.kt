package dev.lowstream.app.ui

import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import dev.lowstream.app.AppContainer
import dev.lowstream.app.model.ChannelItem
import dev.lowstream.app.model.knownId
import dev.lowstream.app.model.parseSubscriptionsOpml
import dev.lowstream.app.model.subscriptionsOpml
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_OPML_BYTES = 2 * 1024 * 1024

@Composable
fun rememberOpmlExportLauncher(
    subs: List<ChannelItem>,
    container: AppContainer,
    scope: CoroutineScope,
    snackbarHost: SnackbarHostState,
): ManagedActivityResultLauncher<String, android.net.Uri?> {
    val context = LocalContext.current
    return rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/xml")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val channels = subs.map { channel ->
                        if (channel.knownId() != null) channel
                        else channel.copy(id = container.extractor.channelId(channel.url))
                    }
                    val xml = subscriptionsOpml(channels)
                    requireNotNull(context.contentResolver.openOutputStream(uri))
                        .bufferedWriter(Charsets.UTF_8)
                        .use { it.write(xml) }
                }
                snackbarHost.showSnackbar("Subscriptions exported")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                snackbarHost.showSnackbar("Couldn’t save subscriptions. Check your connection and retry.")
            }
        }
    }
}

@Composable
fun rememberOpmlImportLauncher(
    container: AppContainer,
    scope: CoroutineScope,
    snackbarHost: SnackbarHostState,
): ManagedActivityResultLauncher<Array<String>, android.net.Uri?> {
    val context = LocalContext.current
    return rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val (parsedCount, addedCount) = withContext(Dispatchers.IO) {
                    val raw = context.contentResolver.openInputStream(uri)?.use { input ->
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(16 * 1024)
                        var total = 0
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > MAX_OPML_BYTES) error("File too large")
                            out.write(buf, 0, n)
                        }
                        out.toString(Charsets.UTF_8.name())
                    }.orEmpty()
                    val channels = parseSubscriptionsOpml(raw)
                    val added = container.repo.importSubscriptions(channels)
                    channels.size to added
                }
                val msg = when {
                    parsedCount == 0 -> "No YouTube channels found in that OPML file."
                    addedCount == 0 -> "All $parsedCount ${if (parsedCount == 1) "channel" else "channels"} already subscribed"
                    else -> "Imported $addedCount ${if (addedCount == 1) "channel" else "channels"}"
                }
                snackbarHost.showSnackbar(msg)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                snackbarHost.showSnackbar("Couldn’t read that OPML file.")
            }
        }
    }
}
