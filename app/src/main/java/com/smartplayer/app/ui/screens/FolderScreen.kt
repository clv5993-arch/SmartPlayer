package com.smartplayer.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.smartplayer.app.ui.components.EmptyLibraryView
import com.smartplayer.app.ui.components.FolderCard
import com.smartplayer.app.ui.components.PermissionRequestCard
import com.smartplayer.app.ui.components.VideoListRow
import com.smartplayer.app.ui.components.rememberOfflineVideoImageLoader
import com.smartplayer.app.ui.viewmodel.SmartPlayerViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderScreen(
    viewModel: SmartPlayerViewModel,
    initialFolderPath: String? = null,
    initialFolderName: String? = null,
    onRequestPermission: () -> Unit,
    onOpenSafFolder: () -> Unit,
    onOpenSafVideo: () -> Unit,
    onOpenVideo: (VideoItem, List<VideoItem>) -> Unit
) {
    val hasPermission by viewModel.hasStoragePermission.collectAsState()
    val folders by viewModel.visibleFolders.collectAsState()
    val hiddenFolders by viewModel.hiddenFolders.collectAsState()
    val progressMap by viewModel.progressByUri.collectAsState()

    var activeFolderPath by remember(initialFolderPath) { mutableStateOf(initialFolderPath) }
    var activeFolderName by remember(initialFolderName) { mutableStateOf(initialFolderName) }
    var showHiddenDialog by remember { mutableStateOf(false) }
    var infoVideo by remember { mutableStateOf<VideoItem?>(null) }
    val imageLoader = rememberOfflineVideoImageLoader()

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    if (activeFolderPath != null) {
                        IconButton(onClick = {
                            activeFolderPath = null
                            activeFolderName = null
                        }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to folders"
                            )
                        }
                    }
                },
                title = {
                    Text(
                        text = activeFolderName ?: "Folders",
                        style = MaterialTheme.typography.headlineSmall
                    )
                },
                actions = {
                    IconButton(onClick = { showHiddenDialog = true }) {
                        Icon(
                            imageVector = Icons.Filled.VisibilityOff,
                            contentDescription = "Manage hidden folders"
                        )
                    }
                    IconButton(onClick = onOpenSafFolder) {
                        Icon(
                            imageVector = Icons.Filled.CreateNewFolder,
                            contentDescription = "Add folder via Storage Access Framework"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (!hasPermission && folders.isEmpty()) {
                PermissionRequestCard(
                    onGrantPermission = onRequestPermission,
                    onOpenWithSaf = onOpenSafVideo,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else if (activeFolderPath != null) {
                val folderVideos = viewModel.getVideosInFolder(activeFolderPath!!)
                if (folderVideos.isEmpty()) {
                    EmptyLibraryView(
                        message = "No videos in this folder.",
                        onOpenWithSaf = onOpenSafVideo,
                        onRefresh = { viewModel.refreshLibrary() },
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(folderVideos, key = { it.uriString }) { video ->
                            VideoListRow(
                                video = video,
                                history = progressMap[video.uriString],
                                imageLoader = imageLoader,
                                onClick = { onOpenVideo(video, folderVideos) },
                                onHideFolder = {
                                    viewModel.hideFolder(video.folderPath, video.folderName)
                                    activeFolderPath = null
                                    activeFolderName = null
                                },
                                onShowInfo = { infoVideo = video }
                            )
                        }
                    }
                }
            } else {
                if (folders.isEmpty()) {
                    EmptyLibraryView(
                        message = "No video folders visible. Check hidden folders or add one via SAF.",
                        onOpenWithSaf = onOpenSafFolder,
                        onRefresh = { viewModel.refreshLibrary() },
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(folders, key = { it.path }) { folder ->
                            FolderCard(
                                folder = folder,
                                onClick = {
                                    activeFolderPath = folder.path
                                    activeFolderName = folder.name
                                },
                                onHideFolder = { viewModel.hideFolder(folder.path, folder.name) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showHiddenDialog) {
        AlertDialog(
            onDismissRequest = { showHiddenDialog = false },
            title = { Text("Hidden Private Folders") },
            text = {
                if (hiddenFolders.isEmpty()) {
                    Text("No hidden folders. Use the menu on any folder to hide it from the main library.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        hiddenFolders.forEach { hidden ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(hidden.folderName, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        hidden.folderPath,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { viewModel.unhideFolder(hidden.folderPath) }) {
                                    Icon(
                                        imageVector = Icons.Filled.Visibility,
                                        contentDescription = "Unhide folder"
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHiddenDialog = false }) {
                    Text("Done")
                }
            }
        )
    }

    infoVideo?.let { video ->
        VideoDetailsDialog(video = video, onDismiss = { infoVideo = null })
    }
}
