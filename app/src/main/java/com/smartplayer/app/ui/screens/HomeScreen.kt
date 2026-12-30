package com.smartplayer.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.smartplayer.app.data.model.FormatUtils
import com.smartplayer.app.data.model.VideoItem
import com.smartplayer.app.data.model.ViewMode
import com.smartplayer.app.ui.components.EmptyLibraryView
import com.smartplayer.app.ui.components.FolderCard
import com.smartplayer.app.ui.components.PermissionRequestCard
import com.smartplayer.app.ui.components.RecentVideoCard
import com.smartplayer.app.ui.components.SmartPlayerLogo
import com.smartplayer.app.ui.components.SortAndViewBar
import com.smartplayer.app.ui.components.VideoGridCard
import com.smartplayer.app.ui.components.VideoListRow
import com.smartplayer.app.ui.components.rememberOfflineVideoImageLoader
import com.smartplayer.app.ui.viewmodel.SmartPlayerViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: SmartPlayerViewModel,
    onRequestPermission: () -> Unit,
    onOpenSafVideo: () -> Unit,
    onOpenVideo: (VideoItem, List<VideoItem>) -> Unit,
    onOpenFolder: (String, String) -> Unit,
    onOpenSettings: () -> Unit
) {
    val hasPermission by viewModel.hasStoragePermission.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val videos by viewModel.visibleVideos.collectAsState()
    val folders by viewModel.visibleFolders.collectAsState()
    val recentVideos by viewModel.recentlyPlayedVideos.collectAsState()
    val progressMap by viewModel.progressByUri.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val sortOption by viewModel.sortOption.collectAsState()
    val sortOrder by viewModel.sortOrder.collectAsState()
    val viewMode by viewModel.viewMode.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var searchExpanded by remember { mutableStateOf(false) }
    var infoVideo by remember { mutableStateOf<VideoItem?>(null) }

    val imageLoader = rememberOfflineVideoImageLoader()

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SmartPlayerLogo(size = 34.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Smart Player",
                                style = MaterialTheme.typography.headlineSmall
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            searchExpanded = !searchExpanded
                            if (!searchExpanded) viewModel.setSearchQuery("")
                        }) {
                            Icon(
                                imageVector = if (searchExpanded) Icons.Filled.Close else Icons.Filled.Search,
                                contentDescription = "Search videos"
                            )
                        }
                        IconButton(onClick = onOpenSafVideo) {
                            Icon(
                                imageVector = Icons.Filled.FolderOpen,
                                contentDescription = "Open local video file"
                            )
                        }
                        IconButton(onClick = { viewModel.refreshLibrary() }) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Rescan library"
                            )
                        }
                    }
                )

                AnimatedVisibility(visible = searchExpanded) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { viewModel.setSearchQuery(it) },
                        placeholder = { Text("Search videos by filename...") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }

                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.background
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Videos") }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Folders") }
                    )
                }

                if (isScanning) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onOpenSettings,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = "Settings"
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (!hasPermission && videos.isEmpty()) {
                PermissionRequestCard(
                    onGrantPermission = onRequestPermission,
                    onOpenWithSaf = onOpenSafVideo,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else if (selectedTab == 0) {
                if (videos.isEmpty() && recentVideos.isEmpty()) {
                    EmptyLibraryView(
                        message = if (searchQuery.isNotBlank()) {
                            "No videos matching \"$searchQuery\"."
                        } else {
                            "No local videos found on this device."
                        },
                        onOpenWithSaf = onOpenSafVideo,
                        onRefresh = { viewModel.refreshLibrary() },
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else if (viewMode == ViewMode.LIST) {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (recentVideos.isNotEmpty() && searchQuery.isBlank()) {
                            item(key = "recent_header") {
                                Text(
                                    text = "Recently Played",
                                    style = MaterialTheme.typography.titleLarge,
                                    modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 6.dp)
                                )
                            }
                            item(key = "recent_row") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(recentVideos, key = { it.first.uriString }) { (vid, hist) ->
                                        RecentVideoCard(
                                            video = vid,
                                            history = hist,
                                            imageLoader = imageLoader,
                                            onClick = { onOpenVideo(vid, videos.ifEmpty { listOf(vid) }) }
                                        )
                                    }
                                }
                            }
                        }

                        item(key = "all_videos_header") {
                            Column {
                                Text(
                                    text = "All Videos",
                                    style = MaterialTheme.typography.titleLarge,
                                    modifier = Modifier.padding(start = 16.dp, top = 12.dp)
                                )
                                SortAndViewBar(
                                    videoCount = videos.size,
                                    sortOption = sortOption,
                                    sortOrder = sortOrder,
                                    viewMode = viewMode,
                                    onSelectSort = { viewModel.setSortOption(it) },
                                    onToggleViewMode = { viewModel.toggleViewMode() }
                                )
                            }
                        }

                        items(videos, key = { it.uriString }) { video ->
                            VideoListRow(
                                video = video,
                                history = progressMap[video.uriString],
                                imageLoader = imageLoader,
                                onClick = { onOpenVideo(video, videos) },
                                onHideFolder = { viewModel.hideFolder(video.folderPath, video.folderName) },
                                onShowInfo = { infoVideo = video },
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 168.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (recentVideos.isNotEmpty() && searchQuery.isBlank()) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Column {
                                    Text(
                                        text = "Recently Played",
                                        style = MaterialTheme.typography.titleLarge,
                                        modifier = Modifier.padding(top = 12.dp, bottom = 8.dp)
                                    )
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(recentVideos, key = { it.first.uriString }) { (vid, hist) ->
                                            RecentVideoCard(
                                                video = vid,
                                                history = hist,
                                                imageLoader = imageLoader,
                                                onClick = { onOpenVideo(vid, videos.ifEmpty { listOf(vid) }) }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Column {
                                Text(
                                    text = "All Videos",
                                    style = MaterialTheme.typography.titleLarge,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                                SortAndViewBar(
                                    videoCount = videos.size,
                                    sortOption = sortOption,
                                    sortOrder = sortOrder,
                                    viewMode = viewMode,
                                    onSelectSort = { viewModel.setSortOption(it) },
                                    onToggleViewMode = { viewModel.toggleViewMode() },
                                    modifier = Modifier.padding(horizontal = 0.dp)
                                )
                            }
                        }

                        items(videos, key = { it.uriString }) { video ->
                            VideoGridCard(
                                video = video,
                                history = progressMap[video.uriString],
                                imageLoader = imageLoader,
                                onClick = { onOpenVideo(video, videos) }
                            )
                        }
                    }
                }
            } else {
                // Folders tab inside Home
                if (folders.isEmpty()) {
                    EmptyLibraryView(
                        message = "No visible video folders found.",
                        onOpenWithSaf = onOpenSafVideo,
                        onRefresh = { viewModel.refreshLibrary() },
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(folders, key = { it.path }) { folder ->
                            FolderCard(
                                folder = folder,
                                onClick = { onOpenFolder(folder.path, folder.name) },
                                onHideFolder = { viewModel.hideFolder(folder.path, folder.name) }
                            )
                        }
                    }
                }
            }
        }
    }

    infoVideo?.let { video ->
        VideoDetailsDialog(video = video, onDismiss = { infoVideo = null })
    }
}

@Composable
fun VideoDetailsDialog(
    video: VideoItem,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Video Details") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("File: ${video.displayName}", style = MaterialTheme.typography.bodyMedium)
                Text("Folder: ${video.folderPath}", style = MaterialTheme.typography.bodySmall)
                Text("Duration: ${FormatUtils.formatDuration(video.durationMs)}", style = MaterialTheme.typography.bodySmall)
                Text("Size: ${FormatUtils.formatFileSize(video.sizeBytes)}", style = MaterialTheme.typography.bodySmall)
                if (video.width > 0 && video.height > 0) {
                    Text("Resolution: ${video.width} × ${video.height}", style = MaterialTheme.typography.bodySmall)
                }
                Text("MIME: ${video.mimeType}", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
