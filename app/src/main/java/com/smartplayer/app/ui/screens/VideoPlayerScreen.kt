package com.smartplayer.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.provider.OpenableColumns
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenLockRotation
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.smartplayer.app.data.model.AspectRatioMode
import com.smartplayer.app.data.model.DecoderMode
import com.smartplayer.app.data.model.FormatUtils
import com.smartplayer.app.data.model.SleepTimerOption
import com.smartplayer.app.ui.theme.ElectricBlue
import com.smartplayer.app.ui.viewmodel.SmartPlayerViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class ActiveGestureHud {
    NONE, BRIGHTNESS, VOLUME, SEEK, ZOOM, DOUBLE_TAP_REWIND, DOUBLE_TAP_FORWARD
}

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoPlayerScreen(
    viewModel: SmartPlayerViewModel,
    isInPipMode: Boolean,
    onEnterPipMode: () -> Unit,
    onExitPlayer: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val playerManager = viewModel.playerManager
    val uiState by playerManager.uiState.collectAsState()
    val prefs by viewModel.preferences.collectAsState()

    var showControls by remember { mutableStateOf(true) }
    var isScreenLocked by remember { mutableStateOf(false) }
    var isOrientationLocked by remember { mutableStateOf(false) }
    var aspectRatioMode by remember { mutableStateOf(AspectRatioMode.FIT) }
    var pinchZoomScale by remember { mutableFloatStateOf(1f) }

    // Modal sheets
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showSubtitleSheet by remember { mutableStateOf(false) }
    var showAudioSheet by remember { mutableStateOf(false) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }

    // Gesture HUD state
    var activeHud by remember { mutableStateOf(ActiveGestureHud.NONE) }
    var hudBrightness by remember { mutableFloatStateOf(0.5f) }
    var hudVolumePercent by remember { mutableFloatStateOf(0.5f) }
    var hudSeekTargetMs by remember { mutableLongStateOf(0L) }
    var hudSeekDeltaMs by remember { mutableLongStateOf(0L) }
    var hudHideJob by remember { mutableStateOf<Job?>(null) }

    // Scrubber state
    var isUserScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }

    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    // SAF Subtitle picker (SRT, SSA, ASS, VTT)
    val subtitlePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            var name = uri.lastPathSegment?.substringAfterLast('/') ?: "External Subtitle"
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx)?.let { name = it }
                }
            }
            playerManager.loadExternalSubtitle(uri, name)
        }
    }

    fun flashHud(hud: ActiveGestureHud, durationMs: Long = 1000L) {
        activeHud = hud
        hudHideJob?.cancel()
        hudHideJob = scope.launch {
            delay(durationMs)
            activeHud = ActiveGestureHud.NONE
        }
    }

    // Auto-hide controls after 4 seconds while playing
    LaunchedEffect(showControls, uiState.isPlaying, isScreenLocked) {
        if (showControls && uiState.isPlaying && !isScreenLocked) {
            delay(4000L)
            showControls = false
        }
    }

    // Immersive full-screen mode & keep screen awake
    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val controller = activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())

        if (prefs.autoRotate) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR
        }

        onDispose {
            playerManager.saveCurrentProgress()
            if (!uiState.backgroundAudioEnabled) {
                playerManager.pause()
            }
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Proper Android lifecycle handling (respects PiP and background audio)
    DisposableEffect(lifecycleOwner, isInPipMode, uiState.backgroundAudioEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    playerManager.saveCurrentProgress()
                }
                Lifecycle.Event.ON_STOP -> {
                    playerManager.saveCurrentProgress()
                    if (!isInPipMode && !uiState.backgroundAudioEnabled) {
                        playerManager.pause()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler {
        playerManager.saveCurrentProgress()
        if (!uiState.backgroundAudioEnabled) {
            playerManager.pause()
        }
        onExitPlayer()
    }

    val resizeMode = when (aspectRatioMode) {
        AspectRatioMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        AspectRatioMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        AspectRatioMode.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        AspectRatioMode.CROP -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Media3 ExoPlayer Surface
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    subtitleView?.visibility = android.view.View.GONE
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    player = playerManager.exoPlayer
                }
            },
            update = { view ->
                if (view.player !== playerManager.exoPlayer) {
                    view.player = playerManager.exoPlayer
                }
                view.resizeMode = resizeMode
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = pinchZoomScale,
                    scaleY = pinchZoomScale
                )
        )

        // MX Player-style Gesture Layer (disabled in PiP)
        if (!isInPipMode) {
            var lastTapTimeMs by remember { mutableLongStateOf(0L) }
            var lastTapX by remember { mutableFloatStateOf(0f) }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(prefs.gestureControlsEnabled, isScreenLocked) {
                        awaitEachGesture {
                            val firstDown = awaitFirstDown(requireUnconsumed = false)
                            val downTime = System.currentTimeMillis()
                            val startPos = firstDown.position
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            val height = size.height.toFloat().coerceAtLeast(1f)

                            if (isScreenLocked) {
                                // Only toggle unlock button visibility when locked
                                do {
                                    val event = awaitPointerEvent()
                                } while (event.changes.any { it.pressed })
                                showControls = !showControls
                                return@awaitEachGesture
                            }

                            var gestureMode = 0 // 0=none, 1=seek, 2=brightness, 3=volume, 4=pinch
                            var totalDx = 0f
                            var totalDy = 0f
                            var longPressTriggered = false
                            val initialPosMs = uiState.currentPositionMs
                            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            val startVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
                            val currentWinBright = activity?.window?.attributes?.screenBrightness
                                ?.takeIf { it >= 0f } ?: 0.5f

                            val longPressJob = if (prefs.gestureControlsEnabled) {
                                scope.launch {
                                    delay(450L)
                                    if (gestureMode == 0) {
                                        longPressTriggered = true
                                        playerManager.setTemporarySpeedBoost(true)
                                    }
                                }
                            } else null

                            var released = false
                            while (!released) {
                                val event = awaitPointerEvent()
                                val pressedPointers = event.changes.filter { it.pressed }
                                if (pressedPointers.isEmpty()) {
                                    released = true
                                    break
                                }

                                if (pressedPointers.size >= 2 && prefs.gestureControlsEnabled) {
                                    longPressJob?.cancel()
                                    gestureMode = 4
                                    val zoomDelta = event.calculateZoom()
                                    if (zoomDelta != 1f) {
                                        pinchZoomScale = (pinchZoomScale * zoomDelta).coerceIn(0.5f, 3.0f)
                                        flashHud(ActiveGestureHud.ZOOM, 900L)
                                    }
                                    event.changes.forEach { it.consume() }
                                } else if (pressedPointers.size == 1 && !longPressTriggered && prefs.gestureControlsEnabled) {
                                    val change = pressedPointers.first()
                                    val dx = change.position.x - change.previousPosition.x
                                    val dy = change.position.y - change.previousPosition.y
                                    totalDx += dx
                                    totalDy += dy

                                    if (gestureMode == 0 && (abs(totalDx) > 22f || abs(totalDy) > 22f)) {
                                        longPressJob?.cancel()
                                        gestureMode = if (abs(totalDx) > abs(totalDy)) {
                                            1 // Horizontal seek
                                        } else if (startPos.x < width / 2f) {
                                            2 // Left side brightness
                                        } else {
                                            3 // Right side volume
                                        }
                                    }

                                    when (gestureMode) {
                                        1 -> {
                                            val deltaMs = ((totalDx / width) * 90_000f).toLong()
                                            hudSeekDeltaMs = deltaMs
                                            hudSeekTargetMs = (initialPosMs + deltaMs)
                                                .coerceIn(0L, uiState.durationMs.coerceAtLeast(1L))
                                            activeHud = ActiveGestureHud.SEEK
                                            change.consume()
                                        }
                                        2 -> {
                                            val newBright = (currentWinBright - (totalDy / (height * 0.75f)))
                                                .coerceIn(0.02f, 1.0f)
                                            hudBrightness = newBright
                                            activity?.window?.let { win ->
                                                val lp = win.attributes
                                                lp.screenBrightness = newBright
                                                win.attributes = lp
                                            }
                                            activeHud = ActiveGestureHud.BRIGHTNESS
                                            change.consume()
                                        }
                                        3 -> {
                                            val volDelta = (-totalDy / (height * 0.75f)) * maxVol
                                            val targetVol = (startVol + volDelta).roundToInt().coerceIn(0, maxVol)
                                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                            hudVolumePercent = targetVol.toFloat() / maxVol.toFloat()
                                            activeHud = ActiveGestureHud.VOLUME
                                            change.consume()
                                        }
                                    }
                                }
                            }

                            longPressJob?.cancel()

                            if (longPressTriggered) {
                                playerManager.setTemporarySpeedBoost(false)
                            } else if (gestureMode == 1) {
                                playerManager.seekTo(hudSeekTargetMs)
                                flashHud(ActiveGestureHud.SEEK, 500L)
                            } else if (gestureMode == 2 || gestureMode == 3) {
                                flashHud(activeHud, 600L)
                            } else if (gestureMode == 0 && (System.currentTimeMillis() - downTime) < 300L) {
                                val now = System.currentTimeMillis()
                                val isDoubleTap = (now - lastTapTimeMs) < 300L && abs(startPos.x - lastTapX) < width * 0.35f
                                if (isDoubleTap && prefs.gestureControlsEnabled) {
                                    lastTapTimeMs = 0L
                                    when {
                                        startPos.x < width * 0.33f -> {
                                            playerManager.seekBy(-10_000L)
                                            flashHud(ActiveGestureHud.DOUBLE_TAP_REWIND, 700L)
                                        }
                                        startPos.x > width * 0.67f -> {
                                            playerManager.seekBy(10_000L)
                                            flashHud(ActiveGestureHud.DOUBLE_TAP_FORWARD, 700L)
                                        }
                                        else -> {
                                            playerManager.togglePlayPause()
                                        }
                                    }
                                } else {
                                    lastTapTimeMs = now
                                    lastTapX = startPos.x
                                    showControls = !showControls
                                }
                            }
                        }
                    }
            )
        }

        // Synced Subtitle Overlay (supports embedded + external SRT/SSA/ASS with user preferences)
        if (uiState.subtitlesEnabled && uiState.activeSubtitleText.isNotBlank() && !isInPipMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        start = 24.dp,
                        end = 24.dp,
                        bottom = if (showControls) 112.dp else 28.dp
                    )
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = prefs.subtitleBgOpacity.coerceIn(0f, 1f)))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = uiState.activeSubtitleText,
                    color = Color(prefs.subtitleTextColorHex),
                    fontSize = prefs.subtitleFontSizeSp.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = (prefs.subtitleFontSizeSp + 5f).sp
                )
            }
        }

        // Temporary 2x Speed Pill
        AnimatedVisibility(
            visible = uiState.isTempSpeedBoost && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 24.dp)
        ) {
            Surface(
                color = ElectricBlue.copy(alpha = 0.92f),
                shape = RoundedCornerShape(20.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.FastForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Text("2.0x Speed", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Center Gesture HUD (Brightness / Volume / Seek / Zoom / Double-tap)
        AnimatedVisibility(
            visible = activeHud != ActiveGestureHud.NONE && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.78f),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    when (activeHud) {
                        ActiveGestureHud.BRIGHTNESS -> {
                            Icon(Icons.Filled.Brightness6, contentDescription = null, tint = ElectricBlue, modifier = Modifier.size(28.dp))
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Brightness ${(hudBrightness * 100).roundToInt()}%", color = Color.White, fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { hudBrightness },
                                modifier = Modifier.width(120.dp),
                                color = ElectricBlue
                            )
                        }
                        ActiveGestureHud.VOLUME -> {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = ElectricBlue, modifier = Modifier.size(28.dp))
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Volume ${(hudVolumePercent * 100).roundToInt()}%", color = Color.White, fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { hudVolumePercent },
                                modifier = Modifier.width(120.dp),
                                color = ElectricBlue
                            )
                        }
                        ActiveGestureHud.SEEK -> {
                            val sign = if (hudSeekDeltaMs >= 0) "+" else "-"
                            Text(
                                text = FormatUtils.formatDuration(hudSeekTargetMs),
                                color = Color.White,
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "$sign${FormatUtils.formatDuration(abs(hudSeekDeltaMs))}",
                                color = ElectricBlue,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        ActiveGestureHud.ZOOM -> {
                            Text(
                                text = "Zoom ${(pinchZoomScale * 100).roundToInt()}%",
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        ActiveGestureHud.DOUBLE_TAP_REWIND -> {
                            Icon(Icons.Filled.FastRewind, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
                            Text("-10s", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        ActiveGestureHud.DOUBLE_TAP_FORWARD -> {
                            Icon(Icons.Filled.FastForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
                            Text("+10s", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        ActiveGestureHud.NONE -> Unit
                    }
                }
            }
        }

        // Buffering Indicator
        if (uiState.isBuffering && uiState.errorMessage == null) {
            CircularProgressIndicator(
                color = ElectricBlue,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Locked Screen Unlock Button
        AnimatedVisibility(
            visible = isScreenLocked && showControls && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 24.dp)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.72f),
                shape = CircleShape,
                modifier = Modifier.clickable { isScreenLocked = false }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = "Unlock", tint = ElectricBlue)
                    Text("Tap to Unlock", color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // Main Full-Screen Controls Overlay
        AnimatedVisibility(
            visible = showControls && !isScreenLocked && !isInPipMode && uiState.errorMessage == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.82f), Color.Transparent)
                            )
                        )
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        playerManager.saveCurrentProgress()
                        if (!uiState.backgroundAudioEnabled) playerManager.pause()
                        onExitPlayer()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = uiState.currentVideo?.title ?: "Smart Player",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (uiState.sleepTimerOption != SleepTimerOption.OFF) {
                            val timerText = if (uiState.sleepTimerOption == SleepTimerOption.END_OF_VIDEO) {
                                "Sleep: End of video"
                            } else {
                                "Sleep in ${FormatUtils.formatDuration(uiState.sleepTimerRemainingSec * 1000L)}"
                            }
                            Text(
                                text = timerText,
                                color = ElectricBlue,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }

                    // Decoder quick chip
                    Surface(
                        color = Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .clickable {
                                val next = when (uiState.decoderMode) {
                                    DecoderMode.AUTO -> DecoderMode.HARDWARE
                                    DecoderMode.HARDWARE -> DecoderMode.SOFTWARE
                                    DecoderMode.SOFTWARE -> DecoderMode.AUTO
                                }
                                playerManager.switchDecoder(next)
                            }
                    ) {
                        Text(
                            text = when (uiState.decoderMode) {
                                DecoderMode.AUTO -> "AUTO"
                                DecoderMode.HARDWARE -> "HW"
                                DecoderMode.SOFTWARE -> "SW"
                            },
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    IconButton(onClick = { showAudioSheet = true }) {
                        Icon(Icons.Filled.Audiotrack, contentDescription = "Audio tracks", tint = Color.White)
                    }
                    IconButton(onClick = { showSubtitleSheet = true }) {
                        Icon(
                            Icons.Filled.ClosedCaption,
                            contentDescription = "Subtitles",
                            tint = if (uiState.subtitlesEnabled) ElectricBlue else Color.White
                        )
                    }
                    IconButton(onClick = { showSleepTimerSheet = true }) {
                        Icon(
                            Icons.Filled.Bedtime,
                            contentDescription = "Sleep timer",
                            tint = if (uiState.sleepTimerOption != SleepTimerOption.OFF) ElectricBlue else Color.White
                        )
                    }
                    IconButton(onClick = onEnterPipMode) {
                        Icon(Icons.Filled.PictureInPictureAlt, contentDescription = "Picture in Picture", tint = Color.White)
                    }
                }

                // Center Playback Transport
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    IconButton(
                        onClick = { playerManager.playPrevious() },
                        enabled = playerManager.hasPrevious() || uiState.currentPositionMs > 4_000L
                    ) {
                        Icon(
                            Icons.Filled.SkipPrevious,
                            contentDescription = "Previous video",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    IconButton(onClick = { playerManager.seekBy(-10_000L) }) {
                        Icon(
                            Icons.Filled.Replay10,
                            contentDescription = "Rewind 10 seconds",
                            tint = Color.White,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    Surface(
                        color = ElectricBlue,
                        shape = CircleShape,
                        modifier = Modifier
                            .size(64.dp)
                            .clickable { playerManager.togglePlayPause() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (uiState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (uiState.isPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                    }
                    IconButton(onClick = { playerManager.seekBy(10_000L) }) {
                        Icon(
                            Icons.Filled.Forward10,
                            contentDescription = "Forward 10 seconds",
                            tint = Color.White,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    IconButton(
                        onClick = { playerManager.playNext() },
                        enabled = playerManager.hasNext()
                    ) {
                        Icon(
                            Icons.Filled.SkipNext,
                            contentDescription = "Next video",
                            tint = if (playerManager.hasNext()) Color.White else Color.White.copy(alpha = 0.35f),
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                // Bottom Seekbar & Utility Controls
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.86f))
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    val durationSafe = uiState.durationMs.coerceAtLeast(1L)
                    val displayPos = if (isUserScrubbing) scrubPositionMs else uiState.currentPositionMs

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = FormatUtils.formatDuration(displayPos),
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium
                        )
                        Slider(
                            value = (displayPos.toFloat() / durationSafe.toFloat()).coerceIn(0f, 1f),
                            onValueChange = { fraction ->
                                isUserScrubbing = true
                                scrubPositionMs = (fraction * durationSafe).toLong()
                            },
                            onValueChangeFinished = {
                                playerManager.seekTo(scrubPositionMs)
                                isUserScrubbing = false
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = ElectricBlue,
                                activeTrackColor = ElectricBlue,
                                inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 10.dp)
                        )
                        Text(
                            text = FormatUtils.formatDuration(uiState.durationMs),
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { isScreenLocked = true }) {
                            Icon(Icons.Filled.LockOpen, contentDescription = "Lock screen", tint = Color.White)
                        }

                        // Speed button
                        TextButton(onClick = { showSpeedSheet = true }) {
                            Icon(Icons.Filled.Speed, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("${uiState.playbackSpeed}x", color = Color.White)
                        }

                        // Background Audio toggle
                        IconButton(onClick = {
                            playerManager.setBackgroundAudioEnabled(!uiState.backgroundAudioEnabled)
                        }) {
                            Icon(
                                Icons.Filled.Headphones,
                                contentDescription = "Background audio",
                                tint = if (uiState.backgroundAudioEnabled) ElectricBlue else Color.White
                            )
                        }

                        // Rotate & orientation lock
                        IconButton(onClick = {
                            isOrientationLocked = !isOrientationLocked
                            activity?.requestedOrientation = if (isOrientationLocked) {
                                ActivityInfo.SCREEN_ORIENTATION_LOCKED
                            } else {
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR
                            }
                        }) {
                            Icon(
                                imageVector = if (isOrientationLocked) {
                                    Icons.Filled.ScreenLockRotation
                                } else {
                                    Icons.Filled.ScreenRotation
                                },
                                contentDescription = "Orientation lock",
                                tint = if (isOrientationLocked) ElectricBlue else Color.White
                            )
                        }

                        // Manual rotate toggle
                        TextButton(onClick = {
                            val isLand = activity?.resources?.configuration?.orientation ==
                                android.content.res.Configuration.ORIENTATION_LANDSCAPE
                            activity?.requestedOrientation = if (isLand) {
                                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                            } else {
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            }
                        }) {
                            Text("Rotate", color = Color.White, style = MaterialTheme.typography.labelMedium)
                        }

                        // Aspect ratio cycle (Fit / Zoom / Stretch / Crop)
                        TextButton(onClick = {
                            val entries = AspectRatioMode.entries
                            aspectRatioMode = entries[(aspectRatioMode.ordinal + 1) % entries.size]
                            pinchZoomScale = 1f
                        }) {
                            Icon(Icons.Filled.AspectRatio, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(aspectRatioMode.label, color = Color.White, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // Unsupported Format / Playback Error Overlay
        uiState.errorMessage?.let { errorMsg ->
            Surface(
                color = Color(0xEE121721),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Playback Error", style = MaterialTheme.typography.titleLarge, color = Color.White)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = errorMsg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFB8C4D8),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = {
                            val alt = if (uiState.decoderMode == DecoderMode.SOFTWARE) {
                                DecoderMode.HARDWARE
                            } else {
                                DecoderMode.SOFTWARE
                            }
                            playerManager.switchDecoder(alt)
                        }) {
                            Text("Switch Decoder")
                        }
                        Button(onClick = { playerManager.retryCurrentVideo() }) {
                            Text("Retry")
                        }
                    }
                    if (playerManager.hasNext()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(onClick = { playerManager.playNext() }) {
                            Text("Play Next Video")
                        }
                    }
                }
            }
        }
    }

    // Playback Speed Sheet (0.25x to 3.0x)
    if (showSpeedSheet) {
        val speeds = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f)
        ModalBottomSheet(onDismissRequest = { showSpeedSheet = false }) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
                Text("Playback Speed", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(10.dp))
                speeds.forEach { spd ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                playerManager.setPlaybackSpeed(spd)
                                showSpeedSheet = false
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = abs(uiState.playbackSpeed - spd) < 0.01f,
                            onClick = {
                                playerManager.setPlaybackSpeed(spd)
                                showSpeedSheet = false
                            }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (spd == 1.0f) "1.0x (Normal)" else "${spd}x")
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    // Subtitle Selection & Sync Sheet
    if (showSubtitleSheet) {
        ModalBottomSheet(onDismissRequest = { showSubtitleSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Subtitles & Sync", style = MaterialTheme.typography.titleLarge)

                Button(
                    onClick = {
                        subtitlePickerLauncher.launch(arrayOf("*/*"))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Load External Subtitle (SRT / SSA / ASS)")
                }

                uiState.externalSubtitleName?.let { extName ->
                    Text(
                        text = "Loaded: $extName",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { playerManager.disableSubtitles() }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = !uiState.subtitlesEnabled,
                        onClick = { playerManager.disableSubtitles() }
                    )
                    Text("Disable Subtitles")
                }

                uiState.subtitleTracks.forEach { track ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                playerManager.selectEmbeddedSubtitleTrack(track.groupIndex, track.trackIndex)
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = uiState.subtitlesEnabled && uiState.externalSubtitleName == null && track.isSelected,
                            onClick = {
                                playerManager.selectEmbeddedSubtitleTrack(track.groupIndex, track.trackIndex)
                            }
                        )
                        Text(track.label)
                    }
                }

                HorizontalDivider()
                Text("Subtitle Sync Offset: ${FormatUtils.formatDelayMs(uiState.subtitleDelayMs)}", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(onClick = { playerManager.setSubtitleDelayMs(uiState.subtitleDelayMs - 100L) }) {
                        Text("-100 ms")
                    }
                    TextButton(onClick = { playerManager.setSubtitleDelayMs(0L) }) {
                        Text("Reset")
                    }
                    OutlinedButton(onClick = { playerManager.setSubtitleDelayMs(uiState.subtitleDelayMs + 100L) }) {
                        Text("+100 ms")
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    // Audio Track & Audio Delay Sheet
    if (showAudioSheet) {
        ModalBottomSheet(onDismissRequest = { showAudioSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Audio Tracks & Sync", style = MaterialTheme.typography.titleLarge)

                if (uiState.audioTracks.isEmpty()) {
                    Text(
                        text = "Default audio track active",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    uiState.audioTracks.forEach { track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { playerManager.selectAudioTrack(track.groupIndex, track.trackIndex) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = track.isSelected,
                                onClick = { playerManager.selectAudioTrack(track.groupIndex, track.trackIndex) }
                            )
                            Text("${track.label} • ${track.channels}ch")
                        }
                    }
                }

                HorizontalDivider()
                Text("Audio Delay: ${FormatUtils.formatDelayMs(uiState.audioDelayMs)}", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(onClick = { playerManager.setAudioDelayMs(uiState.audioDelayMs - 50L) }) {
                        Text("-50 ms")
                    }
                    TextButton(onClick = { playerManager.setAudioDelayMs(0L) }) {
                        Text("Reset")
                    }
                    OutlinedButton(onClick = { playerManager.setAudioDelayMs(uiState.audioDelayMs + 50L) }) {
                        Text("+50 ms")
                    }
                }

                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Background Audio Playback")
                    Switch(
                        checked = uiState.backgroundAudioEnabled,
                        onCheckedChange = { playerManager.setBackgroundAudioEnabled(it) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Audio Volume Boost")
                    Switch(
                        checked = uiState.audioBoostEnabled,
                        onCheckedChange = { playerManager.setAudioBoostEnabled(it) }
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    // Sleep Timer Dialog
    if (showSleepTimerSheet) {
        AlertDialog(
            onDismissRequest = { showSleepTimerSheet = false },
            title = { Text("Sleep Timer") },
            text = {
                Column {
                    SleepTimerOption.entries.forEach { opt ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    playerManager.setSleepTimer(opt)
                                    showSleepTimerSheet = false
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = uiState.sleepTimerOption == opt,
                                onClick = {
                                    playerManager.setSleepTimer(opt)
                                    showSleepTimerSheet = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(opt.label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepTimerSheet = false }) {
                    Text("Close")
                }
            }
        )
    }
}
