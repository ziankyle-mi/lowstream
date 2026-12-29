package dev.lowstream.app.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

/**
 * Bounded 100 MB on-disk LRU cache for Media3 segments.
 * Enables instant ±10s rewinds, scrubbing back, and quick replays without re-downloading.
 */
@OptIn(UnstableApi::class)
object MediaCache {
    const val DIR_NAME = "media_cache"
    private const val MAX_CACHE_BYTES = 100L * 1024L * 1024L

    @Volatile
    private var instance: SimpleCache? = null

    fun get(context: Context): SimpleCache {
        return instance ?: synchronized(this) {
            instance ?: SimpleCache(
                File(context.applicationContext.cacheDir, DIR_NAME),
                LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES),
                StandaloneDatabaseProvider(context.applicationContext),
            ).also { instance = it }
        }
    }

    /** Safely evicts all cached entries without breaking an active PlayerService cache handle. */
    fun clearAll(context: Context) {
        synchronized(this) {
            val active = instance
            if (active != null) {
                active.keys.toList().forEach { key ->
                    runCatching { active.removeResource(key) }
                }
            } else {
                File(context.applicationContext.cacheDir, DIR_NAME).deleteRecursively()
            }
        }
    }
}
