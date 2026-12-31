/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Porter!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.integrations.shizuku

import android.content.ComponentName
import android.content.Context
import com.kitsumed.shizucallrecorder.BuildConfig
import com.kitsumed.shizucallrecorder.IShellService
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.services.shell.ShellService
import com.kitsumed.shizucallrecorder.utils.AppLogger
import eu.darken.porter.sdk.PermissionState
import eu.darken.porter.sdk.Porter
import eu.darken.porter.sdk.PorterConnection
import eu.darken.porter.sdk.PorterConnectionState
import eu.darken.porter.sdk.UserServiceArgs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Manages pure Porter SDK permissions, user-service binding, and lifecycle for [ShellService].
 * Keeps the class name stable so existing callers require zero churn while completely removing
 * legacy `dev.rikka.shizuku` dependencies.
 */
class ShizukuConnectionManager(
    private val context: Context,
    private val onBinderDied: () -> Unit = {},
) {
    companion object {
        private val controlScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** Returns `true` if a live Porter server binder is currently connected. */
        fun isAvailable(): Boolean = runCatching {
            val conn = Porter.connection.value
            conn != null && Porter.state.value !is PorterConnectionState.Disconnected
        }.getOrElse { e ->
            AppLogger.w("Porter unavailable: ${e.message}", e)
            false
        }

        /** Checks whether this app holds Porter permission. */
        fun hasPermission(context: Context? = null): Boolean {
            val conn = Porter.connection.value ?: return false
            val perm = conn.permission.value
            if (perm is PermissionState.Granted) return true
            // Trigger an async refresh so UI observing Porter.state / permission updates immediately.
            controlScope.launch {
                runCatching { conn.checkPermission() }
            }
            return false
        }

        /** Checks whether the connected Porter shell process runs with privileged UID (root or shell). */
        fun checkServerPermission(permissionName: String): Boolean {
            val conn = Porter.connection.value ?: return false
            if (!isAvailable()) return false
            // Root (uid 0) and ADB shell (uid 2000) both carry shell recording capabilities;
            // detailed runtime checks happen when capture starts.
            val uid = runCatching { conn.uid }.getOrDefault(-1)
            val granted = uid == 0 || uid == 2000
            AppLogger.d("Porter checkServerPermission($permissionName): uid=$uid -> $granted")
            return granted
        }

        /** Requests Porter permission asynchronously when a connection is active. */
        fun requestPermission() {
            val conn = Porter.connection.value ?: return
            if (conn.permission.value is PermissionState.Granted) return
            controlScope.launch {
                runCatching { conn.requestPermission() }
                    .onFailure { AppLogger.e("Porter requestPermission failed", it) }
            }
        }

        /** Resolves the installed/connected Porter manager package name. */
        fun getPackageName(context: Context): String? = ShizukuServerControl.getPackageName(context)

        /** Sends a broadcast to start the Porter server when it is not already running. */
        fun startServer(context: Context, authKey: String) = ShizukuServerControl.sendServerBroadcast(
            context = context,
            action = ShizukuServerControl.ACTION_START_SERVER,
            authKey = authKey,
            expectAvailable = false,
            label = "start",
        )

        /** Sends a broadcast to stop the Porter server when it is currently running. */
        fun stopServer(context: Context, authKey: String) = ShizukuServerControl.sendServerBroadcast(
            context = context,
            action = ShizukuServerControl.ACTION_STOP_SERVER,
            authKey = authKey,
            expectAvailable = true,
            label = "stop",
        )

        /** Suspends until the Porter server responds or [timeout] elapses. */
        suspend fun waitForServer(
            timeout: Duration = 30.seconds,
            pollInterval: Duration = 250.milliseconds,
        ): Boolean = ShizukuServerControl.waitForServer(timeout, pollInterval)
    }

    private val userServiceArgs: UserServiceArgs by lazy {
        val version = context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode.toInt()
        UserServiceArgs(
            componentName = ComponentName(context.packageName, ShellService::class.java.name),
            processNameSuffix = "ElevatedShellService",
            tag = "shizucallrecorder-shell",
            version = version,
            debuggable = BuildConfig.DEBUG,
            daemon = false,
        )
    }

    private var activeConnection: PorterConnection? = null
    private var monitorJob: Job? = null

    /**
     * Binds [ShellService] via Porter `userService(...)` and returns its [IShellService] proxy,
     * requesting Porter permission first when needed.
     */
    suspend fun getShellService(): IShellService {
        val conn = Porter.connection.value
            ?: throw IllegalStateException("Porter is not running")

        val perm = conn.checkPermission()
        if (perm !is PermissionState.Granted) {
            AppLogger.w("Missing Porter permission, requesting...")
            val granted = conn.requestPermission()
            if (granted !is PermissionState.Granted) {
                throw SecurityException("Porter permission denied by user")
            }
        }

        AppLogger.i("Binding ShellService via Porter UserService...")
        activeConnection = conn
        val binder = conn.userService(userServiceArgs).firstOrNull()
            ?: throw IllegalStateException("Porter returned a null binder for ShellService")

        val proxy = IShellService.Stub.asInterface(binder)
        val appPreferences = AppPreferences(context)
        proxy.setLogCallback(AppLogger.callback, !appPreferences.isDebugEnabled())
        AppLogger.i("ShellService connected successfully via Porter")

        monitorJob?.cancel()
        monitorJob = controlScope.launch {
            Porter.state.collect { state ->
                if (state is PorterConnectionState.Disconnected) {
                    AppLogger.d("Porter disconnected; notifying ShellService listener")
                    activeConnection = null
                    onBinderDied()
                }
            }
        }
        return proxy
    }

    /** Stops the bound Porter UserService if currently active. */
    fun unbind() {
        monitorJob?.cancel()
        monitorJob = null
        val conn = activeConnection
        activeConnection = null
        if (conn != null) {
            runBlocking(Dispatchers.IO) {
                runCatching {
                    conn.stopUserService(userServiceArgs)
                    AppLogger.i("ShellService unbound via Porter")
                }.onFailure { e ->
                    AppLogger.e("Unexpected error while stopping Porter ShellService", e)
                }
            }
        }
    }
}
