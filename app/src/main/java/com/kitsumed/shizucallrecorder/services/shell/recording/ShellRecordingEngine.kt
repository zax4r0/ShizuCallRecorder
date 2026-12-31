/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.services.shell.recording

import android.os.ParcelFileDescriptor
import android.os.Process
import com.kitsumed.shizucallrecorder.IRecordingCallback
import com.kitsumed.shizucallrecorder.data.recording.RecordingFailure
import com.kitsumed.shizucallrecorder.data.recording.RecordingPlan
import com.kitsumed.shizucallrecorder.services.shell.recording.capture.IAudioCapture
import com.kitsumed.shizucallrecorder.services.shell.recording.encoding.AudioEncoder
import com.kitsumed.shizucallrecorder.services.shell.recording.processing.PcmProcessor
import com.kitsumed.shizucallrecorder.services.shell.recording.processing.RecordingClock
import com.kitsumed.shizucallrecorder.utils.AppLogger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Owns the lifetime of one recording session, manages recording state, and coordinates
 * the capture and encoder threads running inside the privileged shell process.
 */
class ShellRecordingEngine {

    private val recordingActive = AtomicBoolean(false)
    private val recordingPaused = AtomicBoolean(false)

    private var outputFile: ParcelFileDescriptor? = null
    private var currentPlan: RecordingPlan? = null
    private var primaryCapture: IAudioCapture<*>? = null
    private var secondaryCapture: IAudioCapture<*>? = null
    private var captureThread: Thread? = null
    private var encoderThread: Thread? = null
    private var encoder: AudioEncoder? = null
    private var recordingCallback: IRecordingCallback? = null

    private val framePool = ShellAudioFramePool()

    /**
     * Finalizes an active session if the shell process exits unexpectedly so the output file
     * is not left truncated/corrupted.
     */
    private val shutdownHookThread = Thread({
        if (recordingActive.get()) {
            // Lambda caller cannot be resolved from the stack trace on release builds.
            AppLogger.w(
                "SCR:ShellRecordingEngine",
                "Shell process died unexpectedly with an active recording session. Finalizing recording..."
            )
            stop()
        }
    }, "ShellRecordingEngine-ShutdownHook")

    fun start(outputFile: ParcelFileDescriptor, plan: RecordingPlan, callback: IRecordingCallback) {
        synchronized(this) {
            if (!recordingActive.compareAndSet(false, true)) {
                throw IllegalStateException("A recording session is already active.")
            }

            try {
                this.recordingCallback = callback
                this.outputFile = outputFile
                this.currentPlan = plan
                this.recordingPaused.set(false)

                AppLogger.i(
                    "Recording session accepted. " +
                        "primary=${plan.primary}, " +
                        "secondary=${plan.secondary}, " +
                        "isAudioChannelSplitEnabled=${plan.isAudioChannelSplitEnabled}, " +
                        "codec=${plan.codec.key}, " +
                        "bitrate=${plan.bitrate}, poolSize=${framePool.capacity}"
                )

                framePool.reset(hasSecondary = plan.secondary != null)

                primaryCapture = plan.primary.createCapture()
                secondaryCapture = plan.secondary?.createCapture()

                val outputChannelCount = if (plan.isAudioChannelSplitEnabled) 2 else 1
                encoder = AudioEncoder(
                    outputFileDescriptor = outputFile.fileDescriptor,
                    codec = plan.codec,
                    channelCount = outputChannelCount,
                    bitrate = plan.bitrate
                )

                // Start both captures before reading to keep dual-source streams aligned.
                primaryCapture!!.start()
                secondaryCapture?.start()

                encoderThread = thread(name = "ShellRecordingEngine-EncoderThread", isDaemon = true) {
                    Process.setThreadPriority(Process.THREAD_PRIORITY_FOREGROUND)
                    encoderLoop()
                }

                captureThread = thread(name = "ShellRecordingEngine-CaptureThread", isDaemon = true) {
                    // Elevate priority to reduce AudioRecord buffer overflows and glitches.
                    Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
                    captureLoop()
                }

                attachShutdownHook()
                AppLogger.i("Native audio capture started.")
            } catch (e: Throwable) { // Catch all errors, including low-level native/encoder failures.
                AppLogger.e("Failed to start native recording session.", e)
                reportFailure(RecordingFailure.CAPTURE_START_FAILED)
                stop()
            }
        }
    }

    private fun captureLoop() {
        val primary = checkNotNull(primaryCapture)
        val secondary = secondaryCapture

        // Direct trash buffers shed load when the encoder lags; AudioRecord.read requires direct buffers.
        val trashPrimaryBuffer = ByteBuffer.allocateDirect(AudioConfig.BLOCK_SIZE_BYTES).order(ByteOrder.nativeOrder())
        val trashSecondaryBuffer = secondary?.let {
            ByteBuffer.allocateDirect(AudioConfig.BLOCK_SIZE_BYTES).order(ByteOrder.nativeOrder())
        }

        val primarySilence = ShellSilenceTracker("Primary", primary)
        val secondarySilence = secondary?.let { ShellSilenceTracker("Secondary", it) }
        var hasCapturedNonSilentAudio = false
        var droppedFrames = 0L

        try {
            while (recordingActive.get()) {
                val frame = framePool.pollEmpty()
                val pBuffer = frame?.primaryBuffer ?: trashPrimaryBuffer
                val sBuffer = frame?.secondaryBuffer ?: trashSecondaryBuffer

                pBuffer.clear()
                val primaryRead = primary.read(pBuffer, AudioConfig.BLOCK_SIZE_BYTES)
                if (primaryRead < 0) {
                    throw IllegalStateException("Primary audio capture failed: ${parseAudioRecordError(primaryRead)}")
                }
                if (primaryRead > 0) {
                    pBuffer.limit(primaryRead).position(0)
                    if (primarySilence.recordBlock(pBuffer, primaryRead)) hasCapturedNonSilentAudio = true
                }

                var secondaryRead = 0
                if (secondary != null && sBuffer != null) {
                    sBuffer.clear()
                    secondaryRead = secondary.read(sBuffer, AudioConfig.BLOCK_SIZE_BYTES)
                    if (secondaryRead < 0) {
                        throw IllegalStateException("Secondary audio capture failed: ${parseAudioRecordError(secondaryRead)}")
                    }
                    if (secondaryRead > 0) {
                        sBuffer.limit(secondaryRead).position(0)
                        if (secondarySilence?.recordBlock(sBuffer, secondaryRead) == true) hasCapturedNonSilentAudio = true
                    }
                }

                if (!hasCapturedNonSilentAudio) {
                    val primaryFailed = primarySilence.hasExceededFailureThreshold()
                    val secondaryFailed = secondarySilence?.hasExceededFailureThreshold() ?: true
                    if (primaryFailed && secondaryFailed) {
                        AppLogger.e(
                            "Both primary (${primary.plan}) and secondary (${secondary?.plan}) audio captures " +
                                "have been silent for over ${AudioConfig.SILENCE_FAILURE_INTERVAL_BLOCKS} blocks " +
                                "without ever capturing any audio. Stopping recording."
                        )
                        reportFailure(RecordingFailure.CAPTURE_IS_SILENT)
                        stop()
                        return
                    }
                }

                if (frame == null) {
                    droppedFrames++
                    if (droppedFrames % 10 == 0L) {
                        AppLogger.w("Encoder is lagging behind. Capture loop dropped $droppedFrames frames to prevent OS overflow.")
                    }
                    continue
                }

                // Recycle without advancing the encoder queue so paused time is excluded from output PTS.
                if (recordingPaused.get()) {
                    framePool.recycle(frame)
                    continue
                }

                frame.primaryRead = primaryRead
                frame.secondaryRead = secondaryRead
                framePool.enqueueReady(frame)
            }
        } catch (t: Throwable) {
            if (recordingActive.get()) AppLogger.e("Audio capture loop failed.", t)
            reportFailure(RecordingFailure.CAPTURE_READ_FAILED)
            stop()
        }
    }

    private fun encoderLoop() {
        val plan = currentPlan ?: return
        val processor = PcmProcessor(plan)
        val clock = RecordingClock()
        val outputChannelCount = if (plan.isAudioChannelSplitEnabled) 2 else 1
        val outputFrameSize = outputChannelCount * AudioConfig.PCM_BYTES_PER_SAMPLE

        val outputBuffer = ByteBuffer.allocateDirect(
            if (plan.isAudioChannelSplitEnabled) AudioConfig.STEREO_BLOCK_SIZE_BYTES else AudioConfig.BLOCK_SIZE_BYTES
        ).order(ByteOrder.nativeOrder())

        var blocksRead = 0L

        try {
            while (recordingActive.get() || !framePool.isReadyEmpty()) {
                val frame = framePool.pollReady() ?: continue
                blocksRead++
                outputBuffer.clear()

                val processedBytes = processor.process(
                    primary = frame.primaryBuffer,
                    primaryBytes = frame.primaryRead,
                    secondary = frame.secondaryBuffer,
                    secondaryBytes = frame.secondaryRead,
                    output = outputBuffer
                )

                if (processedBytes <= 0) {
                    AppLogger.w("Audio processing failed for frame $blocksRead, it returned $processedBytes. Skipping this frame.")
                    framePool.recycle(frame)
                    continue
                }

                val presentationTimeUs = clock.currentPresentationTimeUs()
                val frameCount = processedBytes / outputFrameSize
                outputBuffer.flip()

                encoder?.encode(pcm = outputBuffer, presentationTimeUs = presentationTimeUs)
                clock.advance(frameCount.toLong())

                if (blocksRead % AudioConfig.LOG_INTERVAL_BLOCKS == 0L) {
                    AppLogger.d("Audio encoding running. blocks=$blocksRead, ptsUs=$presentationTimeUs")
                }

                framePool.recycle(frame)
            }
        } catch (t: Throwable) {
            AppLogger.e("Audio encoding loop failed.", t)
            reportFailure(RecordingFailure.CAPTURE_READ_FAILED)
            stop()
        }
    }

    fun pause() {
        synchronized(this) {
            if (!recordingActive.get()) {
                AppLogger.w("pause() called without an active session.")
                return
            }
            if (!recordingPaused.compareAndSet(false, true)) {
                AppLogger.d("pause() ignored because session is already paused.")
                return
            }
            AppLogger.i("Native recording session paused.")
        }
    }

    fun resume() {
        synchronized(this) {
            if (!recordingActive.get()) {
                AppLogger.w("resume() called without an active session.")
                return
            }
            if (!recordingPaused.compareAndSet(true, false)) {
                AppLogger.d("resume() ignored because session is not paused.")
                return
            }
            AppLogger.i("Native recording session resumed.")
        }
    }

    fun stop() {
        synchronized(this) {
            val isActive = recordingActive.compareAndSet(true, false)
            val hasResources = primaryCapture != null || secondaryCapture != null || encoder != null || outputFile != null

            if (!isActive && !hasResources) {
                AppLogger.d("stop() called without an active session and without resources.")
                return
            } else if (!isActive) {
                AppLogger.w("stop() called without an active session, but resources are still allocated. Cleaning up resources.")
            }

            AppLogger.i("Stopping native recording session...")

            // Stop captures first so blocking read() calls unblock on the capture thread.
            runCatching { primaryCapture?.stop() }.onFailure { AppLogger.w("Failed to stop primary audio capture.", it) }
            primaryCapture = null

            runCatching { secondaryCapture?.stop() }.onFailure { AppLogger.w("Failed to stop secondary audio capture.", it) }
            secondaryCapture = null

            joinThread(captureThread, 2_000L, "capture")
            captureThread = null

            joinThread(encoderThread, 4_000L, "encoder")
            encoderThread = null

            // Finalize and release encoder only after no more PCM is submitted.
            runCatching { encoder?.finish() }.onFailure { AppLogger.e("Failed to finalize audio encoder.", it) }
            runCatching { encoder?.release() }.onFailure { AppLogger.w("Failed to release audio encoder.", it) }
            encoder = null
            currentPlan = null

            // Close output FD last so the muxer can finish writing headers/trailers.
            runCatching { outputFile?.close() }.onFailure { AppLogger.w("Failed to close recording output descriptor.", it) }
            outputFile = null
            recordingCallback = null
            recordingPaused.set(false)
            detachShutdownHook()

            AppLogger.i("Native recording session stopped.")
        }
    }

    private fun joinThread(target: Thread?, timeoutMs: Long, label: String) {
        if (target != null && target !== Thread.currentThread()) {
            runCatching { target.join(timeoutMs) }
                .onFailure { AppLogger.w("Failed waiting for $label thread shutdown.", it) }
        }
    }

    private fun attachShutdownHook() {
        runCatching { Runtime.getRuntime().addShutdownHook(shutdownHookThread) }
            .onFailure {
                AppLogger.w(
                    "Failed to attach the recording shutdown hook. An unexpected process death may leave a corrupted file.",
                    it
                )
            }
    }

    private fun detachShutdownHook(): Boolean =
        runCatching { Runtime.getRuntime().removeShutdownHook(shutdownHookThread) }.getOrDefault(false)

    private fun reportFailure(error: RecordingFailure) {
        runCatching { recordingCallback?.onRecordingFailure(error) }
            .onFailure { AppLogger.w("Failed to deliver recording failure callback.", it) }
    }
}
