/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.integrations.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.kitsumed.shizucallrecorder.BuildConfig
import com.kitsumed.shizucallrecorder.IShellService
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.services.shell.ShellService
import com.kitsumed.shizucallrecorder.utils.AppLogger
import kotlinx.coroutines.suspendCancellableCoroutine
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuProvider
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Manages Shizuku permissions, user-service binding, and connection lifecycle for [ShellService].
 * Server broadcast and polling helpers live in [ShizukuServerControl].
 *
 * @param context Application context (not an Activity, to avoid leaks).
 * @param onBinderDied Callback invoked when the Shizuku server binder disconnects unexpectedly.
 */
class ShizukuConnectionManager(
    private val context: Context,
    private val onBinderDied: () -> Unit = {}
) {

    companion object {
        private const val PERMISSION_REQUEST_CODE = 204846

        /** Returns `true` if Shizuku is installed and its server binder is responding. */
        fun isAvailable(): Boolean {
            return try {
                Shizuku.pingBinder()
            } catch (e: Exception) {
                AppLogger.w("Shizuku unavailable: ${e.message}", e)
                false
            }
        }

        /**
         * Checks whether this app holds Shizuku permission.
         * Prefers the live Shizuku server state; falls back to Android's permission check when
         * [context] is supplied and the server is stopped (the fallback may be out-of-sync).
         */
        fun hasPermission(context: Context? = null): Boolean {
            return try {
                if (isAvailable()) {
                    Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
                } else {
                    if (context == null) {
                        AppLogger.v("Cannot check permission via Shizuku API. Context is null, skipping fallback check.")
                        return false
                    }
                    context.checkSelfPermission(ShizukuProvider.PERMISSION) == PackageManager.PERMISSION_GRANTED
                }
            } catch (e: Exception) {
                AppLogger.e("Error while checking Shizuku permission", e)
                false
            }
        }

        /** Checks whether the remote Shizuku shell process holds [permissionName]. */
        fun checkServerPermission(permissionName: String): Boolean {
            return try {
                if (!isAvailable()) {
                    AppLogger.v("Cannot check remote Shizuku server available permission. Server is not available.")
                    return false
                }
                when (val result = Shizuku.checkRemotePermission(permissionName)) {
                    PackageManager.PERMISSION_GRANTED -> {
                        AppLogger.d("Remote Shizuku server has permission: $permissionName")
                        true
                    }
                    PackageManager.PERMISSION_DENIED -> {
                        AppLogger.w("Remote Shizuku server does NOT have permission: $permissionName")
                        false
                    }
                    else -> {
                        AppLogger.v("Unexpected result from checkRemotePermission: $result for permission: $permissionName")
                        false
                    }
                }
            } catch (e: Exception) {
                AppLogger.e("Error while checking remote Shizuku server permission", e)
                false
            }
        }

        /** Prompts the user for Shizuku permission if it has not yet been granted. */
        fun requestPermission() {
            if (!hasPermission()) {
                Shizuku.requestPermission(PERMISSION_REQUEST_CODE)
            }
        }

        /** Resolves the Shizuku manager package name via its declared permission. */
        fun getPackageName(context: Context): String? = ShizukuServerControl.getPackageName(context)

        /** Sends a broadcast to start the Shizuku ADB server when it is not already running. */
        fun startServer(context: Context, authKey: String) = ShizukuServerControl.sendServerBroadcast(
            context = context,
            action = ShizukuServerControl.ACTION_START_SERVER,
            authKey = authKey,
            expectAvailable = false,
            label = "start"
        )

        /** Sends a broadcast to stop the Shizuku ADB server when it is currently running. */
        fun stopServer(context: Context, authKey: String) = ShizukuServerControl.sendServerBroadcast(
            context = context,
            action = ShizukuServerControl.ACTION_STOP_SERVER,
            authKey = authKey,
            expectAvailable = true,
            label = "stop"
        )

        /** Suspends until the Shizuku server responds or [timeout] elapses. */
        suspend fun waitForServer(
            timeout: Duration = 30.seconds,
            pollInterval: Duration = 250.milliseconds
        ): Boolean = ShizukuServerControl.waitForServer(timeout, pollInterval)
    }

    private val userServiceArgs: Shizuku.UserServiceArgs by lazy {
        val version = context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode.toInt()
        Shizuku.UserServiceArgs(ComponentName(context.packageName, ShellService::class.java.name))
            // daemon=false terminates ShellService when the app process dies.
            .daemon(false)
            .processNameSuffix("ElevatedShellService")
            .debuggable(BuildConfig.DEBUG)
            .version(version)
    }

    private var serviceConnection: ServiceConnection? = null

    /**
     * Binds [ShellService] via Shizuku and returns its [IShellService] proxy, requesting
     * Shizuku permission first when needed.
     *
     * @throws IllegalStateException if Shizuku is stopped or binding fails.
     * @throws SecurityException if the user denies Shizuku permission.
     */
    suspend fun getShellService(): IShellService = suspendCancellableCoroutine { continuation ->
        if (!isAvailable()) {
            continuation.resumeWithException(IllegalStateException("Shizuku is not running"))
            return@suspendCancellableCoroutine
        }

        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder?) {
                if (binder != null) {
                    val proxy = IShellService.Stub.asInterface(binder)
                    AppLogger.i("ShellService connected successfully")

                    val appPreferences = AppPreferences(context)
                    proxy.setLogCallback(AppLogger.callback, !appPreferences.isDebugEnabled())
                    AppLogger.d("ShellService log callback set, redaction mode: ${!appPreferences.isDebugEnabled()}")

                    if (continuation.isActive) continuation.resume(proxy)
                } else {
                    val e = IllegalStateException("Shizuku returned a binder that was null")
                    AppLogger.e("Service connected with null binder", e)
                    if (continuation.isActive) continuation.resumeWithException(e)
                }
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                AppLogger.d("ShellService disconnected prematurely")
                unbind()
                if (continuation.isActive) {
                    continuation.resumeWithException(IllegalStateException("Shizuku service disconnected prematurely"))
                } else {
                    onBinderDied()
                }
            }
        }

        serviceConnection = connection

        fun bindServiceInternal() {
            try {
                AppLogger.i("Binding ShellService...")
                Shizuku.bindUserService(userServiceArgs, connection)
            } catch (e: Exception) {
                AppLogger.e("Failed to bind service", e)
                if (continuation.isActive) continuation.resumeWithException(e)
            }
        }

        val permissionListener = object : Shizuku.OnRequestPermissionResultListener {
            override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                if (requestCode != PERMISSION_REQUEST_CODE) return
                Shizuku.removeRequestPermissionResultListener(this)
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    AppLogger.d("Permission granted, proceeding to bind")
                    bindServiceInternal()
                } else {
                    AppLogger.w("Shizuku permission denied, cannot continue with binding")
                    if (continuation.isActive) {
                        continuation.resumeWithException(SecurityException("Shizuku permission denied by user"))
                    }
                }
            }
        }

        if (hasPermission()) {
            bindServiceInternal()
        } else {
            AppLogger.w("Cannot bind yet, missing permission, requesting Shizuku permission...")
            Shizuku.addRequestPermissionResultListener(permissionListener)
            Shizuku.requestPermission(PERMISSION_REQUEST_CODE)
        }

        continuation.invokeOnCancellation {
            Shizuku.removeRequestPermissionResultListener(permissionListener)
        }
    }

    /** Unbinds [ShellService] if currently bound and clears cached connection state. */
    fun unbind() {
        val serviceConn = serviceConnection
        if (serviceConn != null) {
            try {
                if (isAvailable()) {
                    Shizuku.unbindUserService(userServiceArgs, serviceConn, false)
                    AppLogger.i("ShellService was unbound")
                } else {
                    AppLogger.d("ShellService binder is not available for a unbind. It has already been killed by the Shizuku Server. No issues here.")
                }
            } catch (e: Exception) {
                AppLogger.e("Unexpected error occurred while trying to unbind ShellService", e)
            }
        }
        serviceConnection = null
    }
}
