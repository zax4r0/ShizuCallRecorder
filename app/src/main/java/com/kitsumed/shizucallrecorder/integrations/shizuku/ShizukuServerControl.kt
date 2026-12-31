/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.integrations.shizuku

import android.content.Context
import android.content.Intent
import com.kitsumed.shizucallrecorder.utils.AppLogger
import kotlinx.coroutines.delay
import rikka.shizuku.ShizukuProvider
import kotlin.time.Duration
import kotlin.time.TimeSource

/**
 * Low-level Shizuku server discovery, start/stop broadcast, and readiness polling helpers
 * backing [ShizukuConnectionManager]'s companion API.
 */
internal object ShizukuServerControl {

    const val ACTION_START_SERVER = "moe.shizuku.privileged.api.START"
    const val ACTION_STOP_SERVER = "moe.shizuku.privileged.api.STOP"

    /**
     * Resolves the Shizuku manager package via its declared permission so it still works
     * when the user has enabled Shizuku's "hide app" feature.
     */
    fun getPackageName(context: Context): String? {
        return runCatching {
            context.packageManager.getPermissionInfo(ShizukuProvider.PERMISSION, 0)
        }.getOrNull()?.packageName
    }

    /**
     * Sends a start or stop broadcast to the Shizuku manager package.
     *
     * @param expectAvailable `false` for start (skip if already running), `true` for stop (skip if already stopped).
     */
    fun sendServerBroadcast(
        context: Context,
        action: String,
        authKey: String,
        expectAvailable: Boolean,
        label: String
    ) {
        try {
            val available = ShizukuConnectionManager.isAvailable()
            if (available != expectAvailable) {
                val stateLabel = if (available) "running" else "stopped"
                AppLogger.i("Shizuku server is already $stateLabel, no need to send $label broadcast")
                return
            }

            val packageName = getPackageName(context)
                ?: throw IllegalStateException("Shizuku manager package not found, cannot $label server")

            val intent = Intent(action).apply {
                setPackage(packageName)
                putExtra("auth", authKey)
                addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            }
            context.sendBroadcast(intent)
            AppLogger.i("Sent broadcast to $label Shizuku server to $packageName")
        } catch (e: Exception) {
            AppLogger.e("Failed to send broadcast to $label Shizuku server", e)
        }
    }

    /**
     * Polls until the Shizuku binder responds or [timeout] elapses.
     */
    suspend fun waitForServer(timeout: Duration, pollInterval: Duration): Boolean {
        val startTime = TimeSource.Monotonic.markNow()
        while (startTime.elapsedNow() < timeout) {
            if (ShizukuConnectionManager.isAvailable()) {
                return true
            }
            delay(pollInterval)
        }

        AppLogger.w("Timed out waiting for Shizuku server after $timeout")
        return false
    }
}
