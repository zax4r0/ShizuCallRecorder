/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.utils

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Process
import com.kitsumed.shizucallrecorder.BuildConfig
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.system.permissions.AppPermission
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import eu.darken.porter.sdk.Porter
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Manages asynchronous disk persistence, line-count rotation, synchronous crash flushing,
 * and diagnostic report export for [AppLogger].
 */
internal class AppLoggerFileWriter {

    companion object {
        private const val LOG_FILE_NAME = "app_debug.log"
        private const val MAX_LOG_LINES = 1500
        private const val LINES_TO_KEEP = 1000
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val channel = Channel<String>(capacity = Channel.UNLIMITED)
    private val fileMutex = Mutex()

    private var logWriter: BufferedWriter? = null
    private var lineCount = 0
    private var logFile: File? = null

    /**
     * Opens the debug log file in [cacheDir] and starts the background writer/rotation loop.
     */
    fun start(cacheDir: File) {
        logFile = File(cacheDir, LOG_FILE_NAME)

        scope.launch {
            fileMutex.withLock {
                lineCount = if (logFile?.exists() == true) logFile!!.readLines().size else 0
                logWriter = logFile?.let { BufferedWriter(FileWriter(it, true)) }
            }

            for (line in channel) {
                fileMutex.withLock {
                    logWriter?.apply {
                        write(line)
                        newLine()
                        flush()
                        lineCount++
                    }

                    if (lineCount >= MAX_LOG_LINES) {
                        rotateLocked()
                    }
                }
            }
        }
    }

    /** Enqueues a pre-formatted, already-redacted log line for asynchronous disk persistence. */
    fun enqueue(formattedLine: String) {
        channel.trySend(formattedLine)
    }

    /** Deletes the existing log file and resets the buffered writer and line counter. */
    fun clear() {
        scope.launch {
            fileMutex.withLock {
                logWriter?.close()
                logFile?.delete()
                logWriter = logFile?.let { BufferedWriter(FileWriter(it, true)) }
                lineCount = 0
            }
        }
    }

    /**
     * Synchronously drains pending log entries to disk during process crashes.
     * Errors are suppressed so the original uncaught exception still propagates.
     */
    fun flushSync() {
        val file = logFile ?: return
        try {
            FileWriter(file, true).use { writer ->
                var message = channel.tryReceive().getOrNull()
                while (message != null) {
                    writer.write(message)
                    writer.append('\n')
                    message = channel.tryReceive().getOrNull()
                }
                writer.flush()
            }
        } catch (_: Exception) {
            // Already crashing; ignore I/O errors so the original exception propagates.
        }
    }

    /**
     * Writes diagnostic system/app metadata followed by the debug log history to [destinationUri].
     */
    fun exportReport(context: Context, destinationUri: Uri, logTag: String) {
        val file = logFile ?: return
        val prefs = AppPreferences(context)
        context.contentResolver.openOutputStream(destinationUri, "w")?.use { outputStream ->
            PrintWriter(OutputStreamWriter(outputStream, Charsets.UTF_8)).use { writer ->
                writeReportHeader(context, prefs, writer)
                writer.flush()

                if (file.exists()) {
                    file.inputStream().use { inputStream ->
                        inputStream.copyTo(outputStream)
                    }
                } else {
                    AppLogger.w(logTag, "No logs found in internal storage to export.")
                }
            }
        }
    }

    private fun rotateLocked() {
        logWriter?.close()
        logFile?.let { file ->
            if (file.exists()) {
                val keptLines = file.readLines().takeLast(LINES_TO_KEEP)
                file.writeText(keptLines.joinToString("\n") + "\n")
                lineCount = keptLines.size
            }
        }
        logWriter = logFile?.let { BufferedWriter(FileWriter(it, true)) }
    }

    private fun writeReportHeader(
        context: Context,
        prefs: AppPreferences,
        writer: PrintWriter
    ) {
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.CANADA).format(Date())
        writer.println("=== ShizuCallRecorder AppLogger Export ===")
        writer.println("Generated: $timestamp")
        writer.println("App Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        val porterInfo = Porter.connection.value?.serverInfo
        writer.println("Porter Backend / API: ${porterInfo?.backend ?: "Disconnected"} (v${porterInfo?.version ?: -1})")
        writer.println("Manufacturer: ${Build.MANUFACTURER}")
        writer.println("Model: ${Build.MODEL}")
        writer.println("Device: ${Build.DEVICE}")
        writer.println("Product: ${Build.PRODUCT}")
        writer.println("Android Version: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        writer.println("Installed Application UID (Kernel): ${Process.myUid()}")
        writer.println("Current UserHandle ID (User Profile): ${Process.myUserHandle().hashCode()}")
        writer.println("Device Country Iso Estimation: ${PhoneNumberManager.getInstance(context).getDeviceCountryIso()}")
        writer.println("Log Redaction Disabled / Debug Mode : ${prefs.isDebugEnabled()}")
        writer.println("Call Detection Method: ${prefs.getCallDetectionMode().key}")
        writer.println()
        writer.println("=== Call Detection Method Permissions List ===")
        prefs.getCallDetectionMode().requiredPermissions.forEach { permission ->
            val grantedState = if (permission.isGranted(context)) "Granted" else "MISSING"
            val (type, name) = when (permission) {
                is AppPermission.Runtime -> "Runtime" to permission.manifestString
                is AppPermission.Elevated.AppOp -> "AppOp" to permission.permissionIdentifier
            }
            writer.println("[$type] $name: $grantedState")
        }
        writer.println("==============================================")
        writer.println()
    }
}
