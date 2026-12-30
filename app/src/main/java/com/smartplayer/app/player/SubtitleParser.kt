package com.smartplayer.app.player

import android.content.Context
import android.net.Uri
import com.smartplayer.app.data.model.ExternalSubtitleCue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale

/**
 * Offline parser for SRT, VTT, SSA, and ASS subtitle files loaded via Storage Access Framework.
 * Supports real-time millisecond synchronization offsets during playback.
 */
object SubtitleParser {

    private val srtTimeRegex = Regex(
        """(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})"""
    )
    private val assTagRegex = Regex("""\{[^}]*}""")
    private val htmlTagRegex = Regex("""<[^>]*>""")

    suspend fun parseUri(context: Context, uri: Uri, fileNameHint: String = ""): List<ExternalSubtitleCue> =
        withContext(Dispatchers.IO) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
                }
            }.getOrNull() ?: return@withContext emptyList()

            val lowerName = (fileNameHint.ifBlank { uri.lastPathSegment ?: "" }).lowercase(Locale.US)
            val isAssOrSsa = lowerName.endsWith(".ass") ||
                lowerName.endsWith(".ssa") ||
                content.contains("[Events]", ignoreCase = true)

            if (isAssOrSsa) {
                parseAssSsa(content)
            } else {
                parseSrtOrVtt(content)
            }
        }

    private fun parseSrtOrVtt(content: String): List<ExternalSubtitleCue> {
        val cues = mutableListOf<ExternalSubtitleCue>()
        val normalized = content.replace("\r\n", "\n").replace("\r", "\n")
        val blocks = normalized.split(Regex("\n\\s*\n"))

        for (block in blocks) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isEmpty()) continue
            val timeLineIndex = lines.indexOfFirst { it.contains("-->") }
            if (timeLineIndex < 0) continue

            val match = srtTimeRegex.find(lines[timeLineIndex]) ?: continue
            val startMs = toMillis(
                match.groupValues[1].toLong(),
                match.groupValues[2].toLong(),
                match.groupValues[3].toLong(),
                padMillis(match.groupValues[4])
            )
            val endMs = toMillis(
                match.groupValues[5].toLong(),
                match.groupValues[6].toLong(),
                match.groupValues[7].toLong(),
                padMillis(match.groupValues[8])
            )

            val text = lines.drop(timeLineIndex + 1)
                .joinToString("\n")
                .replace(htmlTagRegex, "")
                .trim()

            if (text.isNotEmpty() && endMs > startMs) {
                cues.add(ExternalSubtitleCue(startMs, endMs, text))
            }
        }
        return cues.sortedBy { it.startMs }
    }

    private fun parseAssSsa(content: String): List<ExternalSubtitleCue> {
        val cues = mutableListOf<ExternalSubtitleCue>()
        val lines = content.replace("\r\n", "\n").lines()
        var startIdx = 1
        var endIdx = 2
        var textIdx = 9

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.startsWith("Format:", ignoreCase = true)) {
                val cols = line.substringAfter(":").split(",").map { it.trim().lowercase(Locale.US) }
                cols.indexOf("start").takeIf { it >= 0 }?.let { startIdx = it }
                cols.indexOf("end").takeIf { it >= 0 }?.let { endIdx = it }
                cols.indexOf("text").takeIf { it >= 0 }?.let { textIdx = it }
            } else if (line.startsWith("Dialogue:", ignoreCase = true)) {
                val payload = line.substringAfter(":").trimStart()
                val parts = payload.split(",", limit = textIdx + 1)
                if (parts.size > textIdx) {
                    val startMs = parseAssTimestamp(parts[startIdx].trim()) ?: continue
                    val endMs = parseAssTimestamp(parts[endIdx].trim()) ?: continue
                    val cleaned = parts[textIdx]
                        .replace(assTagRegex, "")
                        .replace("\\N", "\n")
                        .replace("\\n", "\n")
                        .replace("\\h", " ")
                        .trim()
                    if (cleaned.isNotEmpty() && endMs > startMs) {
                        cues.add(ExternalSubtitleCue(startMs, endMs, cleaned))
                    }
                }
            }
        }
        return cues.sortedBy { it.startMs }
    }

    private fun parseAssTimestamp(ts: String): Long? {
        val parts = ts.split(":")
        if (parts.size != 3) return null
        val h = parts[0].toLongOrNull() ?: return null
        val m = parts[1].toLongOrNull() ?: return null
        val secParts = parts[2].split(".")
        val s = secParts[0].toLongOrNull() ?: return null
        val cs = secParts.getOrNull(1)?.take(2)?.padEnd(2, '0')?.toLongOrNull() ?: 0L
        return toMillis(h, m, s, cs * 10L)
    }

    private fun padMillis(raw: String): Long {
        val normalized = when (raw.length) {
            1 -> "${raw}00"
            2 -> "${raw}0"
            else -> raw.take(3)
        }
        return normalized.toLongOrNull() ?: 0L
    }

    private fun toMillis(h: Long, m: Long, s: Long, ms: Long): Long =
        ((h * 3600L) + (m * 60L) + s) * 1000L + ms

    fun findActiveSubtitle(
        cues: List<ExternalSubtitleCue>,
        playbackPositionMs: Long,
        delayMs: Long
    ): String {
        if (cues.isEmpty()) return ""
        val adjustedTime = playbackPositionMs - delayMs
        return cues.filter { adjustedTime in it.startMs..it.endMs }
            .joinToString("\n") { it.text }
    }
}
