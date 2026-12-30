package com.smartplayer.app.data.repository

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.smartplayer.app.data.model.SortOption
import com.smartplayer.app.data.model.SortOrder
import com.smartplayer.app.data.model.VideoFolder
import com.smartplayer.app.data.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class VideoRepository(private val context: Context) {

    companion object {
        val SUPPORTED_EXTENSIONS = setOf(
            "mp4", "mkv", "avi", "mov", "3gp", "3gpp", "webm",
            "m4v", "ts", "mts", "m2ts", "flv", "wmv", "mpg", "mpeg", "ogv"
        )
    }

    suspend fun scanDeviceVideos(): List<VideoItem> = withContext(Dispatchers.IO) {
        val videos = mutableListOf<VideoItem>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projection = mutableListOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_MODIFIED,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.BUCKET_ID
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.RELATIVE_PATH)
            } else {
                @Suppress("DEPRECATION")
                add(MediaStore.Video.Media.DATA)
            }
        }.toTypedArray()

        val sortOrder = "${MediaStore.Video.Media.DATE_MODIFIED} DESC"

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                "${MediaStore.Video.Media.SIZE} > 0",
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val bucketNameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                } else -1
                @Suppress("DEPRECATION")
                val dataCol = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                } else -1

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val displayName = cursor.getString(nameCol) ?: "Video_$id"
                    val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                        ?: displayName.substringBeforeLast('.')
                    val duration = cursor.getLong(durationCol).coerceAtLeast(0L)
                    val size = cursor.getLong(sizeCol).coerceAtLeast(0L)
                    val dateModified = cursor.getLong(dateCol)
                    val mimeType = cursor.getString(mimeCol) ?: "video/*"
                    val width = cursor.getInt(widthCol)
                    val height = cursor.getInt(heightCol)
                    val bucketName = cursor.getString(bucketNameCol)?.takeIf { it.isNotBlank() }
                        ?: "Internal Storage"

                    val folderPath = when {
                        relPathCol >= 0 -> cursor.getString(relPathCol)?.trimEnd('/') ?: bucketName
                        dataCol >= 0 -> {
                            val raw = cursor.getString(dataCol)
                            if (raw != null) File(raw).parent ?: bucketName else bucketName
                        }
                        else -> bucketName
                    }

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        id
                    )

                    videos.add(
                        VideoItem(
                            id = id,
                            uri = contentUri,
                            title = title,
                            displayName = displayName,
                            durationMs = duration,
                            sizeBytes = size,
                            dateModifiedSec = dateModified,
                            folderPath = folderPath,
                            folderName = bucketName,
                            mimeType = mimeType,
                            width = width,
                            height = height
                        )
                    )
                }
            }
        }

        videos
    }

    suspend fun resolveSafVideo(uri: Uri): VideoItem? = withContext(Dispatchers.IO) {
        runCatching {
            var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "Local Video"
            var sizeBytes = 0L
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        cursor.getString(nameIdx)?.let { displayName = it }
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        sizeBytes = cursor.getLong(sizeIdx)
                    }
                }
            }

            val mimeType = context.contentResolver.getType(uri) ?: "video/*"
            var durationMs = 0L
            var width = 0
            var height = 0

            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull() ?: 0
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull() ?: 0
            } catch (_: Exception) {
                // Keep default metadata if retriever cannot parse exotic container
            } finally {
                runCatching { retriever.release() }
            }

            VideoItem(
                id = uri.toString().hashCode().toLong(),
                uri = uri,
                title = displayName.substringBeforeLast('.'),
                displayName = displayName,
                durationMs = durationMs,
                sizeBytes = sizeBytes,
                dateModifiedSec = System.currentTimeMillis() / 1000L,
                folderPath = "SAF/${uri.authority ?: "External"}",
                folderName = "Opened Files",
                mimeType = mimeType,
                width = width,
                height = height,
                isSafExternal = true
            )
        }.getOrNull()
    }

    suspend fun scanSafTree(treeUri: Uri): List<VideoItem> = withContext(Dispatchers.IO) {
        val result = mutableListOf<VideoItem>()
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext emptyList()
        val folderName = root.name ?: "SAF Folder"
        val folderPath = "SAF/$folderName"

        fun collect(dir: DocumentFile) {
            dir.listFiles().forEach { doc ->
                if (doc.isDirectory) {
                    collect(doc)
                } else if (doc.isFile) {
                    val name = doc.name ?: return@forEach
                    val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
                    val mime = doc.type ?: ""
                    if (mime.startsWith("video/") || ext in SUPPORTED_EXTENSIONS) {
                        result.add(
                            VideoItem(
                                id = doc.uri.toString().hashCode().toLong(),
                                uri = doc.uri,
                                title = name.substringBeforeLast('.'),
                                displayName = name,
                                durationMs = 0L,
                                sizeBytes = doc.length(),
                                dateModifiedSec = doc.lastModified() / 1000L,
                                folderPath = folderPath,
                                folderName = folderName,
                                mimeType = mime.ifBlank { "video/*" },
                                isSafExternal = true
                            )
                        )
                    }
                }
            }
        }

        runCatching { collect(root) }
        result
    }

    fun groupByFolders(
        videos: List<VideoItem>,
        hiddenFolderPaths: Set<String>
    ): List<VideoFolder> {
        return videos
            .filter { it.folderPath !in hiddenFolderPaths }
            .groupBy { it.folderPath }
            .map { (path, items) ->
                val first = items.first()
                VideoFolder(
                    path = path,
                    name = first.folderName,
                    videoCount = items.size,
                    totalSizeBytes = items.sumOf { it.sizeBytes },
                    latestModifiedSec = items.maxOfOrNull { it.dateModifiedSec } ?: 0L,
                    sampleThumbnailUri = items.firstOrNull()?.uri
                )
            }
            .sortedByDescending { it.latestModifiedSec }
    }

    fun filterAndSortVideos(
        videos: List<VideoItem>,
        hiddenFolderPaths: Set<String>,
        searchQuery: String,
        sortOption: SortOption,
        sortOrder: SortOrder,
        folderFilterPath: String? = null
    ): List<VideoItem> {
        val query = searchQuery.trim().lowercase(Locale.US)
        val filtered = videos.filter { video ->
            val visibleFolder = video.folderPath !in hiddenFolderPaths
            val matchesFolder = folderFilterPath == null || video.folderPath == folderFilterPath
            val matchesQuery = query.isEmpty() ||
                video.title.lowercase(Locale.US).contains(query) ||
                video.displayName.lowercase(Locale.US).contains(query) ||
                video.folderName.lowercase(Locale.US).contains(query)
            visibleFolder && matchesFolder && matchesQuery
        }

        val comparator = when (sortOption) {
            SortOption.NAME -> compareBy<VideoItem> { it.displayName.lowercase(Locale.US) }
            SortOption.DATE -> compareBy<VideoItem> { it.dateModifiedSec }
            SortOption.SIZE -> compareBy<VideoItem> { it.sizeBytes }
            SortOption.DURATION -> compareBy<VideoItem> { it.durationMs }
        }

        return if (sortOrder == SortOrder.ASC) {
            filtered.sortedWith(comparator)
        } else {
            filtered.sortedWith(comparator.reversed())
        }
    }
}
