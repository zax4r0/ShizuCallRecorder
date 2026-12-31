/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.utils

import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Log
import com.kitsumed.shizucallrecorder.BuildConfig
import com.kitsumed.shizucallrecorder.ILogCallback
import com.kitsumed.shizucallrecorder.data.AppPreferences
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Unified, thread-safe logging facade with phone-number redaction and cross-process IPC bridging
 * from the privileged ShellService process. File rotation and SAF export live in [AppLoggerFileWriter].
 */
object AppLogger {

    private const val TAG_PREFIX = "SCR:"
    private const val TAG = "${TAG_PREFIX}AppLogger"

    private val fileWriter = AppLoggerFileWriter()
    private val phoneRedactionRegex = Regex("(?<!\\d)(?:\\+?(?:\\d[-.\\s]?){8,14}\\d)(?!\\d)")

    private var remoteCallback: ILogCallback? = null
    private var prefs: AppPreferences? = null
    private var remoteRedactionEnabled: Boolean = true

    /** True when running outside the main application process (e.g. Shizuku ShellService). */
    private val isRemoteProcess: Boolean
        get() = Application.getProcessName() != BuildConfig.APPLICATION_ID

    private val isRedactionEnabled: Boolean
        get() = if (isRemoteProcess) remoteRedactionEnabled else prefs?.isDebugEnabled() != true

    /**
     * AIDL stub hosted by the main application process to receive logs emitted by remote processes.
     */
    val callback: ILogCallback.Stub by lazy {
        if (isRemoteProcess) {
            throw IllegalStateException("AppLogger.callback IPC stub must only be accessed and hosted from the main application process.")
        }
        object : ILogCallback.Stub() {
            override fun onLogEvent(level: String, tag: String, message: String, throwableStackTrace: String?) {
                val fullMessage = if (throwableStackTrace != null) "$message\n$throwableStackTrace" else message
                val redacted = if (isRedactionEnabled) redact(fullMessage) else fullMessage
                logInternal(level, formatTag(tag), redacted, null)
            }
        }
    }

    /** Extracts the calling class name from the current stack trace and prefixes it with [TAG_PREFIX]. */
    fun getCallerTag(): String {
        val loggerClassName = AppLogger::class.java.name
        for (element in Throwable().stackTrace) {
            val className = element.className
            if (className == loggerClassName) continue
            if (className.startsWith(BuildConfig.APPLICATION_ID)) {
                return formatTag(formatClassName(className))
            }
        }
        return "SCR:UnknownClassName"
    }

    /**
     * Initializes disk logging and crash flushing for the main application process.
     *
     * @throws IllegalStateException if called from a remote process; use [initAsRemote] instead.
     */
    fun init(context: Context) {
        if (isRemoteProcess) {
            throw IllegalStateException("init() should not be called from a remote process context. Use initAsRemote() instead.")
        }
        prefs = AppPreferences(context)
        fileWriter.start(context.cacheDir)

        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            e(TAG, "Caught an uncaught exception, flushing logs to disk before process death...", throwable)
            fileWriter.flushSync()
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }

    /**
     * Initializes IPC log forwarding for a remote process (e.g. ShellService).
     *
     * @throws IllegalStateException if called from the main application process.
     */
    fun initAsRemote(callback: ILogCallback, isRedactionEnabled: Boolean = true) {
        if (!isRemoteProcess) {
            throw IllegalStateException("initAsRemote() should only be called from a remote process context. Use init() for the main app process.")
        }
        this.remoteCallback = callback
        this.remoteRedactionEnabled = isRedactionEnabled
        Log.i(TAG, "Initialized in remote process context. All logs will be forwarded via IPC to the main application process.")
    }

    /** Deletes the internal log file and resets the writer state asynchronously. */
    fun clearLogs() = fileWriter.clear()

    /** Streams diagnostic metadata and internal logs to a user-selected SAF [destinationUri]. */
    fun exportReport(context: Context, destinationUri: Uri) =
        fileWriter.exportReport(context, destinationUri, TAG)

    /** Logs a Verbose level message and optional throwable trace. */
    fun v(tag: String, message: String, t: Throwable? = null) = emit("V", tag, message, t) { tg, m, tr ->
        if (tr != null) Log.v(tg, m, tr) else Log.v(tg, m)
    }

    fun v(message: String, t: Throwable? = null) = v(getCallerTag(), message, t)

    /** Logs a Debug level message and optional throwable trace. */
    fun d(tag: String, message: String, t: Throwable? = null) = emit("D", tag, message, t) { tg, m, tr ->
        if (tr != null) Log.d(tg, m, tr) else Log.d(tg, m)
    }

    fun d(message: String, t: Throwable? = null) = d(getCallerTag(), message, t)

    /** Logs an Info level message and optional throwable trace. */
    fun i(tag: String, message: String, t: Throwable? = null) = emit("I", tag, message, t) { tg, m, tr ->
        if (tr != null) Log.i(tg, m, tr) else Log.i(tg, m)
    }

    fun i(message: String, t: Throwable? = null) = i(getCallerTag(), message, t)

    /** Logs a Warning level message and optional throwable trace. */
    fun w(tag: String, message: String, t: Throwable? = null) = emit("W", tag, message, t) { tg, m, tr ->
        if (tr != null) Log.w(tg, m, tr) else Log.w(tg, m)
    }

    fun w(message: String, t: Throwable? = null) = w(getCallerTag(), message, t)

    /** Logs an Error level message and optional throwable trace. */
    fun e(tag: String, message: String, t: Throwable? = null) = emit("E", tag, message, t) { tg, m, tr ->
        if (tr != null) Log.e(tg, m, tr) else Log.e(tg, m)
    }

    fun e(message: String, t: Throwable? = null) = e(getCallerTag(), message, t)

    private inline fun emit(
        level: String,
        tag: String,
        message: String,
        t: Throwable?,
        logcat: (String, String, Throwable?) -> Unit
    ) {
        val finalMessage = if (isRedactionEnabled) redact(message) else message
        logcat(tag, finalMessage, t)
        logInternal(level, tag, finalMessage, t)
    }

    /**
     * Forwards an already-redacted message either over IPC (remote process) or to [fileWriter].
     */
    private fun logInternal(level: String, tag: String, message: String, t: Throwable?) {
        if (isRemoteProcess) {
            val cb = remoteCallback
            if (cb == null) {
                Log.w(TAG, "IPC Drop: Log event triggered in remote process, but initAsRemote() was never called.")
                return
            }
            try {
                cb.onLogEvent(level, tag, message, t?.let { Log.getStackTraceString(it) })
            } catch (e: Exception) {
                Log.v(TAG, "Failed to send log event via IPC callback, likely due to remote process death. Message was: $message", e)
            }
            return
        }

        if (prefs?.isLoggingEnabled() != true) return

        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        val fullMessage = message + (t?.let { "\n${Log.getStackTraceString(it)}" } ?: "")
        fileWriter.enqueue("$time [$level] $tag: $fullMessage")
    }

    private fun redact(msg: String): String = msg.replace(phoneRedactionRegex, "[PHONE_REDACTED]")

    private fun formatClassName(className: String): String {
        val simpleName = className.substringAfterLast('.')
        val dollarIndex = simpleName.indexOf('$')
        return if (dollarIndex > 0) simpleName.substring(0, dollarIndex) else simpleName
    }

    private fun formatTag(tag: String): String = if (tag.startsWith(TAG_PREFIX)) tag else "$TAG_PREFIX$tag"
}
