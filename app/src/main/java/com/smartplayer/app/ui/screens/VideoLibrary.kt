package com.smartplayer.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.smartplayer.app.data.model.VideoItem
import com.smartplayer.app.data.model.ViewMode
import com.smartplayer.app.ui.components.EmptyLibraryView
import com.smartplayer.app.ui.components.PermissionRequestCard
import com.smartplayer.app.ui.components.SortAndViewBar
import com.smartplayer.app.ui.components.VideoGridCard
import com.smartplayer.app.ui.components.VideoListRow
import com.smartplayer.app.ui.components.rememberOfflineVideoImageLoader
import com.smartplayer.app.ui.viewmodel.SmartPlayerViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoLibrary(
    viewModel: SmartPlayerViewModel,
    onRequestPermission: () -> Unit,
    onOpenSafVideo: () -> Unit,
    onOpenVideo: (VideoItem, List<VideoItem>) -> Unit
) {
    val hasPermission by viewModel.hasStoragePermission.collectAsState()
    val videos by viewModel.visibleVideos.collectAsState()
    val progressMap by viewModel.progressByUri.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val sortOption by viewModel.sortOption.collectAsState()
    val sortOrder by viewModel.sortOrder.collectAsState()
    val viewMode by viewModel.viewMode.collectAsState()

    var showSearch by remember { mutableStateOf(false) }
    var infoVideo by remember { mutableStateOf<VideoItem?>(null) }
    val imageLoader = rememberOfflineVideoImageLoader()

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    title = { Text("All Videos", style = MaterialTheme.typography.headlineSmall) },
                    actions = {
                        IconButton(onClick = {
                            showSearch = !showSearch
                            if (!showSearch) viewModel.setSearchQuery("")
                        }) {
                            Icon(
                                imageVector = if (showSearch) Icons.Filled.Close else Icons.Filled.Search,
                                contentDescription = "Search"
                            )
                        }
                        IconButton(onClick = onOpenSafVideo) {
                            Icon(
                                imageVector = Icons.Filled.FolderOpen,
                                contentDescription = "Open local file"
                            )
                        }
                    }
                )
                if (showSearch) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { viewModel.setSearchQuery(it) },
                        placeholder = { Text("Filter videos by name...") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
                if (videos.isNotEmpty()) {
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
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                !hasPermission && videos.isEmpty() -> {
                    PermissionRequestCard(
                        onGrantPermission = onRequestPermission,
                        onOpenWithSaf = onOpenSafVideo,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                videos.isEmpty() -> {
                    EmptyLibraryView(
                        message = if (searchQuery.isNotBlank()) {
                            "No videos match \"$searchQuery\"."
                        } else {
                            "Your video library is empty."
                        },
                        onOpenWithSaf = onOpenSafVideo,
                        onRefresh = { viewModel.refreshLibrary() },
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                viewMode == ViewMode.LIST -> {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(videos, key = { it.uriString }) { video ->
                            VideoListRow(
                                video = video,
                                history = progressMap[video.uriString],
                                imageLoader = imageLoader,
                                onClick = { onOpenVideo(video, videos) },
                                onHideFolder = { viewModel.hideFolder(video.folderPath, video.folderName) },
                                onShowInfo = { infoVideo = video }
                            )
                        }
                    }
                }
                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 168.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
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
            }
        }
    }

    infoVideo?.let { video ->
        VideoDetailsDialog(video = video, onDismiss = { infoVideo = null })
    }
}
