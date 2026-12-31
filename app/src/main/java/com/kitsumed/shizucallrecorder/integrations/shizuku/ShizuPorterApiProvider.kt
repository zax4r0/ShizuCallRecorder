/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Porter!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.integrations.shizuku

import android.annotation.SuppressLint
import android.os.Bundle
import eu.darken.porter.sdk.Porter
import eu.darken.porter.sdk.PorterApiProvider
import eu.darken.porter.sdk.PorterConnectionState

/**
 * Extends [PorterApiProvider] so ShizuCallRecorder connects natively on the Porter wire
 * to both official upstream Porter (`eu.darken.porter`) and custom-packaged builds
 * (such as `eu.zax4r0.porter`).
 */
class ShizuPorterApiProvider : PorterApiProvider() {

    @SuppressLint("RestrictedApi")
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val result = super.call(method, arg, extras)
        if (method == METHOD_SEND_BINDER &&
            Porter.state.value is PorterConnectionState.Disconnected
        ) {
            val ctx = context
            val binder = extras?.getBinder(EXTRA_BINDER)
            if (ctx != null && binder != null) {
                Porter.onBinderReceived(binder, ctx.packageName)
            }
        }
        return result
    }

    companion object {
        private const val METHOD_SEND_BINDER = "sendBinder"
        private const val EXTRA_BINDER = "eu.darken.porter.server.extra.BINDER"
    }
}
