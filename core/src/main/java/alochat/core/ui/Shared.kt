package alochat.core.ui

import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.compositionLocalOf
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import coil3.video.VideoFrameDecoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import androidx.lifecycle.repeatOnLifecycle
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import alochat.core.ApiException

/** Snackbar of the current screen (both apps provide one at the root). */
val LocalSnack = compositionLocalOf<SnackbarHostState> { error("no snackbar") }

/** A short, user-facing error text. */
fun Throwable.userMessage(): String = (this as? ApiException)?.message ?: "Something went wrong"

/** Runs [block], showing any failure in the snackbar. */
fun CoroutineScope.act(snack: SnackbarHostState, block: suspend () -> Unit) = launch {
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        snack.currentSnackbarData?.dismiss()
        snack.showSnackbar(e.userMessage())
    }
}

/**
 * Keeps a screen fresh without pull-to-refresh: reloads every [everyMs] while the screen is on top
 * (and right away when coming back to it). For data without realtime events, or when the socket may be closed
 * (banned accounts get no WebSocket).
 */
@androidx.compose.runtime.Composable
fun AutoRefresh(everyMs: Long = 10_000, key: Any? = Unit, load: suspend () -> Unit) {
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val latest = androidx.compose.runtime.rememberUpdatedState(load)
    androidx.compose.runtime.LaunchedEffect(owner, key, everyMs) {
        var first = true
        owner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            // the screen's own first load already ran; after that, refresh on every return
            if (!first) runCatching { latest.value() }
            first = false
            while (true) {
                kotlinx.coroutines.delay(everyMs)
                try { latest.value() } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            }
        }
    }
}

/** Image loader shared by both apps: authenticated OkHttp, GIF/WebP animation, video frames, bounded caches. */
fun xdImageLoader(context: Context, http: OkHttpClient): ImageLoader =
    ImageLoader.Builder(context)
        .components {
            add(OkHttpNetworkFetcherFactory(callFactory = { http }))
            add(coil3.gif.AnimatedImageDecoder.Factory())
            add(VideoFrameDecoder.Factory())
        }
        .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.2).build() }
        .diskCache { DiskCache.Builder().directory(context.cacheDir.resolve("images").toOkioPath()).maxSizeBytes(300L * 1024 * 1024).build() }
        .crossfade(150)
        .build()
