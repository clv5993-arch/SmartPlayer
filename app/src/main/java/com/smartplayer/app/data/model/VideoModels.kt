package com.smartplayer.app.data.model

import android.net.Uri
import java.util.Locale

data class VideoItem(
    val id: Long,
    val uri: Uri,
    val title: String,
    val displayName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val dateModifiedSec: Long,
    val folderPath: String,
    val folderName: String,
    val mimeType: String,
    val width: Int = 0,
    val height: Int = 0,
    val isSafExternal: Boolean = false
) {
    val uriString: String get() = uri.toString()

    val resolutionLabel: String
        get() = when {
            width >= 3840 || height >= 2160 -> "4K"
            width >= 1920 || height >= 1080 -> "1080p"
            width >= 1280 || height >= 720 -> "720p"
            width > 0 && height > 0 -> "${minOf(width, height)}p"
            else -> ""
        }

    val extensionLabel: String
        get() = displayName.substringAfterLast('.', "").uppercase(Locale.US)
}

data class VideoFolder(
    val path: String,
    val name: String,
    val videoCount: Int,
    val totalSizeBytes: Long,
    val latestModifiedSec: Long,
    val sampleThumbnailUri: Uri?
)

enum class SortOption(val label: String) {
    NAME("Name"),
    DATE("Date"),
    SIZE("Size"),
    DURATION("Duration")
}

enum class SortOrder(val label: String) {
    ASC("Ascending"),
    DESC("Descending")
}

enum class ViewMode {
    LIST,
    GRID
}

enum class AspectRatioMode(val label: String) {
    FIT("Fit"),
    ZOOM("Zoom"),
    STRETCH("Stretch"),
    CROP("Crop")
}

enum class AppThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    AMOLED("AMOLED Black")
}

enum class DecoderMode(val label: String, val description: String) {
    AUTO("Auto", "Prefer hardware with software fallback"),
    HARDWARE("Hardware (HW)", "Use device hardware decoders only"),
    SOFTWARE("Software (SW)", "Prefer software/extension decoders")
}

data class AudioTrackInfo(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String,
    val channels: Int,
    val isSelected: Boolean
)

data class SubtitleTrackInfo(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String,
    val isSelected: Boolean
)

data class ExternalSubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

enum class SleepTimerOption(val label: String, val minutes: Int) {
    OFF("Off", 0),
    MIN_10("10 minutes", 10),
    MIN_15("15 minutes", 15),
    MIN_30("30 minutes", 30),
    MIN_45("45 minutes", 45),
    MIN_60("60 minutes", 60),
    END_OF_VIDEO("End of video", -1)
}

object FormatUtils {
    fun formatDuration(ms: Long): String {
        val safeMs = ms.coerceAtLeast(0L)
        val totalSeconds = safeMs / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatFileSize(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe >= 1_073_741_824L -> String.format(Locale.US, "%.2f GB", safe / 1_073_741_824.0)
            safe >= 1_048_576L -> String.format(Locale.US, "%.1f MB", safe / 1_048_576.0)
            safe >= 1_024L -> String.format(Locale.US, "%.0f KB", safe / 1_024.0)
            else -> "$safe B"
        }
    }

    fun formatDelayMs(delayMs: Long): String {
        return when {
            delayMs > 0 -> "+${delayMs} ms"
            delayMs < 0 -> "$delayMs ms"
            else -> "0 ms"
        }
    }
}
