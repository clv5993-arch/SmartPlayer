package com.smartplayer.app

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.smartplayer.app.ui.screens.FolderScreen
import com.smartplayer.app.ui.screens.HomeScreen
import com.smartplayer.app.ui.screens.SettingsScreen
import com.smartplayer.app.ui.screens.VideoLibrary
import com.smartplayer.app.ui.screens.VideoPlayerScreen
import com.smartplayer.app.ui.theme.SmartPlayerTheme
import com.smartplayer.app.ui.viewmodel.SmartPlayerViewModel

private enum class BottomTab(val label: String) {
    HOME("Home"),
    VIDEOS("Videos"),
    FOLDERS("Folders"),
    SETTINGS("Settings")
}

class MainActivity : AppCompatActivity() {

    private val viewModel: SmartPlayerViewModel by viewModels()

    private var isPlayerOpen by mutableStateOf(false)
    private var isInPipModeState by mutableStateOf(false)
    private var selectedTab by mutableStateOf(BottomTab.HOME)
    private var deepLinkFolderPath by mutableStateOf<String?>(null)
    private var deepLinkFolderName by mutableStateOf<String?>(null)

    private val videoPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants.values.any { it } || hasVideoReadPermission()
        viewModel.onPermissionResult(granted)
    }

    private val safVideoPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.openExternalVideoUri(uri) {
                isPlayerOpen = true
            }
        }
    }

    private val safFolderPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.importSafFolder(treeUri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (hasVideoReadPermission()) {
            viewModel.onPermissionResult(true)
        } else {
            requestVideoPermission()
        }

        handleIncomingVideoIntent(intent)

        setContent {
            val themeMode by viewModel.themeMode.collectAsState()

            SmartPlayerTheme(themeMode = themeMode) {
                SmartPlayerAppShell(
                    viewModel = viewModel,
                    isPlayerOpen = isPlayerOpen,
                    isInPipMode = isInPipModeState,
                    selectedTab = selectedTab,
                    deepLinkFolderPath = deepLinkFolderPath,
                    deepLinkFolderName = deepLinkFolderName,
                    onSelectTab = { tab ->
                        selectedTab = tab
                        if (tab != BottomTab.FOLDERS) {
                            deepLinkFolderPath = null
                            deepLinkFolderName = null
                        }
                    },
                    onOpenFolderFromHome = { path, name ->
                        deepLinkFolderPath = path
                        deepLinkFolderName = name
                        selectedTab = BottomTab.FOLDERS
                    },
                    onRequestPermission = { requestVideoPermission() },
                    onOpenSafVideo = { safVideoPickerLauncher.launch(arrayOf("video/*")) },
                    onOpenSafFolder = { safFolderPickerLauncher.launch(null) },
                    onOpenVideo = { video, playlist ->
                        viewModel.startPlayback(video, playlist) {
                            isPlayerOpen = true
                        }
                    },
                    onEnterPipMode = { enterSmartPlayerPip() },
                    onExitPlayer = { isPlayerOpen = false }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingVideoIntent(intent)
    }

    private fun handleIncomingVideoIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            val uri = intent.data ?: return
            viewModel.openExternalVideoUri(uri) {
                isPlayerOpen = true
            }
        }
    }

    private fun hasVideoReadPermission(): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestVideoPermission() {
        val perms = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.READ_MEDIA_VIDEO)
                add(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }.toTypedArray()
        videoPermissionLauncher.launch(perms)
    }

    private fun enterSmartPlayerPip() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (isPlayerOpen && viewModel.playerManager.uiState.value.isPlaying &&
            !viewModel.playerManager.uiState.value.backgroundAudioEnabled
        ) {
            enterSmartPlayerPip()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState = isInPictureInPictureMode
    }
}

@Composable
private fun SmartPlayerAppShell(
    viewModel: SmartPlayerViewModel,
    isPlayerOpen: Boolean,
    isInPipMode: Boolean,
    selectedTab: BottomTab,
    deepLinkFolderPath: String?,
    deepLinkFolderName: String?,
    onSelectTab: (BottomTab) -> Unit,
    onOpenFolderFromHome: (String, String) -> Unit,
    onRequestPermission: () -> Unit,
    onOpenSafVideo: () -> Unit,
    onOpenSafFolder: () -> Unit,
    onOpenVideo: (com.smartplayer.app.data.model.VideoItem, List<com.smartplayer.app.data.model.VideoItem>) -> Unit,
    onEnterPipMode: () -> Unit,
    onExitPlayer: () -> Unit
) {
    if (isPlayerOpen) {
        VideoPlayerScreen(
            viewModel = viewModel,
            isInPipMode = isInPipMode,
            onEnterPipMode = onEnterPipMode,
            onExitPlayer = onExitPlayer
        )
    } else {
        Scaffold(
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    BottomTab.entries.forEach { tab ->
                        val icon = when (tab) {
                            BottomTab.HOME -> Icons.Filled.Home
                            BottomTab.VIDEOS -> Icons.Filled.VideoLibrary
                            BottomTab.FOLDERS -> Icons.Filled.Folder
                            BottomTab.SETTINGS -> Icons.Filled.Settings
                        }
                        NavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = { onSelectTab(tab) },
                            icon = { Icon(icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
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
                when (selectedTab) {
                    BottomTab.HOME -> HomeScreen(
                        viewModel = viewModel,
                        onRequestPermission = onRequestPermission,
                        onOpenSafVideo = onOpenSafVideo,
                        onOpenVideo = onOpenVideo,
                        onOpenFolder = onOpenFolderFromHome,
                        onOpenSettings = { onSelectTab(BottomTab.SETTINGS) }
                    )
                    BottomTab.VIDEOS -> VideoLibrary(
                        viewModel = viewModel,
                        onRequestPermission = onRequestPermission,
                        onOpenSafVideo = onOpenSafVideo,
                        onOpenVideo = onOpenVideo
                    )
                    BottomTab.FOLDERS -> FolderScreen(
                        viewModel = viewModel,
                        initialFolderPath = deepLinkFolderPath,
                        initialFolderName = deepLinkFolderName,
                        onRequestPermission = onRequestPermission,
                        onOpenSafFolder = onOpenSafFolder,
                        onOpenSafVideo = onOpenSafVideo,
                        onOpenVideo = onOpenVideo
                    )
                    BottomTab.SETTINGS -> SettingsScreen(viewModel = viewModel)
                }
            }
        }
    }
}
