/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.services.recording

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.content.IntentCompat
import androidx.documentfile.provider.DocumentFile
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.data.call.EnrichedCallData
import com.kitsumed.shizucallrecorder.integrations.shizuku.ShizukuConnectionManager
import com.kitsumed.shizucallrecorder.utils.AppLogger
import dev.zax4r0.suite.ipc.SuiteBroadcaster

/**
 * Stateless lifecycle helpers extracted from [RecordingForegroundService] to keep the service
 * class focused on command orchestration and state transitions.
 */
internal object RecordingServiceLifecycleHelper {

    /**
     * Reads [EnrichedCallData] from [intent] if present, otherwise returns [fallback].
     */
    fun extractCallMetadata(intent: Intent?, fallback: EnrichedCallData?): EnrichedCallData? {
        if (intent == null) return fallback
        return IntentCompat.getParcelableExtra(
            intent,
            EnrichedCallData.EXTRA_METADATA,
            EnrichedCallData::class.java
        ) ?: fallback
    }

    /**
     * Calls [Service.startForeground] with the platform-appropriate foreground service type.
     *
     * API 34+ uses `SPECIAL_USE` because `DATA_SYNC` becomes quota-limited to 6 hours on API 35+.
     * API 31-33 uses `DATA_SYNC` where `SPECIAL_USE` does not exist yet.
     */
    fun startForegroundWithType(service: Service, notification: Notification) {
        val serviceType = if (Build.VERSION.SDK_INT >= 34) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        }
        service.startForeground(
            RecordingNotificationHelper.SERVICE_NOTIFICATION_ID,
            notification,
            serviceType
        )
    }

    /**
     * Starts the Shizuku server when auto-management is enabled.
     * Invokes [onMissingAuthKey] if auto-management is enabled without an auth key.
     */
    fun tryStartShizukuServer(
        context: Context,
        preferences: AppPreferences,
        notificationHelper: RecordingNotificationHelper,
        onMissingAuthKey: () -> Unit
    ) {
        if (!preferences.isShizukuAutoManageEnabled()) return

        val authKey = preferences.getShizukuAuthKey()
        if (authKey.isNotBlank()) {
            ShizukuConnectionManager.startServer(context, authKey)
        } else {
            val message = context.getString(R.string.recording_shizuku_auth_key_missing)
            notificationHelper.showErrorNotification(message)
            notificationHelper.showToast(message)
            onMissingAuthKey()
        }
    }

    /**
     * Stops the Shizuku server if auto-management is enabled and keep-alive is disabled.
     */
    fun stopShizukuServerIfNeeded(context: Context, preferences: AppPreferences) {
        if (preferences.isShizukuAutoManageEnabled() && !preferences.isShizukuKeepAliveEnabled()) {
            ShizukuConnectionManager.stopServer(context, preferences.getShizukuAuthKey())
        }
    }

    /**
     * Shows the post-recording file-actions notification when enabled and the output file is non-empty.
     */
    fun maybeShowPostRecordingNotification(
        context: Context,
        preferences: AppPreferences,
        notificationHelper: RecordingNotificationHelper,
        session: RecordingSession
    ) {
        val fileUri = session.currentRecordingUri ?: return
        val docFile = DocumentFile.fromSingleUri(context, fileUri)
        if (docFile != null && docFile.exists() && docFile.length() > 0) {
            SuiteBroadcaster.emitRecordingFinished(context, fileUri.toString())
            if (preferences.isPostRecordingFileActionsNotificationEnabled()) {
                AppLogger.d("Showing post-recording notification for user actions.")
                notificationHelper.showPostCallNotification(fileUri, session.initializationMetadata)
            }
        }
    }
}
