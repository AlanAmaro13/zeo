package dev.amarox.zeo

import android.os.Build
import android.util.Size
import androidx.annotation.RequiresApi
import androidx.core.net.toUri
import coil3.ImageLoader
import coil3.Uri
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.request.Options
import coil3.size.Dimension
import java.io.IOException

/**
 * Each song's own embedded cover, via MediaStore's thumbnail of the audio file (Android 10+).
 * MediaStore's album art is per album, so songs sharing an album name would otherwise share (or lack) a cover.
 */
class SongCoverFetcher(private val uri: android.net.Uri, private val options: Options) : Fetcher {
    @RequiresApi(29) // only created by Factory on 29+
    override suspend fun fetch(): FetchResult {
        // Decode at the size shown (a 48dp row needs ~150 px, not 640): this is what kept long lists from scrolling smoothly.
        val px = (options.size.width as? Dimension.Pixels)?.px?.coerceIn(96, 1024) ?: 512
        return try {
            ImageFetchResult(options.context.contentResolver.loadThumbnail(uri, Size(px, px), null).asImage(), isSampled = true, dataSource = DataSource.DISK)
        } catch (e: IOException) {
            noCover += uri.toString() // songs without art would otherwise re-read the file on every scroll past
            throw e
        }
    }

    class Factory : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? =
            if (Build.VERSION.SDK_INT >= 29 && data.scheme == "content" && data.authority == "media" && data.path?.contains("/audio/media/") == true)
                SongCoverFetcher(data.toString().toUri(), options) else null
    }

    companion object {
        /** Songs known to have no cover this run (the UI skips loading them). */
        val noCover: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    }
}
