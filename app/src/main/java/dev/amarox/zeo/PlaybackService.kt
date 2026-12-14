package dev.amarox.zeo

import android.app.PendingIntent
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import java.util.concurrent.Executors

@OptIn(UnstableApi::class) // session resumption + tag metadata
/** Owns the player. Media3 gives us the notification, lock screen and headset controls from this. */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()

    // Time the current song has actually played, for the play count (reset on every song change or repeat).
    private var listened = 0L
    private var counted = false

    // Every 5 s while playing: save the position (a killed app resumes close to it) and count a listen past Stats.threshold.
    private val tick = object : Runnable {
        override fun run() {
            session?.player?.let {
                if (it.isPlaying) {
                    Playback.savePosition(this@PlaybackService, it)
                    listened += 5_000
                    val id = it.currentMediaItem?.mediaId
                    if (!counted && id != null && listened >= Stats.threshold(it.duration)) {
                        counted = true
                        Stats.played(this@PlaybackService, id)
                    }
                }
            }
            main.postDelayed(this, 5_000)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true) // pause when headphones are unplugged
            .build()
        player.addListener(object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) {
                if (events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_REPEAT_MODE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION)) {
                    Playback.save(this@PlaybackService, p)
                } else if (events.contains(Player.EVENT_IS_PLAYING_CHANGED)) {
                    Playback.savePosition(this@PlaybackService, p)
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                listened = 0
                counted = false
            }

            override fun onTracksChanged(tracks: Tracks) {
                val id = player.currentMediaItem?.mediaId ?: return
                if (!tracks.isEmpty) Playback.embeddedLyrics = id to embeddedLyrics(tracks)
            }
        })
        session = MediaSession.Builder(this, player)
            .setSessionActivity(
                PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            )
            .setCallback(object : MediaSession.Callback {
                // Items arriving from a controller lose their playback URI; restore it from requestMetadata.
                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>,
                ): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFuture(
                    mediaItems.map { it.buildUpon().setUri(it.requestMetadata.mediaUri).build() }.toMutableList()
                )

                // System media controls (and Bluetooth play) after the app was closed: pick up the last session.
                override fun onPlaybackResumption(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    isForPlayback: Boolean,
                ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                    val result = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
                    io.execute {
                        val r = Playback.restore(this@PlaybackService)
                        main.post { r?.let { player.repeatMode = it.second } }
                        if (r != null) result.set(r.first) else result.setException(IllegalStateException("nothing to resume"))
                    }
                    return result
                }
            })
            .build()
        // Opening the app: load the last session paused, like the viewer's restore.
        io.execute {
            val r = Playback.restore(this) ?: return@execute
            main.post {
                if (player.mediaItemCount == 0) {
                    player.setMediaItems(r.first.mediaItems, r.first.startIndex, r.first.startPositionMs)
                    player.repeatMode = r.second
                    player.prepare()
                }
            }
        }
        main.post(tick)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
        main.removeCallbacks(tick)
        io.shutdown()
        session?.run {
            Playback.save(this@PlaybackService, player)
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }
}
