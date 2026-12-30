package com.ae.mediaplayer

import android.Manifest
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.ae.mediaplayer.core.engine.DeckEngine
import com.ae.mediaplayer.core.engine.service.AePlaybackService
import com.ae.mediaplayer.core.library.model.AeMediaType
import com.ae.mediaplayer.core.library.model.HomeBackgroundBehavior
import com.ae.mediaplayer.core.ui.theme.AeMediaPlayerTheme
import com.ae.mediaplayer.feature.player.AePlayerScreen
import com.ae.mediaplayer.feature.player.PlayerViewModel
import com.ae.mediaplayer.feature.player.extractor.AudioExtractorScreen
import com.ae.mediaplayer.feature.player.extractor.AudioExtractorViewModel
import com.ae.mediaplayer.feature.player.generator.DubstepGeneratorScreen
import com.ae.mediaplayer.feature.player.generator.DubstepGeneratorViewModel
import com.ae.mediaplayer.feature.player.instruments.InstrumentsScreen
import com.ae.mediaplayer.feature.player.instruments.InstrumentsViewModel
import com.ae.mediaplayer.feature.player.mixer.DjMixerViewModel
import com.ae.mediaplayer.ui.AeHomeShell
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@UnstableApi
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var deckEngine: DeckEngine

    private val libraryViewModel: LibraryViewModel by viewModels()
    private val playerViewModel: PlayerViewModel by viewModels()
    private val djMixerViewModel: DjMixerViewModel by viewModels()
    private val dubstepGeneratorViewModel: DubstepGeneratorViewModel by viewModels()
    private val instrumentsViewModel: InstrumentsViewModel by viewModels()
    private val audioExtractorViewModel: AudioExtractorViewModel by viewModels()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var showFullPlayer by mutableStateOf(false)
    private var showDubstepGenerator by mutableStateOf(false)
    private var showInstruments by mutableStateOf(false)
    private var showAudioExtractor by mutableStateOf(false)
    private var isInPipMode by mutableStateOf(false)
    private var lastBackPressedMs: Long = 0L

    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_PIP_PLAY_PAUSE -> deckEngine.togglePlayPause()
                ACTION_PIP_REWIND -> deckEngine.seekBy(-10_000L)
                ACTION_PIP_FORWARD -> deckEngine.seekBy(10_000L)
            }
            updatePipParamsIfSupported()
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        libraryViewModel.refreshLibrary()
    }

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) djMixerViewModel.setMicEnabled(true)
    }

    private val mediaProjectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            djMixerViewModel.startRecording(result.resultCode, result.data)
        } else {
            // Fallback gracefully to Mic-only recording if capture dialog is declined
            djMixerViewModel.startRecording(null, null)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        connectMediaSessionService()
        registerPipReceiver()
        requestNeededPermissions()
        handleIncomingIntent(intent)

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val deckState by libraryViewModel.deckState.collectAsState()
            val videos by libraryViewModel.videos.collectAsState()

            AeMediaPlayerTheme {
                if (showAudioExtractor) {
                    AudioExtractorScreen(
                        viewModel = audioExtractorViewModel,
                        deviceVideos = videos,
                        onBack = { showAudioExtractor = false },
                        onPlayExtracted = {
                            showAudioExtractor = false
                            showFullPlayer = true
                        },
                        onShareExtracted = { uri, mime -> shareMediaUri(uri, mime, "Share Extracted Audio") },
                        onSentToDeck = { showAudioExtractor = false }
                    )
                } else if (showFullPlayer && deckState.currentItem != null) {
                    AePlayerScreen(
                        viewModel = playerViewModel,
                        isInPipMode = isInPipMode,
                        onEnterPip = { enterVideoPip() },
                        onExtractAudio = { uri, title ->
                            audioExtractorViewModel.loadVideo(uri, title)
                            showAudioExtractor = true
                        },
                        onBack = { showFullPlayer = false }
                    )
                } else if (showDubstepGenerator) {
                    DubstepGeneratorScreen(
                        viewModel = dubstepGeneratorViewModel,
                        onBack = { showDubstepGenerator = false },
                        onSentToDeck = { showDubstepGenerator = false },
                        onShareSavedWav = { shareGeneratedDubstepWav() }
                    )
                } else if (showInstruments) {
                    InstrumentsScreen(
                        viewModel = instrumentsViewModel,
                        onBack = { showInstruments = false },
                        onSentToDeck = { showInstruments = false },
                        onShareSavedWav = { shareInstrumentWav() }
                    )
                } else {
                    BackHandler(enabled = true) {
                        val now = System.currentTimeMillis()
                        if (now - lastBackPressedMs < 2_000L) {
                            finish()
                        } else {
                            lastBackPressedMs = now
                            Toast.makeText(
                                this@MainActivity,
                                "Press back again to exit",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                    AeHomeShell(
                        windowSizeClass = windowSizeClass,
                        viewModel = libraryViewModel,
                        djMixerViewModel = djMixerViewModel,
                        onOpenPlayer = { showFullPlayer = true },
                        onOpenPermissionRequest = { requestNeededPermissions() },
                        onRequestToggleMic = { enable -> handleToggleMic(enable) },
                        onRequestStartRecording = { handleStartRecording() },
                        onShareExportedTrack = { shareLastRecording() },
                        onOpenGenerator = { showDubstepGenerator = true },
                        onOpenInstruments = { showInstruments = true },
                        onOpenExtractor = { showAudioExtractor = true }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
        if (isInPictureInPictureMode) {
            showFullPlayer = true
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val state = deckEngine.primaryDeckState.value
        val prefs = libraryViewModel.preferences.value
        val isVideoActive = showFullPlayer &&
            state.currentItem?.type == AeMediaType.VIDEO &&
            !state.isAudioOnlyMode &&
            state.isPlaying

        if (isVideoActive && prefs.homeBehavior == HomeBackgroundBehavior.AUTO_PIP) {
            enterVideoPip()
        }
        // When HomeBehavior is BACKGROUND_AUDIO, playback continues uninterrupted in AePlaybackService.
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipReceiver) }
        controllerFuture?.let { MediaController.releaseFuture(it) }
        super.onDestroy()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(AePlaybackService.EXTRA_OPEN_PLAYER, false)) {
            if (deckEngine.primaryDeckState.value.currentItem != null) {
                showFullPlayer = true
            }
            return
        }
        if (intent.action == Intent.ACTION_VIEW && intent.data != null) {
            val uri = intent.data!!
            libraryViewModel.playExternalUri(uri, intent.type)
            showFullPlayer = true
        }
    }

    private fun enterVideoPip() {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        val state = deckEngine.primaryDeckState.value
        if (state.currentItem?.type != AeMediaType.VIDEO || state.isAudioOnlyMode) return
        runCatching {
            enterPictureInPictureMode(buildPipParams())
        }
    }

    private fun updatePipParamsIfSupported() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            runCatching { setPictureInPictureParams(buildPipParams()) }
        }
    }

    private fun buildPipParams(): PictureInPictureParams {
        val state = deckEngine.primaryDeckState.value
        val ratio = state.videoAspectRatio.coerceIn(0.45f, 2.35f)
        val rational = Rational((ratio * 1000).toInt(), 1000)

        val playPauseAction = RemoteAction(
            Icon.createWithResource(
                this,
                if (state.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            ),
            if (state.isPlaying) "Pause" else "Play",
            if (state.isPlaying) "Pause playback" else "Resume playback",
            pipPendingIntent(ACTION_PIP_PLAY_PAUSE, 11)
        )
        val rewindAction = RemoteAction(
            Icon.createWithResource(this, android.R.drawable.ic_media_rew),
            "-10s",
            "Rewind 10 seconds",
            pipPendingIntent(ACTION_PIP_REWIND, 12)
        )
        val forwardAction = RemoteAction(
            Icon.createWithResource(this, android.R.drawable.ic_media_ff),
            "+10s",
            "Forward 10 seconds",
            pipPendingIntent(ACTION_PIP_FORWARD, 13)
        )

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(rational)
            .setActions(listOf(rewindAction, playPauseAction, forwardAction))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val prefs = libraryViewModel.preferences.value
            val autoEnter = prefs.homeBehavior == HomeBackgroundBehavior.AUTO_PIP &&
                showFullPlayer &&
                !state.isAudioOnlyMode &&
                state.currentItem?.type == AeMediaType.VIDEO &&
                state.isPlaying
            builder.setAutoEnterEnabled(autoEnter)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    private fun pipPendingIntent(action: String, code: Int): PendingIntent =
        PendingIntent.getBroadcast(
            this,
            code,
            Intent(action).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun registerPipReceiver() {
        val filter = IntentFilter().apply {
            addAction(ACTION_PIP_PLAY_PAUSE)
            addAction(ACTION_PIP_REWIND)
            addAction(ACTION_PIP_FORWARD)
        }
        ContextCompat.registerReceiver(this, pipReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private fun connectMediaSessionService() {
        val token = SessionToken(this, ComponentName(this, AePlaybackService::class.java))
        controllerFuture = MediaController.Builder(this, token).buildAsync()
    }

    private fun requestNeededPermissions() {
        val perms = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (!hasPermission(Manifest.permission.READ_MEDIA_VIDEO)) perms += Manifest.permission.READ_MEDIA_VIDEO
            if (!hasPermission(Manifest.permission.READ_MEDIA_AUDIO)) perms += Manifest.permission.READ_MEDIA_AUDIO
            if (!hasPermission(Manifest.permission.POST_NOTIFICATIONS)) perms += Manifest.permission.POST_NOTIFICATIONS
        } else {
            if (!hasPermission(Manifest.permission.READ_EXTERNAL_STORAGE)) perms += Manifest.permission.READ_EXTERNAL_STORAGE
        }
        if (perms.isNotEmpty()) {
            permissionLauncher.launch(perms.toTypedArray())
        } else {
            libraryViewModel.refreshLibrary()
        }
    }

    private fun handleToggleMic(enable: Boolean) {
        if (!enable) {
            djMixerViewModel.setMicEnabled(false)
            return
        }
        if (hasPermission(Manifest.permission.RECORD_AUDIO)) {
            djMixerViewModel.setMicEnabled(true)
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun handleStartRecording() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mediaProjectionLauncher.launch(mgr.createScreenCaptureIntent())
        } else {
            if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            } else {
                djMixerViewModel.startRecording(null, null)
            }
        }
    }

    private fun shareLastRecording() {
        val uri = djMixerViewModel.studioState.value.lastExportUri ?: return
        shareAudioWavUri(uri, "Export / Share Mix Track")
    }

    private fun shareGeneratedDubstepWav() {
        val uri = dubstepGeneratorViewModel.uiState.value.lastSavedUri ?: return
        shareAudioWavUri(uri, "Share Generated Dubstep WAV")
    }

    private fun shareInstrumentWav() {
        val uri = instrumentsViewModel.uiState.value.lastSavedUri ?: return
        shareAudioWavUri(uri, "Share Instrument Loop WAV")
    }

    private fun shareAudioWavUri(uri: android.net.Uri, title: String) {
        shareMediaUri(uri, "audio/wav", title)
    }

    private fun shareMediaUri(uri: android.net.Uri, mimeType: String, title: String) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { startActivity(Intent.createChooser(shareIntent, title)) }
    }

    private fun hasPermission(perm: String): Boolean =
        ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED

    companion object {
        private const val ACTION_PIP_PLAY_PAUSE = "com.ae.mediaplayer.PIP_PLAY_PAUSE"
        private const val ACTION_PIP_REWIND = "com.ae.mediaplayer.PIP_REWIND"
        private const val ACTION_PIP_FORWARD = "com.ae.mediaplayer.PIP_FORWARD"
    }
}
