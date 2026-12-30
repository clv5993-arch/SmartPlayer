package com.smartplayer.app.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.smartplayer.app.data.local.HiddenFolderEntity
import com.smartplayer.app.data.local.PlaybackHistory
import com.smartplayer.app.data.local.PlaybackHistoryEntity
import com.smartplayer.app.data.local.SmartPlayerDatabase
import com.smartplayer.app.data.local.UserPreferencesEntity
import com.smartplayer.app.data.model.AppThemeMode
import com.smartplayer.app.data.model.DecoderMode
import com.smartplayer.app.data.model.SortOption
import com.smartplayer.app.data.model.SortOrder
import com.smartplayer.app.data.model.VideoFolder
import com.smartplayer.app.data.model.VideoItem
import com.smartplayer.app.data.model.ViewMode
import com.smartplayer.app.data.repository.VideoRepository
import com.smartplayer.app.player.MediaPlayerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SmartPlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = VideoRepository(application.applicationContext)
    private val database = SmartPlayerDatabase.getInstance(application.applicationContext)
    private val playbackHistory = PlaybackHistory(database.smartPlayerDao())
    val playerManager: MediaPlayerManager = MediaPlayerManager.getInstance(application.applicationContext)

    private val _mediaStoreVideos = MutableStateFlow<List<VideoItem>>(emptyList())
    private val _safVideos = MutableStateFlow<List<VideoItem>>(emptyList())
    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _hasStoragePermission = MutableStateFlow(false)
    val hasStoragePermission: StateFlow<Boolean> = _hasStoragePermission.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortOption = MutableStateFlow(SortOption.DATE)
    val sortOption: StateFlow<SortOption> = _sortOption.asStateFlow()

    private val _sortOrder = MutableStateFlow(SortOrder.DESC)
    val sortOrder: StateFlow<SortOrder> = _sortOrder.asStateFlow()

    private val _viewMode = MutableStateFlow(ViewMode.LIST)
    val viewMode: StateFlow<ViewMode> = _viewMode.asStateFlow()

    val preferences: StateFlow<UserPreferencesEntity> = playbackHistory.observePreferences()
        .map { it ?: UserPreferencesEntity() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferencesEntity())

    val themeMode: StateFlow<AppThemeMode> = preferences
        .map { prefs ->
            runCatching { AppThemeMode.valueOf(prefs.themeMode) }.getOrDefault(AppThemeMode.DARK)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppThemeMode.DARK)

    val hiddenFolders: StateFlow<List<HiddenFolderEntity>> = playbackHistory.observeHiddenFolders()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val recentHistory: StateFlow<List<PlaybackHistoryEntity>> = playbackHistory.observeRecent(16)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val progressByUri: StateFlow<Map<String, PlaybackHistoryEntity>> = playbackHistory.observeAll()
        .map { list -> list.associateBy { it.videoUri } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val allCombinedVideos: StateFlow<List<VideoItem>> = combine(
        _mediaStoreVideos,
        _safVideos
    ) { local, saf ->
        val seen = HashSet<String>()
        buildList {
            for (item in local) {
                if (seen.add(item.uriString)) add(item)
            }
            for (item in saf) {
                if (seen.add(item.uriString)) add(item)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val visibleVideos: StateFlow<List<VideoItem>> = combine(
        allCombinedVideos,
        hiddenFolders,
        _searchQuery,
        _sortOption,
        _sortOrder
    ) { videos, hidden, query, sort, order ->
        val hiddenPaths = hidden.map { it.folderPath }.toSet()
        repository.filterAndSortVideos(
            videos = videos,
            hiddenFolderPaths = hiddenPaths,
            searchQuery = query,
            sortOption = sort,
            sortOrder = order
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val visibleFolders: StateFlow<List<VideoFolder>> = combine(
        allCombinedVideos,
        hiddenFolders
    ) { videos, hidden ->
        val hiddenPaths = hidden.map { it.folderPath }.toSet()
        repository.groupByFolders(videos, hiddenPaths)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val recentlyPlayedVideos: StateFlow<List<Pair<VideoItem, PlaybackHistoryEntity>>> = combine(
        allCombinedVideos,
        recentHistory,
        hiddenFolders
    ) { videos, history, hidden ->
        val hiddenPaths = hidden.map { it.folderPath }.toSet()
        val videoMap = videos.associateBy { it.uriString }
        history.mapNotNull { entry ->
            if (entry.folderPath in hiddenPaths) return@mapNotNull null
            val existing = videoMap[entry.videoUri]
            val item = existing ?: VideoItem(
                id = entry.videoUri.hashCode().toLong(),
                uri = Uri.parse(entry.videoUri),
                title = entry.title,
                displayName = entry.title,
                durationMs = entry.durationMs,
                sizeBytes = entry.sizeBytes,
                dateModifiedSec = entry.lastPlayedAt / 1000L,
                folderPath = entry.folderPath,
                folderName = entry.folderPath.substringAfterLast('/'),
                mimeType = "video/*"
            )
            item to entry
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        playerManager.setProgressSaveCallback { video, positionMs, durationMs ->
            viewModelScope.launch {
                playbackHistory.recordProgress(
                    videoUri = video.uriString,
                    title = video.title,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    folderPath = video.folderPath,
                    sizeBytes = video.sizeBytes
                )
            }
        }

        viewModelScope.launch {
            preferences.collect { prefs ->
                val decoder = runCatching { DecoderMode.valueOf(prefs.defaultDecoderMode) }
                    .getOrDefault(DecoderMode.AUTO)
                playerManager.applyUserDefaults(
                    defaultSpeed = prefs.defaultPlaybackSpeed,
                    decoderMode = decoder,
                    hwAccel = prefs.hardwareAccelerationEnabled,
                    backgroundAudio = prefs.backgroundAudioEnabled,
                    defaultAudioDelayMs = prefs.defaultAudioDelayMs,
                    defaultSubtitleDelayMs = prefs.defaultSubtitleDelayMs,
                    audioBoost = prefs.audioBoostEnabled
                )
            }
        }
    }

    fun onPermissionResult(granted: Boolean) {
        _hasStoragePermission.value = granted
        if (granted) {
            refreshLibrary()
        }
    }

    fun refreshLibrary() {
        viewModelScope.launch {
            _isScanning.value = true
            _mediaStoreVideos.value = repository.scanDeviceVideos()
            _isScanning.value = false
        }
    }

    fun getVideosInFolder(folderPath: String): List<VideoItem> {
        val hiddenPaths = hiddenFolders.value.map { it.folderPath }.toSet()
        return repository.filterAndSortVideos(
            videos = allCombinedVideos.value,
            hiddenFolderPaths = hiddenPaths,
            searchQuery = _searchQuery.value,
            sortOption = _sortOption.value,
            sortOrder = _sortOrder.value,
            folderFilterPath = folderPath
        )
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSortOption(option: SortOption) {
        if (_sortOption.value == option) {
            _sortOrder.value = if (_sortOrder.value == SortOrder.ASC) SortOrder.DESC else SortOrder.ASC
        } else {
            _sortOption.value = option
        }
    }

    fun setSortOrder(order: SortOrder) {
        _sortOrder.value = order
    }

    fun toggleViewMode() {
        _viewMode.value = if (_viewMode.value == ViewMode.LIST) ViewMode.GRID else ViewMode.LIST
    }

    fun startPlayback(video: VideoItem, playlist: List<VideoItem>, onReadyToOpenPlayer: () -> Unit) {
        viewModelScope.launch {
            val prefs = preferences.value
            val resumePos = if (prefs.resumePlayback) {
                playbackHistory.getLastPosition(video.uriString)
            } else {
                0L
            }
            val safePlaylist = if (playlist.any { it.uriString == video.uriString }) {
                playlist
            } else {
                listOf(video)
            }
            val index = safePlaylist.indexOfFirst { it.uriString == video.uriString }.coerceAtLeast(0)
            playerManager.playPlaylist(safePlaylist, index, resumePos)
            onReadyToOpenPlayer()
        }
    }

    fun openExternalVideoUri(uri: Uri, onReadyToOpenPlayer: () -> Unit) {
        viewModelScope.launch {
            val item = repository.resolveSafVideo(uri) ?: return@launch
            _safVideos.value = (_safVideos.value + item).distinctBy { it.uriString }
            startPlayback(item, listOf(item), onReadyToOpenPlayer)
        }
    }

    fun importSafFolder(treeUri: Uri) {
        viewModelScope.launch {
            _isScanning.value = true
            val imported = repository.scanSafTree(treeUri)
            if (imported.isNotEmpty()) {
                _safVideos.value = (_safVideos.value + imported).distinctBy { it.uriString }
            }
            _isScanning.value = false
        }
    }

    fun hideFolder(folderPath: String, folderName: String) {
        viewModelScope.launch {
            playbackHistory.hideFolder(folderPath, folderName)
        }
    }

    fun unhideFolder(folderPath: String) {
        viewModelScope.launch {
            playbackHistory.unhideFolder(folderPath)
        }
    }

    fun clearPlaybackHistory() {
        viewModelScope.launch {
            playbackHistory.clearAll()
        }
    }

    fun updatePreferences(transform: (UserPreferencesEntity) -> UserPreferencesEntity) {
        viewModelScope.launch {
            val current = playbackHistory.getPreferencesOrDefault()
            playbackHistory.savePreferences(transform(current))
        }
    }
}
