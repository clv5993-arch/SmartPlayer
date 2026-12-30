package com.smartplayer.app.ui.screens

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.core.os.LocaleListCompat
import com.smartplayer.app.data.model.AppThemeMode
import com.smartplayer.app.data.model.DecoderMode
import com.smartplayer.app.data.model.FormatUtils
import com.smartplayer.app.ui.viewmodel.SmartPlayerViewModel
import java.util.Locale
import kotlin.math.roundToInt

private data class AppLanguageOption(val code: String, val label: String)

private val supportedLanguages = listOf(
    AppLanguageOption("en", "English"),
    AppLanguageOption("hi", "Hindi (हिन्दी)"),
    AppLanguageOption("es", "Spanish (Español)"),
    AppLanguageOption("fr", "French (Français)"),
    AppLanguageOption("de", "German (Deutsch)"),
    AppLanguageOption("ar", "Arabic (العربية)")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SmartPlayerViewModel
) {
    val prefs by viewModel.preferences.collectAsState()
    val hiddenFolders by viewModel.hiddenFolders.collectAsState()

    var showThemeDialog by remember { mutableStateOf(false) }
    var showDecoderDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showHiddenDialog by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }

    val currentTheme = runCatching { AppThemeMode.valueOf(prefs.themeMode) }
        .getOrDefault(AppThemeMode.DARK)
    val currentDecoder = runCatching { DecoderMode.valueOf(prefs.defaultDecoderMode) }
        .getOrDefault(DecoderMode.AUTO)
    val currentLangLabel = supportedLanguages.firstOrNull { it.code == prefs.appLanguageCode }?.label ?: "English"

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = { Text("Settings", style = MaterialTheme.typography.headlineSmall) }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Appearance & Language
            item {
                SettingsSectionCard(title = "Appearance & Language") {
                    SettingsClickableRow(
                        title = "Theme",
                        subtitle = currentTheme.label,
                        onClick = { showThemeDialog = true }
                    )
                    HorizontalDivider()
                    SettingsClickableRow(
                        title = "App Language",
                        subtitle = currentLangLabel,
                        onClick = { showLanguageDialog = true }
                    )
                }
            }

            // Playback & Controls
            item {
                SettingsSectionCard(title = "Playback & Gestures") {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Default Playback Speed", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${String.format(Locale.US, "%.2f", prefs.defaultPlaybackSpeed)}x",
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = prefs.defaultPlaybackSpeed,
                            onValueChange = { raw ->
                                val stepped = ((raw * 4f).roundToInt() / 4f).coerceIn(0.25f, 3.0f)
                                viewModel.updatePreferences { it.copy(defaultPlaybackSpeed = stepped) }
                            },
                            valueRange = 0.25f..3.0f,
                            steps = 10
                        )
                    }
                    HorizontalDivider()
                    SettingsSwitchRow(
                        title = "Auto-Rotate Player",
                        subtitle = "Automatically adapt to landscape or portrait sensor orientation",
                        checked = prefs.autoRotate,
                        onCheckedChange = { enabled ->
                            viewModel.updatePreferences { it.copy(autoRotate = enabled) }
                        }
                    )
                    HorizontalDivider()
                    SettingsSwitchRow(
                        title = "Resume Playback",
                        subtitle = "Continue local videos from your last watched position",
                        checked = prefs.resumePlayback,
                        onCheckedChange = { enabled ->
                            viewModel.updatePreferences { it.copy(resumePlayback = enabled) }
                        }
                    )
                    HorizontalDivider()
                    SettingsSwitchRow(
                        title = "Gesture Controls",
                        subtitle = "Swipe to seek, brightness, volume, double-tap, long-press 2x & pinch zoom",
                        checked = prefs.gestureControlsEnabled,
                        onCheckedChange = { enabled ->
                            viewModel.updatePreferences { it.copy(gestureControlsEnabled = enabled) }
                        }
                    )
                }
            }

            // Video Decoder & Hardware Acceleration
            item {
                SettingsSectionCard(title = "Decoder & Hardware Acceleration") {
                    SettingsClickableRow(
                        title = "Default Video Decoder",
                        subtitle = "${currentDecoder.label} — ${currentDecoder.description}",
                        onClick = { showDecoderDialog = true }
                    )
                    HorizontalDivider()
                    SettingsSwitchRow(
                        title = "Hardware Acceleration & Fallback",
                        subtitle = "Use hardware codecs when supported with safe software fallback",
                        checked = prefs.hardwareAccelerationEnabled,
                        onCheckedChange = { enabled ->
                            viewModel.updatePreferences { it.copy(hardwareAccelerationEnabled = enabled) }
                        }
                    )
                }
            }

            // Subtitle Preferences
            item {
                SettingsSectionCard(title = "Subtitle Preferences") {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Subtitle Font Size", style = MaterialTheme.typography.titleMedium)
                            Text("${prefs.subtitleFontSizeSp.roundToInt()} sp", color = MaterialTheme.colorScheme.primary)
                        }
                        Slider(
                            value = prefs.subtitleFontSizeSp,
                            onValueChange = { size ->
                                viewModel.updatePreferences { it.copy(subtitleFontSizeSp = size.roundToInt().toFloat()) }
                            },
                            valueRange = 12f..32f
                        )
                    }
                    HorizontalDivider()
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Subtitle Background Opacity", style = MaterialTheme.typography.titleMedium)
                            Text("${(prefs.subtitleBgOpacity * 100).roundToInt()}%", color = MaterialTheme.colorScheme.primary)
                        }
                        Slider(
                            value = prefs.subtitleBgOpacity,
                            onValueChange = { op ->
                                viewModel.updatePreferences { it.copy(subtitleBgOpacity = op) }
                            },
                            valueRange = 0f..0.95f
                        )
                    }
                    HorizontalDivider()
                    SettingsClickableRow(
                        title = "Subtitle Text Color",
                        subtitle = when (prefs.subtitleTextColorHex) {
                            0xFFFFEB3BL -> "Yellow"
                            0xFF82B1FFL -> "Light Blue"
                            else -> "White"
                        },
                        onClick = {
                            val next = when (prefs.subtitleTextColorHex) {
                                0xFFFFFFFFL -> 0xFFFFEB3BL
                                0xFFFFEB3BL -> 0xFF82B1FFL
                                else -> 0xFFFFFFFFL
                            }
                            viewModel.updatePreferences { it.copy(subtitleTextColorHex = next) }
                        }
                    )
                }
            }

            // Audio Settings
            item {
                SettingsSectionCard(title = "Audio Settings") {
                    SettingsSwitchRow(
                        title = "Background Audio Playback",
                        subtitle = "Keep audio playing when switching apps or turning off the screen",
                        checked = prefs.backgroundAudioEnabled,
                        onCheckedChange = { enabled ->
                            viewModel.updatePreferences { it.copy(backgroundAudioEnabled = enabled) }
                        }
                    )
                    HorizontalDivider()
                    SettingsSwitchRow(
                        title = "Audio Loudness Boost",
                        subtitle = "Enhance quiet movie dialogue using Android LoudnessEnhancer",
                        checked = prefs.audioBoostEnabled,
                        onCheckedChange = { enabled ->
                            viewModel.updatePreferences { it.copy(audioBoostEnabled = enabled) }
                        }
                    )
                    HorizontalDivider()
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Default Audio Delay", style = MaterialTheme.typography.titleMedium)
                            Text(
                                FormatUtils.formatDelayMs(prefs.defaultAudioDelayMs),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = prefs.defaultAudioDelayMs.toFloat(),
                            onValueChange = { ms ->
                                val stepped = ((ms / 50f).roundToInt() * 50L).coerceIn(0L, 2000L)
                                viewModel.updatePreferences { it.copy(defaultAudioDelayMs = stepped) }
                            },
                            valueRange = 0f..2000f
                        )
                    }
                }
            }

            // Privacy & Offline Storage
            item {
                SettingsSectionCard(title = "Privacy & Local Library") {
                    SettingsClickableRow(
                        title = "Hidden Private Folders",
                        subtitle = "${hiddenFolders.size} folder(s) hidden from main library",
                        onClick = { showHiddenDialog = true }
                    )
                    HorizontalDivider()
                    SettingsClickableRow(
                        title = "Clear Playback History",
                        subtitle = "Remove all saved resume positions and recently played entries",
                        onClick = { showClearHistoryDialog = true }
                    )
                }
            }

            item {
                Text(
                    text = "Smart Player v1.0.0 • 100% Offline • Zero Internet Permissions",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        }
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text("Choose Theme") },
            text = {
                Column {
                    AppThemeMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.updatePreferences { it.copy(themeMode = mode.name) }
                                    showThemeDialog = false
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = currentTheme == mode,
                                onClick = {
                                    viewModel.updatePreferences { it.copy(themeMode = mode.name) }
                                    showThemeDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(mode.label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) { Text("Close") }
            }
        )
    }

    if (showDecoderDialog) {
        AlertDialog(
            onDismissRequest = { showDecoderDialog = false },
            title = { Text("Default Video Decoder") },
            text = {
                Column {
                    DecoderMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.updatePreferences { it.copy(defaultDecoderMode = mode.name) }
                                    showDecoderDialog = false
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = currentDecoder == mode,
                                onClick = {
                                    viewModel.updatePreferences { it.copy(defaultDecoderMode = mode.name) }
                                    showDecoderDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(mode.label, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    mode.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDecoderDialog = false }) { Text("Close") }
            }
        )
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text("App Language") },
            text = {
                Column {
                    supportedLanguages.forEach { lang ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.updatePreferences { it.copy(appLanguageCode = lang.code) }
                                    AppCompatDelegate.setApplicationLocales(
                                        LocaleListCompat.forLanguageTags(lang.code)
                                    )
                                    showLanguageDialog = false
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = prefs.appLanguageCode == lang.code,
                                onClick = {
                                    viewModel.updatePreferences { it.copy(appLanguageCode = lang.code) }
                                    AppCompatDelegate.setApplicationLocales(
                                        LocaleListCompat.forLanguageTags(lang.code)
                                    )
                                    showLanguageDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(lang.label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) { Text("Close") }
            }
        )
    }

    if (showHiddenDialog) {
        AlertDialog(
            onDismissRequest = { showHiddenDialog = false },
            title = { Text("Hidden Private Folders") },
            text = {
                if (hiddenFolders.isEmpty()) {
                    Text("No hidden folders.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        hiddenFolders.forEach { folder ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(folder.folderName, modifier = Modifier.weight(1f))
                                IconButton(onClick = { viewModel.unhideFolder(folder.folderPath) }) {
                                    Icon(Icons.Filled.Visibility, contentDescription = "Unhide")
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHiddenDialog = false }) { Text("Done") }
            }
        )
    }

    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            title = { Text("Clear Playback History?") },
            text = { Text("This will delete all saved resume timestamps and Recently Played items.") },
            confirmButton = {
                OutlinedButton(onClick = {
                    viewModel.clearPlaybackHistory()
                    showClearHistoryDialog = false
                }) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)
        )
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                content()
            }
        }
    }
}

@Composable
private fun SettingsClickableRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
