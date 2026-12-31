/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Porter!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.integrations.shizuku

import android.content.Context
import android.content.Intent
import com.kitsumed.shizucallrecorder.utils.AppLogger
import eu.darken.porter.sdk.Porter
import kotlinx.coroutines.delay
import kotlin.time.Duration
import kotlin.time.TimeSource

/**
 * Porter manager discovery, server broadcast helpers, and readiness polling
 * backing [ShizukuConnectionManager]. Zero legacy Shizuku imports.
 */
internal object ShizukuServerControl {

    const val ACTION_START_SERVER = "eu.darken.porter.START"
    const val ACTION_STOP_SERVER = "eu.darken.porter.STOP"

    private val PORTER_PACKAGES = listOf(
        "eu.zax4r0.porter",
        "eu.darken.porter",
    )

    /** Resolves the active or installed Porter manager package. */
    fun getPackageName(context: Context): String? {
        Porter.connection.value?.packageName?.takeIf { it.isNotBlank() }?.let { return it }
        val pm = context.packageManager
        return PORTER_PACKAGES.firstOrNull { pkg ->
            runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
        }
    }

    /** Sends a start or stop broadcast to the Porter manager package when state differs. */
    fun sendServerBroadcast(
        context: Context,
        action: String,
        authKey: String,
        expectAvailable: Boolean,
        label: String,
    ) {
        try {
            val available = ShizukuConnectionManager.isAvailable()
            if (available != expectAvailable) {
                val stateLabel = if (available) "running" else "stopped"
                AppLogger.i("Porter server is already $stateLabel, skipping $label broadcast")
                return
            }

            val packageName = getPackageName(context)
                ?: throw IllegalStateException("Porter manager package not found, cannot $label server")

            val intent = Intent(action).apply {
                setPackage(packageName)
                putExtra("auth", authKey)
                addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            }
            context.sendBroadcast(intent)
            AppLogger.i("Sent broadcast to $label Porter server to $packageName")
        } catch (e: Exception) {
            AppLogger.e("Failed to send broadcast to $label Porter server", e)
        }
    }

    /** Polls until the Porter binder responds or [timeout] elapses. */
    suspend fun waitForServer(timeout: Duration, pollInterval: Duration): Boolean {
        val startTime = TimeSource.Monotonic.markNow()
        while (startTime.elapsedNow() < timeout) {
            if (ShizukuConnectionManager.isAvailable()) return true
            delay(pollInterval)
        }
        AppLogger.w("Timed out waiting for Porter server after $timeout")
        return false
    }
}
