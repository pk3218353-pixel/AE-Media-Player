package com.ae.mediaplayer.feature.player

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.provider.OpenableColumns
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.ae.mediaplayer.core.library.model.AeMediaType
import com.ae.mediaplayer.core.ui.components.AeGlassCard
import com.ae.mediaplayer.core.ui.components.aeTvFocusable
import com.ae.mediaplayer.core.ui.theme.AeColors
import com.ae.mediaplayer.core.ui.util.formatDuration
import kotlinx.coroutines.delay
import java.util.Locale

@UnstableApi
@Composable
fun AePlayerScreen(
    viewModel: PlayerViewModel,
    isInPipMode: Boolean,
    onEnterPip: () -> Unit,
    onExtractAudio: (android.net.Uri, String) -> Unit = { _, _ -> },
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val state by viewModel.deckState.collectAsState()
    val eqState by viewModel.equalizerState.collectAsState()
    val isFavorite by viewModel.isFavorite.collectAsState()
    val prefs by viewModel.preferences.collectAsState()

    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var activeSheet by remember { mutableStateOf<PlayerSheetType?>(null) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }

    // Pinch-to-zoom & pan state
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffsetX by remember { mutableFloatStateOf(0f) }
    var panOffsetY by remember { mutableFloatStateOf(0f) }

    // Gesture HUD overlay (brightness / volume / seek delta)
    var gestureLabel by remember { mutableStateOf<String?>(null) }
    var gestureIcon by remember { mutableStateOf<ImageVector?>(null) }
    var gestureTick by remember { mutableIntStateOf(0) }
    var containerSize by remember { mutableStateOf(IntSize(1, 1)) }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    var brightnessLevel by remember {
        mutableFloatStateOf(
            activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0f } ?: 0.6f
        )
    }

    val rootFocusRequester = remember { FocusRequester() }
    val subtitlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val name = queryDisplayName(context, uri) ?: "External Subtitle.srt"
            viewModel.addExternalSubtitle(uri, name)
        }
    }

    val showControls: () -> Unit = {
        controlsVisible = true
        interactionTick++
    }

    val showGestureHud: (String, ImageVector) -> Unit = { text, icon ->
        gestureLabel = text
        gestureIcon = icon
        gestureTick++
    }

    // Keep screen on during active video mode
    DisposableEffect(state.isAudioOnlyMode, state.isPlaying, prefs.keepScreenOnDuringVideo) {
        val window = activity?.window
        if (!state.isAudioOnlyMode && state.isPlaying && prefs.keepScreenOnDuringVideo) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Auto-hide video controls
    LaunchedEffect(controlsVisible, state.isPlaying, state.isAudioOnlyMode, interactionTick, activeSheet) {
        if (!state.isAudioOnlyMode && controlsVisible && state.isPlaying && activeSheet == null) {
            delay(4500L)
            controlsVisible = false
        }
    }

    // Auto-hide gesture HUD
    LaunchedEffect(gestureTick) {
        if (gestureLabel != null) {
            delay(1100L)
            gestureLabel = null
        }
    }

    LaunchedEffect(Unit) {
        runCatching { rootFocusRequester.requestFocus() }
    }

    BackHandler(enabled = !isInPipMode) {
        onBack()
    }

    val currentItem = state.currentItem
    val isVideoAsset = currentItem?.type == AeMediaType.VIDEO
    val showingVideo = isVideoAsset && !state.isAudioOnlyMode

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (showingVideo) Color.Black else AeColors.BackgroundDeep)
            .onSizeChanged { containerSize = it }
            .focusRequester(rootFocusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (keyEvent.key) {
                    Key.MediaPlayPause -> {
                        viewModel.togglePlayPause()
                        showControls()
                        true
                    }
                    Key.MediaPlay -> {
                        viewModel.play()
                        showControls()
                        true
                    }
                    Key.MediaPause -> {
                        viewModel.pause()
                        showControls()
                        true
                    }
                    Key.MediaFastForward -> {
                        viewModel.seekBy(10_000L)
                        showGestureHud("+10s", Icons.Rounded.Forward10)
                        true
                    }
                    Key.MediaRewind -> {
                        viewModel.seekBy(-10_000L)
                        showGestureHud("-10s", Icons.Rounded.Replay10)
                        true
                    }
                    Key.DirectionRight -> {
                        if (showingVideo && !controlsVisible) {
                            viewModel.seekBy(10_000L)
                            showGestureHud("+10s", Icons.Rounded.Forward10)
                            true
                        } else {
                            interactionTick++
                            false
                        }
                    }
                    Key.DirectionLeft -> {
                        if (showingVideo && !controlsVisible) {
                            viewModel.seekBy(-10_000L)
                            showGestureHud("-10s", Icons.Rounded.Replay10)
                            true
                        } else {
                            interactionTick++
                            false
                        }
                    }
                    Key.DirectionCenter, Key.Enter -> {
                        if (showingVideo && !controlsVisible) {
                            showControls()
                            true
                        } else {
                            interactionTick++
                            false
                        }
                    }
                    else -> false
                }
            }
    ) {
        if (showingVideo) {
            // Video Surface with pinch-zoom
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        player = viewModel.exoPlayer
                        this.resizeMode = resizeMode
                    }
                },
                update = { view ->
                    if (view.player !== viewModel.exoPlayer) {
                        view.player = viewModel.exoPlayer
                    }
                    view.resizeMode = resizeMode
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoomScale
                        scaleY = zoomScale
                        translationX = panOffsetX
                        translationY = panOffsetY
                    }
            )

            // Touch gestures layer (disabled in PiP)
            if (!isInPipMode) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val newScale = (zoomScale * zoom).coerceIn(1f, 4f)
                                zoomScale = newScale
                                if (newScale > 1.02f) {
                                    val maxX = containerSize.width * (newScale - 1f) / 2f
                                    val maxY = containerSize.height * (newScale - 1f) / 2f
                                    panOffsetX = (panOffsetX + pan.x).coerceIn(-maxX, maxX)
                                    panOffsetY = (panOffsetY + pan.y).coerceIn(-maxY, maxY)
                                } else {
                                    panOffsetX = 0f
                                    panOffsetY = 0f
                                }
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = {
                                    controlsVisible = !controlsVisible
                                    if (controlsVisible) interactionTick++
                                },
                                onDoubleTap = { offset ->
                                    val w = containerSize.width.coerceAtLeast(1)
                                    when {
                                        offset.x < w * 0.35f -> {
                                            viewModel.seekBy(-10_000L)
                                            showGestureHud("-10s", Icons.Rounded.Replay10)
                                        }
                                        offset.x > w * 0.65f -> {
                                            viewModel.seekBy(10_000L)
                                            showGestureHud("+10s", Icons.Rounded.Forward10)
                                        }
                                        else -> {
                                            if (zoomScale > 1.05f) {
                                                zoomScale = 1f
                                                panOffsetX = 0f
                                                panOffsetY = 0f
                                                showGestureHud("Reset Zoom", Icons.Rounded.AspectRatio)
                                            } else {
                                                viewModel.togglePlayPause()
                                            }
                                        }
                                    }
                                }
                            )
                        }
                        .pointerInput(Unit) {
                            detectVerticalDragGestures { change, dragAmount ->
                                if (zoomScale > 1.05f) return@detectVerticalDragGestures
                                val w = containerSize.width.coerceAtLeast(1)
                                val h = containerSize.height.coerceAtLeast(1)
                                val delta = -dragAmount / h.toFloat() * 1.4f
                                if (change.position.x < w * 0.5f) {
                                    brightnessLevel = (brightnessLevel + delta).coerceIn(0.02f, 1f)
                                    activity?.window?.let { win ->
                                        val lp = win.attributes
                                        lp.screenBrightness = brightnessLevel
                                        win.attributes = lp
                                    }
                                    showGestureHud(
                                        "Brightness ${(brightnessLevel * 100).toInt()}%",
                                        Icons.Rounded.BrightnessHigh
                                    )
                                } else {
                                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                    val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                    val nextVol = (curVol + delta * maxVol).coerceIn(0f, maxVol.toFloat())
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol.toInt(), 0)
                                    showGestureHud(
                                        "Volume ${((nextVol / maxVol) * 100).toInt()}%",
                                        Icons.AutoMirrored.Rounded.VolumeUp
                                    )
                                }
                            }
                        }
                )
            }

            if (state.isBuffering && !isInPipMode) {
                CircularProgressIndicator(
                    color = AeColors.AccentCyan,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // Gesture HUD chip
            AnimatedVisibility(
                visible = gestureLabel != null && !isInPipMode,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center)
            ) {
                AeGlassCard(
                    shape = RoundedCornerShape(16.dp),
                    backgroundColor = Color(0xCC0A101D),
                    contentPadding = 16.dp
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        gestureIcon?.let {
                            Icon(it, contentDescription = null, tint = AeColors.AccentCyan, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(gestureLabel.orEmpty(), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    }
                }
            }

            // Controls overlay (hidden during PiP)
            AnimatedVisibility(
                visible = controlsVisible && !isInPipMode,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color(0xBB050810),
                                0.35f to Color.Transparent,
                                0.65f to Color.Transparent,
                                1f to Color(0xDD050810)
                            )
                        )
                ) {
                    // Top bar
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .align(Alignment.TopCenter),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.aeTvFocusable(CircleShape)) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                            Text(
                                currentItem?.title ?: "Video",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = 15.sp
                            )
                            Text(
                                currentItem?.artist ?: "",
                                color = AeColors.TextSecondary,
                                maxLines = 1,
                                fontSize = 11.sp
                            )
                        }
                        // Seamless Video -> Audio Switch
                        IconButton(
                            onClick = { viewModel.setAudioOnlyMode(true) },
                            modifier = Modifier.aeTvFocusable(CircleShape)
                        ) {
                            Icon(Icons.Rounded.Headphones, contentDescription = "Switch to Audio Mode", tint = AeColors.AccentCyan)
                        }
                        // PiP button
                        IconButton(
                            onClick = onEnterPip,
                            modifier = Modifier.aeTvFocusable(CircleShape)
                        ) {
                            Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = "Picture in Picture", tint = Color.White)
                        }
                        IconButton(
                            onClick = {
                                viewModel.stopAndClear()
                                onBack()
                            },
                            modifier = Modifier.aeTvFocusable(CircleShape)
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = "Stop Playback", tint = AeColors.AccentRose)
                        }
                        IconButton(
                            onClick = { viewModel.toggleFavorite() },
                            modifier = Modifier.aeTvFocusable(CircleShape)
                        ) {
                            Icon(
                                if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (isFavorite) AeColors.AccentRose else Color.White
                            )
                        }
                    }

                    // Bottom bar
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .align(Alignment.BottomCenter)
                    ) {
                        PlayerSeekBar(
                            positionMs = state.positionMs,
                            durationMs = state.durationMs,
                            onSeek = { viewModel.seekTo(it); interactionTick++ }
                        )

                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { viewModel.skipPrevious() }, modifier = Modifier.aeTvFocusable(CircleShape)) {
                                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(30.dp))
                            }
                            IconButton(onClick = { viewModel.seekBy(-10_000L) }, modifier = Modifier.aeTvFocusable(CircleShape)) {
                                Icon(Icons.Rounded.Replay10, contentDescription = "Back 10s", tint = Color.White, modifier = Modifier.size(28.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(
                                Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(AeColors.AccentGradient)
                                    .aeTvFocusable(CircleShape)
                                    .clickable { viewModel.togglePlayPause(); interactionTick++ },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (state.isPlaying) "Pause" else "Play",
                                    tint = Color(0xFF06131F),
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            IconButton(onClick = { viewModel.seekBy(10_000L) }, modifier = Modifier.aeTvFocusable(CircleShape)) {
                                Icon(Icons.Rounded.Forward10, contentDescription = "Forward 10s", tint = Color.White, modifier = Modifier.size(28.dp))
                            }
                            IconButton(onClick = { viewModel.skipNext() }, modifier = Modifier.aeTvFocusable(CircleShape)) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(30.dp))
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        // Feature strip
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PlayerChip(
                                icon = Icons.Rounded.Headphones,
                                label = "Audio Only",
                                active = false,
                                onClick = { viewModel.setAudioOnlyMode(true) }
                            )
                            currentItem?.let { item ->
                                PlayerChip(
                                    icon = Icons.Rounded.ContentCut,
                                    label = "Extract",
                                    active = false,
                                    onClick = { onExtractAudio(android.net.Uri.parse(item.uriString), item.title) }
                                )
                            }
                            PlayerChip(
                                icon = Icons.Rounded.Subtitles,
                                label = "Subs/Audio",
                                active = state.subtitleTracks.isNotEmpty() || state.audioTracks.size > 1,
                                onClick = { activeSheet = PlayerSheetType.TRACKS }
                            )
                            PlayerChip(
                                icon = Icons.Rounded.Speed,
                                label = String.format(Locale.US, "%.2gx", state.playbackSpeed),
                                active = kotlin.math.abs(state.playbackSpeed - 1f) > 0.01f,
                                onClick = { activeSheet = PlayerSheetType.SPEED }
                            )
                            PlayerChip(
                                icon = Icons.Rounded.AspectRatio,
                                label = when (resizeMode) {
                                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Zoom"
                                    AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Stretch"
                                    else -> "Fit"
                                },
                                active = resizeMode != AspectRatioFrameLayout.RESIZE_MODE_FIT,
                                onClick = {
                                    resizeMode = when (resizeMode) {
                                        AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    }
                                    zoomScale = 1f
                                    panOffsetX = 0f
                                    panOffsetY = 0f
                                }
                            )
                            PlayerChip(
                                icon = Icons.Rounded.GraphicEq,
                                label = "EQ",
                                active = eqState.isEnabled,
                                onClick = { activeSheet = PlayerSheetType.EQUALIZER }
                            )
                            PlayerChip(
                                icon = Icons.Rounded.Repeat,
                                label = if (state.abLoop.isActive) "A-B On" else "A-B",
                                active = state.abLoop.isActive,
                                onClick = { activeSheet = PlayerSheetType.AB_LOOP }
                            )
                            PlayerChip(
                                icon = Icons.Rounded.Bedtime,
                                label = state.sleepTimerRemainingMs?.let(::formatDuration) ?: "Sleep",
                                active = state.sleepTimerRemainingMs != null,
                                onClick = { activeSheet = PlayerSheetType.SLEEP_TIMER }
                            )
                            PlayerChip(
                                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                label = "Queue",
                                active = false,
                                onClick = { activeSheet = PlayerSheetType.QUEUE }
                            )
                        }
                    }
                }
            }
        } else {
            // Audio-Only frosted glass player (native audio OR seamlessly switched from video)
            Box(
                Modifier
                    .fillMaxSize()
                    .background(AeColors.BackgroundGradient)
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Header
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.aeTvFocusable(CircleShape)) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = AeColors.TextPrimary)
                        }
                        Text(
                            if (isVideoAsset) "AUDIO MODE" else "NOW PLAYING",
                            color = AeColors.AccentCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.6.sp
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    viewModel.stopAndClear()
                                    onBack()
                                },
                                modifier = Modifier.aeTvFocusable(CircleShape)
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = "Stop Playback", tint = AeColors.AccentRose)
                            }
                            IconButton(onClick = { viewModel.toggleFavorite() }, modifier = Modifier.aeTvFocusable(CircleShape)) {
                                Icon(
                                    if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = "Favorite",
                                    tint = if (isFavorite) AeColors.AccentRose else AeColors.TextPrimary
                                )
                            }
                        }
                    }

                    Spacer(Modifier.weight(1f))

                    // Album Art Card
                    AeGlassCard(
                        modifier = Modifier
                            .widthIn(max = 320.dp)
                            .aspectRatio(1f),
                        shape = RoundedCornerShape(28.dp),
                        contentPadding = 0.dp
                    ) {
                        if (!currentItem?.artworkUri.isNullOrBlank()) {
                            AsyncImage(
                                model = currentItem?.artworkUri,
                                contentDescription = currentItem?.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.linearGradient(
                                            listOf(Color(0xFF16223B), Color(0xFF0E172A))
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = AeColors.AccentCyan,
                                    modifier = Modifier.size(96.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(22.dp))

                    // Switch back to Video pill when playing a video in Audio Mode
                    if (isVideoAsset) {
                        PlayerChip(
                            icon = Icons.Rounded.Videocam,
                            label = "Switch Back to Video",
                            active = true,
                            onClick = { viewModel.setAudioOnlyMode(false) }
                        )
                        Spacer(Modifier.height(14.dp))
                    }

                    Text(
                        currentItem?.title ?: "Nothing playing",
                        color = AeColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        currentItem?.artist ?: "",
                        color = AeColors.TextSecondary,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (state.errorMessage != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            state.errorMessage.orEmpty(),
                            color = AeColors.AccentRose,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(Modifier.height(24.dp))

                    PlayerSeekBar(
                        positionMs = state.positionMs,
                        durationMs = state.durationMs,
                        onSeek = viewModel::seekTo
                    )

                    Spacer(Modifier.height(12.dp))

                    // Primary transport row
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { viewModel.toggleShuffle() }, modifier = Modifier.aeTvFocusable(CircleShape)) {
                            Icon(
                                Icons.Rounded.Shuffle,
                                contentDescription = "Shuffle",
                                tint = if (state.shuffleEnabled) AeColors.AccentCyan else AeColors.TextSecondary
                            )
                        }
                        IconButton(onClick = { viewModel.skipPrevious() }, modifier = Modifier.aeTvFocusable(CircleShape)) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = AeColors.TextPrimary, modifier = Modifier.size(34.dp))
                        }
                        Box(
                            Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(AeColors.AccentGradient)
                                .aeTvFocusable(CircleShape)
                                .clickable { viewModel.togglePlayPause() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (state.isPlaying) "Pause" else "Play",
                                tint = Color(0xFF06131F),
                                modifier = Modifier.size(40.dp)
                            )
                        }
                        IconButton(onClick = { viewModel.skipNext() }, modifier = Modifier.aeTvFocusable(CircleShape)) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = AeColors.TextPrimary, modifier = Modifier.size(34.dp))
                        }
                        IconButton(onClick = { viewModel.cycleRepeatMode() }, modifier = Modifier.aeTvFocusable(CircleShape)) {
                            Icon(
                                if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                contentDescription = "Repeat",
                                tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) AeColors.AccentCyan else AeColors.TextSecondary
                            )
                        }
                    }

                    Spacer(Modifier.weight(1f))

                    // Bottom tools row
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PlayerChip(
                            icon = Icons.Rounded.Speed,
                            label = String.format(Locale.US, "%.2gx", state.playbackSpeed),
                            active = kotlin.math.abs(state.playbackSpeed - 1f) > 0.01f,
                            onClick = { activeSheet = PlayerSheetType.SPEED }
                        )
                        PlayerChip(
                            icon = Icons.Rounded.GraphicEq,
                            label = "Equalizer",
                            active = eqState.isEnabled,
                            onClick = { activeSheet = PlayerSheetType.EQUALIZER }
                        )
                        PlayerChip(
                            icon = Icons.Rounded.Repeat,
                            label = if (state.abLoop.isActive) "A-B Active" else "A-B Loop",
                            active = state.abLoop.isActive,
                            onClick = { activeSheet = PlayerSheetType.AB_LOOP }
                        )
                        PlayerChip(
                            icon = Icons.Rounded.Bedtime,
                            label = state.sleepTimerRemainingMs?.let(::formatDuration) ?: "Sleep",
                            active = state.sleepTimerRemainingMs != null,
                            onClick = { activeSheet = PlayerSheetType.SLEEP_TIMER }
                        )
                        PlayerChip(
                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                            label = "Queue (${state.queue.size})",
                            active = false,
                            onClick = { activeSheet = PlayerSheetType.QUEUE }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }

    // Modal Bottom Sheets
    when (activeSheet) {
        PlayerSheetType.SPEED -> SpeedSheet(
            currentSpeed = state.playbackSpeed,
            onSelectSpeed = viewModel::setPlaybackSpeed,
            onDismiss = { activeSheet = null }
        )
        PlayerSheetType.TRACKS -> TracksAndSubtitlesSheet(
            audioTracks = state.audioTracks,
            subtitleTracks = state.subtitleTracks,
            subtitlesEnabled = state.subtitlesEnabled,
            onSelectTrack = viewModel::selectTrack,
            onToggleSubtitlesDisabled = viewModel::setSubtitlesDisabled,
            onPickExternalSubtitle = {
                subtitlePicker.launch(arrayOf("*/*"))
            },
            onDismiss = { activeSheet = null }
        )
        PlayerSheetType.SLEEP_TIMER -> SleepTimerSheet(
            remainingMs = state.sleepTimerRemainingMs,
            onStartTimer = viewModel::startSleepTimer,
            onCancelTimer = viewModel::cancelSleepTimer,
            onDismiss = { activeSheet = null }
        )
        PlayerSheetType.AB_LOOP -> AbLoopSheet(
            abLoop = state.abLoop,
            currentPosMs = state.positionMs,
            onSetA = viewModel::setAbLoopPointA,
            onSetB = viewModel::setAbLoopPointB,
            onClear = viewModel::clearAbLoop,
            onDismiss = { activeSheet = null }
        )
        PlayerSheetType.EQUALIZER -> EqualizerSheet(
            eqState = eqState,
            onSetEnabled = viewModel::setEqualizerEnabled,
            onSelectPreset = viewModel::selectEqualizerPreset,
            onSetBandLevel = viewModel::setEqualizerBandLevel,
            onDismiss = { activeSheet = null }
        )
        PlayerSheetType.QUEUE -> QueueSheet(
            queue = state.queue,
            currentIndex = state.currentIndex,
            onJumpTo = viewModel::jumpToQueueIndex,
            onDismiss = { activeSheet = null }
        )
        null -> Unit
    }
}

@Composable
private fun PlayerSeekBar(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    Column(Modifier.fillMaxWidth()) {
        Slider(
            value = positionMs.coerceIn(0L, safeDuration).toFloat(),
            onValueChange = { onSeek(it.toLong()) },
            valueRange = 0f..safeDuration.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = AeColors.AccentCyan,
                activeTrackColor = AeColors.AccentCyan,
                inactiveTrackColor = Color.White.copy(alpha = 0.22f)
            )
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(formatDuration(positionMs), color = AeColors.TextSecondary, fontSize = 11.sp)
            Text(formatDuration(durationMs), color = AeColors.TextSecondary, fontSize = 11.sp)
        }
    }
}

@Composable
private fun PlayerChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (active) AeColors.AccentCyan.copy(alpha = 0.22f) else AeColors.SurfaceGlassElevated
            )
            .aeTvFocusable(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (active) AeColors.AccentCyan else AeColors.TextPrimary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            color = if (active) AeColors.AccentCyan else AeColors.TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun queryDisplayName(context: Context, uri: android.net.Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }
}.getOrNull()
