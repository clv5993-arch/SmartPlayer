package com.smartplayer.app.player

import android.content.Context
import android.content.Intent
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import com.smartplayer.app.data.model.AudioTrackInfo
import com.smartplayer.app.data.model.DecoderMode
import com.smartplayer.app.data.model.ExternalSubtitleCue
import com.smartplayer.app.data.model.SleepTimerOption
import com.smartplayer.app.data.model.SubtitleTrackInfo
import com.smartplayer.app.data.model.VideoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerUiState(
    val currentVideo: VideoItem? = null,
    val playlist: List<VideoItem> = emptyList(),
    val currentIndex: Int = 0,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val isTempSpeedBoost: Boolean = false,
    val audioTracks: List<AudioTrackInfo> = emptyList(),
    val subtitleTracks: List<SubtitleTrackInfo> = emptyList(),
    val subtitlesEnabled: Boolean = true,
    val externalSubtitleName: String? = null,
    val activeSubtitleText: String = "",
    val subtitleDelayMs: Long = 0L,
    val audioDelayMs: Long = 0L,
    val decoderMode: DecoderMode = DecoderMode.AUTO,
    val hardwareAccelerationEnabled: Boolean = true,
    val backgroundAudioEnabled: Boolean = false,
    val audioBoostEnabled: Boolean = false,
    val sleepTimerOption: SleepTimerOption = SleepTimerOption.OFF,
    val sleepTimerRemainingSec: Long = 0L,
    val errorMessage: String? = null
)

@OptIn(UnstableApi::class)
class MediaPlayerManager private constructor(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audioDelayProcessor = AudioDelayProcessor()

    private var _exoPlayer: ExoPlayer = createExoPlayer(DecoderMode.AUTO, true)
    val exoPlayer: ExoPlayer get() = _exoPlayer

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var externalCues: List<ExternalSubtitleCue> = emptyList()
    private var embeddedCueText: String = ""
    private var savedNormalSpeed: Float = 1.0f
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var positionTickerJob: Job? = null
    private var sleepTimerJob: Job? = null

    private var onProgressSaveCallback: ((VideoItem, Long, Long) -> Unit)? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.value = _uiState.value.copy(isPlaying = isPlaying)
            if (isPlaying) {
                startPositionTicker()
            } else {
                saveCurrentProgress()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING
            val duration = _exoPlayer.duration.coerceAtLeast(0L)
            _uiState.value = _uiState.value.copy(
                isBuffering = buffering,
                durationMs = if (duration > 0) duration else _uiState.value.durationMs
            )

            if (playbackState == Player.STATE_ENDED) {
                saveCurrentProgress()
                if (_uiState.value.sleepTimerOption == SleepTimerOption.END_OF_VIDEO) {
                    cancelSleepTimer()
                    _exoPlayer.pause()
                } else if (hasNext()) {
                    playNext()
                }
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            extractTracks(tracks)
        }

        override fun onCues(cueGroup: CueGroup) {
            embeddedCueText = cueGroup.cues
                .mapNotNull { it.text?.toString() }
                .joinToString("\n")
                .trim()
            updateDisplayedSubtitle()
        }

        override fun onPlayerError(error: PlaybackException) {
            val friendly = when (error.errorCode) {
                PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                PlaybackException.ERROR_CODE_DECODING_FAILED,
                PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ->
                    "This video codec is not supported by the current decoder. Try switching between Hardware and Software decoder."
                PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
                    "Video file could not be found. It may have been moved or deleted."
                PlaybackException.ERROR_CODE_IO_NO_PERMISSION ->
                    "Storage permission is required to read this local video file."
                PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ->
                    "Unsupported video container format (${_uiState.value.currentVideo?.extensionLabel ?: "Unknown"})."
                else ->
                    "Unable to play this video (${error.errorCodeName})."
            }
            _uiState.value = _uiState.value.copy(
                isPlaying = false,
                isBuffering = false,
                errorMessage = friendly
            )
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            applyAudioBoost(_uiState.value.audioBoostEnabled, audioSessionId)
        }
    }

    init {
        _exoPlayer.addListener(playerListener)
    }

    private fun createExoPlayer(decoderMode: DecoderMode, hwAccel: Boolean): ExoPlayer {
        val renderersFactory = object : DefaultRenderersFactory(appContext) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(audioDelayProcessor))
                    .build()
            }
        }.apply {
            val extMode = when (decoderMode) {
                DecoderMode.SOFTWARE -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
                DecoderMode.HARDWARE -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
                DecoderMode.AUTO -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            }
            setExtensionRendererMode(extMode)
            setEnableDecoderFallback(hwAccel || decoderMode != DecoderMode.HARDWARE)
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        return ExoPlayer.Builder(appContext, renderersFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(10_000L)
            .setSeekForwardIncrementMs(10_000L)
            .build()
    }

    fun setProgressSaveCallback(callback: (VideoItem, Long, Long) -> Unit) {
        onProgressSaveCallback = callback
    }

    fun applyUserDefaults(
        defaultSpeed: Float,
        decoderMode: DecoderMode,
        hwAccel: Boolean,
        backgroundAudio: Boolean,
        defaultAudioDelayMs: Long,
        defaultSubtitleDelayMs: Long,
        audioBoost: Boolean
    ) {
        val needsRebuild = decoderMode != _uiState.value.decoderMode ||
            hwAccel != _uiState.value.hardwareAccelerationEnabled
        savedNormalSpeed = defaultSpeed.coerceIn(0.25f, 3.0f)
        audioDelayProcessor.setDelayMs(defaultAudioDelayMs)
        _uiState.value = _uiState.value.copy(
            playbackSpeed = savedNormalSpeed,
            decoderMode = decoderMode,
            hardwareAccelerationEnabled = hwAccel,
            backgroundAudioEnabled = backgroundAudio,
            audioDelayMs = defaultAudioDelayMs,
            subtitleDelayMs = defaultSubtitleDelayMs,
            audioBoostEnabled = audioBoost
        )
        if (needsRebuild) {
            rebuildPlayerPreservingMedia()
        } else {
            _exoPlayer.playbackParameters = PlaybackParameters(savedNormalSpeed)
            applyAudioBoost(audioBoost, _exoPlayer.audioSessionId)
        }
    }

    fun switchDecoder(mode: DecoderMode) {
        _uiState.value = _uiState.value.copy(decoderMode = mode, errorMessage = null)
        rebuildPlayerPreservingMedia()
    }

    private fun rebuildPlayerPreservingMedia() {
        val currentVideo = _uiState.value.currentVideo
        val resumePos = _exoPlayer.currentPosition.coerceAtLeast(0L)
        val wasPlaying = _exoPlayer.isPlaying
        _exoPlayer.removeListener(playerListener)
        _exoPlayer.release()

        _exoPlayer = createExoPlayer(
            _uiState.value.decoderMode,
            _uiState.value.hardwareAccelerationEnabled
        )
        _exoPlayer.addListener(playerListener)

        if (currentVideo != null) {
            prepareVideoItem(currentVideo, resumePos, wasPlaying)
        }
    }

    fun playPlaylist(
        videos: List<VideoItem>,
        startIndex: Int,
        resumePositionMs: Long = 0L
    ) {
        if (videos.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, videos.lastIndex)
        val video = videos[safeIndex]
        externalCues = emptyList()
        embeddedCueText = ""
        _uiState.value = _uiState.value.copy(
            playlist = videos,
            currentIndex = safeIndex,
            currentVideo = video,
            externalSubtitleName = null,
            activeSubtitleText = "",
            errorMessage = null,
            durationMs = video.durationMs
        )
        prepareVideoItem(video, resumePositionMs, autoPlay = true)
    }

    private fun prepareVideoItem(video: VideoItem, startPosMs: Long, autoPlay: Boolean) {
        val mediaItem = MediaItem.Builder()
            .setUri(video.uri)
            .setMediaId(video.uriString)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(video.title)
                    .setDisplayTitle(video.displayName)
                    .build()
            )
            .build()

        _exoPlayer.setMediaItem(mediaItem, startPosMs.coerceAtLeast(0L))
        _exoPlayer.playbackParameters = PlaybackParameters(savedNormalSpeed)
        _exoPlayer.prepare()
        _exoPlayer.playWhenReady = autoPlay
        startPositionTicker()
    }

    fun togglePlayPause() {
        if (_exoPlayer.playbackState == Player.STATE_ENDED) {
            _exoPlayer.seekTo(0L)
            _exoPlayer.play()
        } else if (_exoPlayer.isPlaying) {
            _exoPlayer.pause()
        } else {
            _exoPlayer.play()
        }
    }

    fun pause() {
        _exoPlayer.pause()
        saveCurrentProgress()
    }

    fun play() {
        _exoPlayer.play()
    }

    fun seekTo(positionMs: Long) {
        val dur = _exoPlayer.duration.coerceAtLeast(_uiState.value.durationMs)
        val target = if (dur > 0) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
        _exoPlayer.seekTo(target)
        _uiState.value = _uiState.value.copy(currentPositionMs = target)
        updateDisplayedSubtitle()
    }

    fun seekBy(deltaMs: Long) {
        seekTo(_exoPlayer.currentPosition + deltaMs)
    }

    fun hasNext(): Boolean {
        val state = _uiState.value
        return state.playlist.isNotEmpty() && state.currentIndex < state.playlist.lastIndex
    }

    fun hasPrevious(): Boolean {
        val state = _uiState.value
        return state.playlist.isNotEmpty() && state.currentIndex > 0
    }

    fun playNext() {
        saveCurrentProgress()
        val state = _uiState.value
        if (state.currentIndex + 1 < state.playlist.size) {
            playPlaylist(state.playlist, state.currentIndex + 1, 0L)
        }
    }

    fun playPrevious() {
        saveCurrentProgress()
        val state = _uiState.value
        if (_exoPlayer.currentPosition > 4_000L) {
            seekTo(0L)
        } else if (state.currentIndex > 0) {
            playPlaylist(state.playlist, state.currentIndex - 1, 0L)
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 3.0f)
        savedNormalSpeed = clamped
        _exoPlayer.playbackParameters = PlaybackParameters(clamped)
        _uiState.value = _uiState.value.copy(
            playbackSpeed = clamped,
            isTempSpeedBoost = false
        )
    }

    fun setTemporarySpeedBoost(active: Boolean) {
        if (active) {
            _exoPlayer.playbackParameters = PlaybackParameters(2.0f)
            _uiState.value = _uiState.value.copy(
                playbackSpeed = 2.0f,
                isTempSpeedBoost = true
            )
        } else {
            _exoPlayer.playbackParameters = PlaybackParameters(savedNormalSpeed)
            _uiState.value = _uiState.value.copy(
                playbackSpeed = savedNormalSpeed,
                isTempSpeedBoost = false
            )
        }
    }

    fun selectAudioTrack(groupIndex: Int, trackIndex: Int) {
        val groups = _exoPlayer.currentTracks.groups
        if (groupIndex !in groups.indices) return
        val group = groups[groupIndex]
        val override = TrackSelectionOverride(group.mediaTrackGroup, listOf(trackIndex))
        _exoPlayer.trackSelectionParameters = _exoPlayer.trackSelectionParameters
            .buildUpon()
            .setOverrideForType(override)
            .build()
    }

    fun selectEmbeddedSubtitleTrack(groupIndex: Int, trackIndex: Int) {
        externalCues = emptyList()
        val groups = _exoPlayer.currentTracks.groups
        if (groupIndex !in groups.indices) return
        val group = groups[groupIndex]
        val override = TrackSelectionOverride(group.mediaTrackGroup, listOf(trackIndex))
        _exoPlayer.trackSelectionParameters = _exoPlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setOverrideForType(override)
            .build()
        _uiState.value = _uiState.value.copy(
            subtitlesEnabled = true,
            externalSubtitleName = null
        )
    }

    fun disableSubtitles() {
        externalCues = emptyList()
        embeddedCueText = ""
        _exoPlayer.trackSelectionParameters = _exoPlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
        _uiState.value = _uiState.value.copy(
            subtitlesEnabled = false,
            externalSubtitleName = null,
            activeSubtitleText = ""
        )
    }

    fun loadExternalSubtitle(uri: Uri, displayName: String) {
        scope.launch {
            val cues = SubtitleParser.parseUri(appContext, uri, displayName)
            externalCues = cues
            // Disable embedded subtitle renderer while showing external synced cues
            _exoPlayer.trackSelectionParameters = _exoPlayer.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
            _uiState.value = _uiState.value.copy(
                subtitlesEnabled = true,
                externalSubtitleName = displayName
            )
            updateDisplayedSubtitle()
        }
    }

    fun setSubtitleDelayMs(delayMs: Long) {
        val clamped = delayMs.coerceIn(-10_000L, 10_000L)
        _uiState.value = _uiState.value.copy(subtitleDelayMs = clamped)
        updateDisplayedSubtitle()
    }

    fun setAudioDelayMs(delayMs: Long) {
        val clamped = delayMs.coerceIn(0L, 2_000L)
        audioDelayProcessor.setDelayMs(clamped)
        _uiState.value = _uiState.value.copy(audioDelayMs = clamped)
    }

    fun setBackgroundAudioEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(backgroundAudioEnabled = enabled)
        if (enabled) {
            runCatching {
                val intent = Intent(appContext, PlaybackService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    appContext.startForegroundService(intent)
                } else {
                    appContext.startService(intent)
                }
            }
        } else {
            runCatching {
                appContext.stopService(Intent(appContext, PlaybackService::class.java))
            }
        }
    }

    fun setAudioBoostEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(audioBoostEnabled = enabled)
        applyAudioBoost(enabled, _exoPlayer.audioSessionId)
    }

    private fun applyAudioBoost(enabled: Boolean, audioSessionId: Int) {
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId <= 0) return
        runCatching {
            loudnessEnhancer?.release()
            loudnessEnhancer = LoudnessEnhancer(audioSessionId).apply {
                setTargetGain(if (enabled) 900 else 0)
                this.enabled = enabled
            }
        }
    }

    fun setSleepTimer(option: SleepTimerOption) {
        sleepTimerJob?.cancel()
        if (option == SleepTimerOption.OFF) {
            _uiState.value = _uiState.value.copy(
                sleepTimerOption = SleepTimerOption.OFF,
                sleepTimerRemainingSec = 0L
            )
            return
        }
        if (option == SleepTimerOption.END_OF_VIDEO) {
            _uiState.value = _uiState.value.copy(
                sleepTimerOption = SleepTimerOption.END_OF_VIDEO,
                sleepTimerRemainingSec = -1L
            )
            return
        }

        val totalSeconds = option.minutes * 60L
        _uiState.value = _uiState.value.copy(
            sleepTimerOption = option,
            sleepTimerRemainingSec = totalSeconds
        )
        sleepTimerJob = scope.launch {
            var remaining = totalSeconds
            while (isActive && remaining > 0) {
                delay(1_000L)
                remaining -= 1
                _uiState.value = _uiState.value.copy(sleepTimerRemainingSec = remaining)
            }
            if (isActive && remaining <= 0L) {
                pause()
                _uiState.value = _uiState.value.copy(
                    sleepTimerOption = SleepTimerOption.OFF,
                    sleepTimerRemainingSec = 0L
                )
            }
        }
    }

    fun cancelSleepTimer() = setSleepTimer(SleepTimerOption.OFF)

    fun retryCurrentVideo() {
        val current = _uiState.value.currentVideo ?: return
        _uiState.value = _uiState.value.copy(errorMessage = null)
        prepareVideoItem(current, _uiState.value.currentPositionMs, autoPlay = true)
    }

    fun saveCurrentProgress() {
        val video = _uiState.value.currentVideo ?: return
        val pos = _exoPlayer.currentPosition.coerceAtLeast(0L)
        val dur = _exoPlayer.duration.coerceAtLeast(video.durationMs)
        if (dur > 0L) {
            onProgressSaveCallback?.invoke(video, pos, dur)
        }
    }

    private fun startPositionTicker() {
        if (positionTickerJob?.isActive == true) return
        positionTickerJob = scope.launch {
            var ticks = 0
            while (isActive) {
                val pos = _exoPlayer.currentPosition.coerceAtLeast(0L)
                val dur = _exoPlayer.duration.coerceAtLeast(_uiState.value.durationMs)
                _uiState.value = _uiState.value.copy(
                    currentPositionMs = pos,
                    durationMs = dur
                )
                updateDisplayedSubtitle()
                ticks++
                if (ticks % 10 == 0 && _exoPlayer.isPlaying) {
                    saveCurrentProgress()
                }
                delay(250L)
            }
        }
    }

    private fun updateDisplayedSubtitle() {
        val state = _uiState.value
        if (!state.subtitlesEnabled) {
            if (state.activeSubtitleText.isNotEmpty()) {
                _uiState.value = state.copy(activeSubtitleText = "")
            }
            return
        }
        val text = if (externalCues.isNotEmpty()) {
            SubtitleParser.findActiveSubtitle(
                cues = externalCues,
                playbackPositionMs = _exoPlayer.currentPosition,
                delayMs = state.subtitleDelayMs
            )
        } else {
            embeddedCueText
        }
        if (text != state.activeSubtitleText) {
            _uiState.value = state.copy(activeSubtitleText = text)
        }
    }

    private fun extractTracks(tracks: Tracks) {
        val audioList = mutableListOf<AudioTrackInfo>()
        val subList = mutableListOf<SubtitleTrackInfo>()

        tracks.groups.forEachIndexed { groupIdx, group ->
            for (trackIdx in 0 until group.length) {
                if (!group.isTrackSupported(trackIdx)) continue
                val format = group.getTrackFormat(trackIdx)
                val lang = format.language?.uppercase() ?: "UND"
                val label = format.label ?: when (group.type) {
                    C.TRACK_TYPE_AUDIO -> "Audio ${audioList.size + 1} ($lang)"
                    C.TRACK_TYPE_TEXT -> "Subtitle ${subList.size + 1} ($lang)"
                    else -> "Track ${trackIdx + 1}"
                }
                when (group.type) {
                    C.TRACK_TYPE_AUDIO -> audioList.add(
                        AudioTrackInfo(
                            groupIndex = groupIdx,
                            trackIndex = trackIdx,
                            label = label,
                            language = lang,
                            channels = format.channelCount.coerceAtLeast(2),
                            isSelected = group.isTrackSelected(trackIdx)
                        )
                    )
                    C.TRACK_TYPE_TEXT -> subList.add(
                        SubtitleTrackInfo(
                            groupIndex = groupIdx,
                            trackIndex = trackIdx,
                            label = label,
                            language = lang,
                            isSelected = group.isTrackSelected(trackIdx)
                        )
                    )
                }
            }
        }

        _uiState.value = _uiState.value.copy(
            audioTracks = audioList,
            subtitleTracks = subList
        )
    }

    companion object {
        @Volatile
        private var INSTANCE: MediaPlayerManager? = null

        fun getInstance(context: Context): MediaPlayerManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: MediaPlayerManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
