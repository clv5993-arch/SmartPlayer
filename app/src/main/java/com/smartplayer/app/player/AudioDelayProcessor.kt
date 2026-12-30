package com.smartplayer.app.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.min

/**
 * Real-time PCM ring-buffer AudioProcessor for positive audio delay adjustment (0 ms .. 2000 ms).
 */
@OptIn(UnstableApi::class)
class AudioDelayProcessor : BaseAudioProcessor() {

    @Volatile
    private var delayMs: Long = 0L

    private var ringBuffer: ByteArray = ByteArray(0)
    private var writePos: Int = 0
    private var readPos: Int = 0
    private var bufferedBytes: Int = 0
    private var targetDelayBytes: Int = 0
    private var bytesPerFrame: Int = 4
    private var sampleRateHz: Int = 48000

    fun setDelayMs(ms: Long) {
        val clamped = ms.coerceIn(0L, 2000L)
        if (delayMs != clamped) {
            delayMs = clamped
            reconfigureRingBuffer()
        }
    }

    fun getDelayMs(): Long = delayMs

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        sampleRateHz = inputAudioFormat.sampleRate
        bytesPerFrame = inputAudioFormat.bytesPerFrame.coerceAtLeast(2)
        reconfigureRingBuffer()
        return inputAudioFormat
    }

    private fun reconfigureRingBuffer() {
        val frames = ((sampleRateHz * delayMs) / 1000L).toInt().coerceAtLeast(0)
        targetDelayBytes = frames * bytesPerFrame
        val capacity = (targetDelayBytes + sampleRateHz * bytesPerFrame).coerceAtLeast(bytesPerFrame * 1024)
        ringBuffer = ByteArray(capacity)
        writePos = 0
        readPos = 0
        bufferedBytes = 0
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val delayBytes = targetDelayBytes
        if (delayBytes <= 0 || ringBuffer.isEmpty()) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val out = replaceOutputBuffer(remaining)
        var bytesToProcess = remaining
        val capacity = ringBuffer.size

        while (bytesToProcess > 0) {
            // Write one chunk into ring buffer
            val chunk = min(bytesToProcess, capacity - bufferedBytes)
            if (chunk > 0) {
                val firstPart = min(chunk, capacity - writePos)
                inputBuffer.get(ringBuffer, writePos, firstPart)
                val secondPart = chunk - firstPart
                if (secondPart > 0) {
                    inputBuffer.get(ringBuffer, 0, secondPart)
                }
                writePos = (writePos + chunk) % capacity
                bufferedBytes += chunk
                bytesToProcess -= chunk
            } else {
                // Buffer full: drain a chunk to output first
                val drain = min(bytesToProcess, bufferedBytes)
                drainFromRing(out, drain)
            }
        }

        // Emit silence while priming delay buffer, or emit delayed audio
        val outRemaining = out.remaining()
        if (bufferedBytes > delayBytes) {
            val ready = min(outRemaining, bufferedBytes - delayBytes)
            drainFromRing(out, ready)
        }
        while (out.hasRemaining()) {
            out.put(0.toByte())
        }
        out.flip()
    }

    private fun drainFromRing(out: ByteBuffer, count: Int) {
        val capacity = ringBuffer.size
        val firstPart = min(count, capacity - readPos)
        out.put(ringBuffer, readPos, firstPart)
        val secondPart = count - firstPart
        if (secondPart > 0) {
            out.put(ringBuffer, 0, secondPart)
        }
        readPos = (readPos + count) % capacity
        bufferedBytes -= count
    }

    override fun onFlush() {
        writePos = 0
        readPos = 0
        bufferedBytes = 0
    }

    override fun onReset() {
        ringBuffer = ByteArray(0)
        writePos = 0
        readPos = 0
        bufferedBytes = 0
        targetDelayBytes = 0
    }
}
