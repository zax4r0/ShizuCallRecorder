/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.services.recording

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.kitsumed.shizucallrecorder.IShellService
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.data.call.EnrichedCallData
import com.kitsumed.shizucallrecorder.data.recording.RecordingFailure
import com.kitsumed.shizucallrecorder.integrations.shizuku.ShizukuConnectionManager
import com.kitsumed.shizucallrecorder.utils.AppLogger
import dev.zax4r0.suite.ipc.SuiteBroadcaster
import dev.zax4r0.suite.ipc.SuiteContract
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/**
 * Long-running foreground service managing call-recording session orchestration and notifications.
 * Stateless foreground/Shizuku/post-recording helpers live in [RecordingServiceLifecycleHelper].
 */
class RecordingForegroundService : Service() {
    companion object {
        /** Initializes the service and immediately starts a new recording session. */
        const val ACTION_START_RECORDING = "com.kitsumed.shizucallrecorder.START_RECORDING"

        /** Initializes and prepares the recording session in standby mode. */
        const val ACTION_STANDBY = "com.kitsumed.shizucallrecorder.STANDBY"

        /** Stops the current recording session and stops the service. */
        const val ACTION_STOP_RECORDING = "com.kitsumed.shizucallrecorder.STOP_RECORDING"

        /** Pauses the active recording session. */
        const val ACTION_PAUSE_RECORDING = "com.kitsumed.shizucallrecorder.PAUSE_RECORDING"

        /** Resumes the paused recording session. */
        const val ACTION_RESUME_RECORDING = "com.kitsumed.shizucallrecorder.RESUME_RECORDING"

        /** Sent by the standby notification's "Record" action button. */
        const val ACTION_MANUAL_START = "com.kitsumed.shizucallrecorder.MANUAL_START_RECORDING"

        /** Sent when the user dismisses the ongoing foreground notification on Android 14+. */
        const val ACTION_NOTIFICATION_DISMISSED = "com.kitsumed.shizucallrecorder.SERVICE_NOTIFICATION_DISMISSED"

        private const val SUITE_HOLD_ID = "active-call"
    }

    private lateinit var shizukuManager: ShizukuConnectionManager
    private lateinit var appPreferences: AppPreferences
    private lateinit var recordingPlanResolver: RecordingPlanResolver
    private lateinit var notificationHelper: RecordingNotificationHelper
    private lateinit var overlayController: RecordingOverlayController

    private var shellService: IShellService? = null
    private var holdRenewJob: Job? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _serviceState = MutableStateFlow<RecordingServiceState>(RecordingServiceState.Standby(null))

    /** Read-only current state of the recording service. */
    val serviceState = _serviceState.asStateFlow()

    override fun onCreate() {
        super.onCreate()
        notificationHelper = RecordingNotificationHelper(this).also { it.createNotificationChannels() }
        overlayController = RecordingOverlayController(this)
        appPreferences = AppPreferences(this)
        recordingPlanResolver = RecordingPlanResolver(this)

        // Dispatchers.Main.immediate guarantees the initial oldState is captured on launch.
        serviceScope.launch(Dispatchers.Main.immediate) {
            var oldState: RecordingServiceState = _serviceState.value
            _serviceState.collect { newState ->
                if (oldState != newState) {
                    updateNotification()
                    notificationHelper.handleStateChangeToasts(oldState, newState)
                    overlayController.showOverlay(newState)
                    oldState = newState
                }
            }
        }

        shizukuManager = ShizukuConnectionManager(this) {
            AppLogger.w("Received callback from ShizukuConnectionManager: Shizuku disconnected unexpectedly. Stopping recording service...")
            if (_serviceState.value.isRecordingActive) {
                notificationHelper.showErrorNotification(getString(R.string.recording_error_shizuku_disconnected_unexpectedly))
                stopRecordingSessionAndService()
            }
        }

        AppLogger.d("RecordingForegroundService initialized")
    }

    // Command-only service; all interactions arrive via startService intents.
    override fun onBind(intent: Intent?): IBinder? = null

    /**
     * Entry point for intent-based commands. Returns [Service.START_NOT_STICKY] so Android never
     * auto-restarts recording outside an explicit call event.
     */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val state = _serviceState.value
        val currentMeta = RecordingServiceLifecycleHelper.extractCallMetadata(intent, state.metadata)

        // Post foreground notification immediately so slow Shizuku startup cannot trigger an FGS timeout kill.
        updateNotification()

        when (action) {
            ACTION_START_RECORDING, ACTION_MANUAL_START -> handleStartCommand(state, currentMeta)
            ACTION_STANDBY -> handleStandbyCommand(currentMeta)
            ACTION_PAUSE_RECORDING -> _serviceState.update { current ->
                if (current is RecordingServiceState.Active) {
                    current.session.pause()
                    current.copy(isPaused = true)
                } else current
            }
            ACTION_RESUME_RECORDING -> _serviceState.update { current ->
                if (current is RecordingServiceState.Active) {
                    current.session.resume()
                    current.copy(isPaused = false)
                } else current
            }
            ACTION_STOP_RECORDING -> stopRecordingSessionAndService()
            ACTION_NOTIFICATION_DISMISSED -> {
                AppLogger.d("Ongoing foreground service notification dismissed by user (Android 14+), reposting.")
                updateNotification()
            }
        }
        return START_NOT_STICKY
    }

    private fun handleStartCommand(state: RecordingServiceState, currentMeta: EnrichedCallData?) {
        if (state.isRecordingActive) {
            AppLogger.w("Start request ignored. A session is already on-going.")
            return
        }
        if (currentMeta == null) {
            AppLogger.e("Start request received without metadata. Cannot start recording session.")
            notificationHelper.showErrorNotification(getString(R.string.recording_unexpected_error))
            stopRecordingSessionAndService()
            return
        }

        _serviceState.update { RecordingServiceState.Starting(currentMeta) }
        tryStartShizukuServer()

        serviceScope.launch {
            try {
                ShizukuConnectionManager.waitForServer()
                val service = shizukuManager.getShellService()
                shellService = service
                startNewRecordingSession(service, currentMeta)
            } catch (e: SecurityException) {
                AppLogger.e("Shizuku permission was denied / not granted", e)
                notificationHelper.showErrorNotification(getString(R.string.recording_shizuku_permission_denied))
                stopRecordingSessionAndService()
            } catch (e: Exception) {
                // Re-throw CancellationException so teardown cancellations don't surface as false error alerts.
                if (e is CancellationException) throw e
                AppLogger.e("Failed to perform ShellService binding with Shizuku. Ensure it is running, else look at error related to failed binding.", e)
                notificationHelper.showErrorNotification(getString(R.string.recording_shizuku_not_started) + "\nLocalized: " + e.localizedMessage)
                stopRecordingSessionAndService()
            } finally {
                _serviceState.update { current ->
                    if (current is RecordingServiceState.Starting) RecordingServiceState.Standby(currentMeta) else current
                }
            }
        }
    }

    private fun handleStandbyCommand(currentMeta: EnrichedCallData?) {
        _serviceState.update { RecordingServiceState.Standby(currentMeta) }
        serviceScope.launch {
            // Start Shizuku early at standby when allowed so it is ready before the user taps Record.
            if (!appPreferences.isShizukuStartOnRecordEnabled()) {
                tryStartShizukuServer()
            }
            AppLogger.i("Entered standby for ${currentMeta?.direction} call")
        }
    }

    private fun tryStartShizukuServer() {
        RecordingServiceLifecycleHelper.tryStartShizukuServer(
            context = this,
            preferences = appPreferences,
            notificationHelper = notificationHelper,
            onMissingAuthKey = ::stopRecordingSessionAndService
        )
    }

    override fun onDestroy() {
        AppLogger.v("RecordingForegroundService is destroying... Ensuring cleanup...")
        releaseSuiteHold()
        serviceScope.cancel()
        overlayController.hideOverlay()
        stopRecordingSessionAndService()
        shizukuManager.unbind()
        RecordingServiceLifecycleHelper.stopShizukuServerIfNeeded(this, appPreferences)
        super.onDestroy()
    }

    private fun startNewRecordingSession(service: IShellService, metadata: EnrichedCallData) {
        if (_serviceState.value.isRecordingActive) {
            AppLogger.w("startNewRecordingSession() called while a session is already active – ignoring")
            return
        }

        val plan = recordingPlanResolver.resolve(metadata)
        AppLogger.i("Resolved final recording plan: $plan")

        val activeSession = try {
            RecordingSession(
                context = this,
                remoteService = service,
                initializationMetadata = metadata,
                plan = plan,
                listener = object : RecordingSession.SessionListener {
                    override fun onSessionFailed(failure: RecordingFailure) {
                        val userFriendlyMessage = getString(failure.descriptionResId)
                        AppLogger.w("Recording session was notified of a failure with error: $failure. Showing user-friendly message: $userFriendlyMessage")
                        notificationHelper.showErrorNotification(userFriendlyMessage)
                        stopRecordingSessionAndService()
                    }
                }
            )
        } catch (e: RecordingSession.InitializationException) {
            AppLogger.e(e.message ?: "Empty Message.", "Remote recording engine reported: $e")
            notificationHelper.showErrorNotification(e.userFriendlyMessage)
            stopRecordingSessionAndService()
            return
        }

        _serviceState.update {
            RecordingServiceState.Active(session = activeSession, isPaused = false, metadata = metadata)
        }
        acquireSuiteHold()
        AppLogger.i("The recording session has been started successfully. Service state updated to Active.")
    }

    private fun acquireSuiteHold() {
        SuiteBroadcaster.acquireHold(
            context = this,
            holdId = SUITE_HOLD_ID,
            flags = SuiteContract.HoldFlags.CALL_RECORDING,
            reason = "Call recording active"
        )
        holdRenewJob?.cancel()
        holdRenewJob = serviceScope.launch {
            while (isActive) {
                delay(SuiteContract.RECOMMENDED_RENEW_INTERVAL_MS)
                SuiteBroadcaster.acquireHold(
                    context = this@RecordingForegroundService,
                    holdId = SUITE_HOLD_ID,
                    flags = SuiteContract.HoldFlags.CALL_RECORDING,
                    reason = "Call recording active"
                )
            }
        }
    }

    private fun releaseSuiteHold() {
        holdRenewJob?.cancel()
        holdRenewJob = null
        SuiteBroadcaster.releaseHold(this, holdId = SUITE_HOLD_ID)
    }

    private fun stopRecordingSessionAndService() {
        releaseSuiteHold()
        val activeSession = (_serviceState.value as? RecordingServiceState.Active)?.session
        if (activeSession == null) {
            AppLogger.d("No active session, exiting standby state, removing foreground notification and stopping service.")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        AppLogger.i("Stopping active recording session, removing foreground notification and stopping service...")
        activeSession.release()
        RecordingServiceLifecycleHelper.maybeShowPostRecordingNotification(
            context = applicationContext,
            preferences = appPreferences,
            notificationHelper = notificationHelper,
            session = activeSession
        )

        _serviceState.update { RecordingServiceState.Standby(null) }
        AppLogger.i("Recording session stopped and resources released. Stopping foreground service.")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun updateNotification() {
        val notification = notificationHelper.getServiceNotification(_serviceState.value)
        RecordingServiceLifecycleHelper.startForegroundWithType(this, notification)
    }
}
