package dev.amarox.zeo

import android.Manifest
import android.app.Activity
import android.app.RecoverableSecurityException
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.result.IntentSenderRequest
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil3.ImageLoader
import coil3.SingletonImageLoader
import com.google.common.util.concurrent.ListenableFuture
import dev.amarox.zeo.ui.Ask
import dev.amarox.zeo.ui.AskDialog
import dev.amarox.zeo.ui.LibraryScreen
import dev.amarox.zeo.ui.LocalInox
import dev.amarox.zeo.ui.MiniPlayer
import dev.amarox.zeo.ui.Splash
import dev.amarox.zeo.ui.NowPlayingScreen
import dev.amarox.zeo.ui.PermissionScreen
import dev.amarox.zeo.ui.SettingsScreen
import dev.amarox.zeo.ui.ZeoTheme
import dev.amarox.zeo.ui.Design
import dev.amarox.zeo.ui.design
import dev.amarox.zeo.ui.rememberPlayerState
import dev.amarox.zeo.ui.savedNightMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {
    private var controller by mutableStateOf<MediaController?>(null)
    private var controllerFuture: ListenableFuture<MediaController>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(savedNightMode(this))
        design = Design.load(this)
        Stats.load(this)
        super.onCreate(savedInstanceState)
        SingletonImageLoader.setSafe { ImageLoader.Builder(it).components { add(SongCoverFetcher.Factory()) }.build() }
        enableEdgeToEdge()
        setContent { ZeoTheme { App(controller) } }
    }

    override fun onStart() {
        super.onStart()
        val future = MediaController.Builder(this, SessionToken(this, ComponentName(this, PlaybackService::class.java))).buildAsync()
        // cancelled when onStop comes first (screen off, quick app switch): then there is no controller to keep
        future.addListener({ if (!future.isCancelled) controller = future.get() }, ContextCompat.getMainExecutor(this))
        controllerFuture = future
    }

    override fun onStop() {
        controllerFuture?.let(MediaController::releaseFuture)
        controller = null
        super.onStop()
    }
}

private val AUDIO_PERMISSION =
    if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

@Composable
private fun App(player: Player?) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, AUDIO_PERMISSION) == PackageManager.PERMISSION_GRANTED)
    }
    var denied by rememberSaveable { mutableStateOf(false) }
    // The user may grant access in system settings and come back.
    LifecycleResumeEffect(Unit) {
        granted = ContextCompat.checkSelfPermission(context, AUDIO_PERMISSION) == PackageManager.PERMISSION_GRANTED
        onPauseOrDispose {}
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        denied = !it
    }
    // Android 13+: without this the playback notification can be hidden, and watch apps (Mi Fitness, Wear OS)
    // and some lock screens find the player through it. Asked once, after music access; Android stops asking after 2 "no"s.
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    var askedNotify by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(granted) {
        if (granted && !askedNotify && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) { askedNotify = true; notify.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }
    var screen by rememberSaveable { mutableStateOf("library") }
    var splash by rememberSaveable { mutableStateOf(true) }
    // shortcut: loads once per launch, add a MediaStore ContentObserver if users expect live refresh.
    var songs by remember { mutableStateOf<List<MediaItem>?>(null) }
    LaunchedEffect(granted) { if (granted) songs = withContext(Dispatchers.IO) { loadSongs(context) } }
    val state = player?.let { rememberPlayerState(it) }
    val playlists = remember { Playlists(context.filesDir) }
    val ask = remember { Ask() }

    // ---- deleting a song file ----
    var pending by remember { mutableStateOf<MediaItem?>(null) }
    val deletedMsg = stringResource(R.string.deleted)
    val failedMsg = stringResource(R.string.delete_failed)
    fun gone(x: MediaItem) {
        songs = songs?.filter { it.mediaId != x.mediaId }
        playlists.forget(x.mediaId)
        Stats.rate(context, x.mediaId, null)
        player?.let { p -> (p.mediaItemCount - 1 downTo 0).filter { p.getMediaItemAt(it).mediaId == x.mediaId }.forEach(p::removeMediaItem) }
        Toast.makeText(context, deletedMsg, Toast.LENGTH_SHORT).show()
    }
    fun tryDelete(x: MediaItem) =
        runCatching { context.contentResolver.delete(x.mediaId.toUri(), null, null) > 0 }.getOrDefault(false)
    // Android 11+: the system's own confirm dialog deletes. Android 10: it only grants access, so delete again after.
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val x = pending ?: return@rememberLauncherForActivityResult
        pending = null
        if (r.resultCode == Activity.RESULT_OK) {
            if (Build.VERSION.SDK_INT >= 30 || tryDelete(x)) gone(x) else Toast.makeText(context, failedMsg, Toast.LENGTH_SHORT).show()
        }
    }
    // Android 8-9: deleting needs the storage write permission (granted without a prompt when reading is).
    val write = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val x = pending ?: return@rememberLauncherForActivityResult
        pending = null
        if (ok && tryDelete(x)) gone(x) else Toast.makeText(context, failedMsg, Toast.LENGTH_SHORT).show()
    }
    val confirmFmt = stringResource(R.string.confirm_delete_song)
    val delete = { x: MediaItem ->
        val uri = x.mediaId.toUri()
        when {
            Build.VERSION.SDK_INT >= 30 -> {
                pending = x
                consent.launch(IntentSenderRequest.Builder(MediaStore.createDeleteRequest(context.contentResolver, listOf(uri)).intentSender).build())
            }
            else -> ask.confirm(confirmFmt.format(x.mediaMetadata.title)) {
                if (Build.VERSION.SDK_INT == 29) {
                    try {
                        if (context.contentResolver.delete(uri, null, null) > 0) gone(x) else Toast.makeText(context, failedMsg, Toast.LENGTH_SHORT).show()
                    } catch (e: RecoverableSecurityException) {
                        pending = x
                        consent.launch(IntentSenderRequest.Builder(e.userAction.actionIntent.intentSender).build())
                    }
                } else {
                    pending = x
                    write.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }
            }
        }
    }

    Box(Modifier.fillMaxSize().background(LocalInox.current.bg)) {
        when {
            !granted -> PermissionScreen(
                denied,
                onRequest = { launcher.launch(AUDIO_PERMISSION) },
                onOpenSettings = {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    )
                },
            )
            screen == "settings" -> SettingsScreen { screen = "library" }
            else -> Column {
                LibraryScreen(songs, state, playlists, ask, { screen = "settings" }, delete, Modifier.weight(1f))
                if (state?.item != null) MiniPlayer(state) { screen = "player" }
            }
        }
        AnimatedVisibility(
            visible = screen == "player" && state?.item != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            state?.let { NowPlayingScreen(it, playlists) { screen = "library" } }
        }
        AskDialog(ask)
        AnimatedVisibility(splash, enter = EnterTransition.None, exit = fadeOut(tween(300))) { Splash { splash = false } }
    }
}
