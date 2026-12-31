/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.services.shell.recording

import android.media.AudioRecord
import com.kitsumed.shizucallrecorder.services.shell.recording.capture.IAudioCapture
import com.kitsumed.shizucallrecorder.utils.AppLogger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Single direct-allocated PCM audio frame holding primary and optional secondary buffers.
 *
 * Uses [ByteBuffer.allocateDirect] because [AudioRecord.read] requires direct buffers
 * to avoid silently returning 0 bytes.
 */
internal class ShellAudioFrame(hasSecondary: Boolean) {
    val primaryBuffer: ByteBuffer = ByteBuffer.allocateDirect(AudioConfig.BLOCK_SIZE_BYTES)
        .order(ByteOrder.nativeOrder())
    val secondaryBuffer: ByteBuffer? = if (hasSecondary) {
        ByteBuffer.allocateDirect(AudioConfig.BLOCK_SIZE_BYTES).order(ByteOrder.nativeOrder())
    } else null

    var primaryRead: Int = 0
    var secondaryRead: Int = 0
}

/**
 * Bounded object pool bridging the capture and encoder threads without per-frame allocation.
 */
internal class ShellAudioFramePool(
    val capacity: Int = (2_000L / AudioConfig.BLOCK_DURATION_MS).toInt()
) {
    private val emptyQueue = ArrayBlockingQueue<ShellAudioFrame>(capacity)
    private val readyQueue = ArrayBlockingQueue<ShellAudioFrame>(capacity)

    /** Pre-allocates [capacity] clean frames for a new recording session. */
    fun reset(hasSecondary: Boolean) {
        emptyQueue.clear()
        readyQueue.clear()
        repeat(capacity) {
            emptyQueue.add(ShellAudioFrame(hasSecondary = hasSecondary))
        }
    }

    fun isReadyEmpty(): Boolean = readyQueue.isEmpty()

    fun pollEmpty(timeoutMs: Long = 5L): ShellAudioFrame? =
        emptyQueue.poll(timeoutMs, TimeUnit.MILLISECONDS)

    fun pollReady(timeoutMs: Long = 100L): ShellAudioFrame? =
        readyQueue.poll(timeoutMs, TimeUnit.MILLISECONDS)

    fun recycle(frame: ShellAudioFrame) {
        emptyQueue.put(frame)
    }

    fun enqueueReady(frame: ShellAudioFrame) {
        readyQueue.put(frame)
    }
}

/**
 * Tracks consecutive silent PCM blocks for a single capture source and logs recovery transitions.
 */
internal class ShellSilenceTracker(
    private val role: String,
    private val capture: IAudioCapture<*>
) {
    var consecutiveSilentBlocks: Long = 0L
        private set

    private var warningEmitted: Boolean = false

    /**
     * Inspects the freshly captured bytes in [buffer] and returns `true` if non-silent audio was heard.
     */
    fun recordBlock(buffer: ByteBuffer, byteCount: Int): Boolean {
        if (isBufferSilent(buffer, byteCount)) {
            consecutiveSilentBlocks++
            if (consecutiveSilentBlocks % AudioConfig.SILENCE_WARNING_INTERVAL_BLOCKS == 0L && !warningEmitted) {
                warningEmitted = true
                AppLogger.w(
                    "$role capture (${capture.plan}) has been silent for the last " +
                        "$consecutiveSilentBlocks blocks. Was Silenced By Android? --> " +
                        "${capture.isCaptureSilenced()}"
                )
            }
            return false
        }

        if (warningEmitted) {
            AppLogger.i(
                "$role capture (${capture.plan}) resumed audio after " +
                    "$consecutiveSilentBlocks silent blocks."
            )
            warningEmitted = false
        }
        consecutiveSilentBlocks = 0L
        return true
    }

    fun hasExceededFailureThreshold(): Boolean =
        consecutiveSilentBlocks >= AudioConfig.SILENCE_FAILURE_INTERVAL_BLOCKS
}

/**
 * Translates native [AudioRecord.read] error codes into human-readable strings.
 */
internal fun parseAudioRecordError(errorCode: Int): String {
    return when (errorCode) {
        AudioRecord.ERROR_INVALID_OPERATION -> "ERROR_INVALID_OPERATION"
        AudioRecord.ERROR_BAD_VALUE -> "ERROR_BAD_VALUE"
        AudioRecord.ERROR_DEAD_OBJECT -> "ERROR_DEAD_OBJECT"
        AudioRecord.ERROR -> "ERROR (GENERIC)"
        else -> "UNKNOWN_ERROR ($errorCode)"
    } + " ($errorCode)"
}

/**
 * Checks whether all 16-bit PCM samples in [buffer] starting at its current position fall below
 * [AudioConfig.SILENCE_FAILURE_AMPLITUDE].
 */
internal fun isBufferSilent(buffer: ByteBuffer, byteCount: Int): Boolean {
    val sampleCount = byteCount / AudioConfig.PCM_BYTES_PER_SAMPLE
    if (sampleCount <= 0) return true

    val baseOffset = buffer.position()
    for (i in 0 until sampleCount) {
        val sample = buffer.getShort(baseOffset + i * AudioConfig.PCM_BYTES_PER_SAMPLE).toInt()
        val absSample = if (sample == Int.MIN_VALUE) Int.MAX_VALUE else abs(sample)
        if (absSample > AudioConfig.SILENCE_FAILURE_AMPLITUDE) {
            return false
        }
    }
    return true
}
