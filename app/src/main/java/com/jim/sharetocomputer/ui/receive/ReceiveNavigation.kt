/*
 *     This file is part of Share To Computer  Copyright (C) 2019  Jimmy <https://github.com/jimmod/ShareToComputer>.
 *
 *     Share To Computer is free software: you can redistribute it and/or modify
 *     it under the terms of the GNU General Public License as published by
 *     the Free Software Foundation, either version 3 of the License, or
 *     (at your option) any later version.
 *
 *     Share To Computer is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *     GNU General Public License for more details.
 *
 *     You should have received a copy of the GNU General Public License
 *     along with Share To Computer.  If not, see <https://www.gnu.org/licenses/>.
 *
 */

package com.jim.sharetocomputer.ui.receive

import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.google.gson.Gson
import com.google.gson.JsonSyntaxException
import com.google.zxing.integration.android.IntentIntegrator
import com.google.zxing.integration.android.IntentResult
import com.jim.sharetocomputer.AllOpen
import com.jim.sharetocomputer.Application
import com.jim.sharetocomputer.QrCodeInfo
import com.jim.sharetocomputer.R
import com.jim.sharetocomputer.WebUploadService
import com.jim.sharetocomputer.coroutines.TestableDispatchers
import com.jim.sharetocomputer.gateway.ActivityHelper
import com.jim.sharetocomputer.logging.MyLog
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent

@AllOpen
class ReceiveNavigation(val fragment: Fragment, val activityHelper: ActivityHelper) : KoinComponent {

    @OptIn(DelicateCoroutinesApi::class)
    @Suppress("DEPRECATION")
    suspend fun openScanQrCode(): QrCodeInfo? {
        val activity = fragment.activity ?: return null
        val result = activityHelper.startQrCodeScan(activity) ?: return null
        val resultQrCode: IntentResult? = IntentIntegrator.parseActivityResult(
            IntentIntegrator.REQUEST_CODE,
            result.resultCode,
            result.resultData
        )
        val contents = resultQrCode?.contents ?: return null
        val parsed = parseQrCodeContent(contents)
        if (parsed == null) {
            GlobalScope.launch(TestableDispatchers.Main) {
                Toast.makeText(
                    activity,
                    R.string.warning_unknown_qrcode,
                    Toast.LENGTH_LONG
                ).show()
            }
        }
        return parsed
    }

    internal fun parseQrCodeContent(contents: String): QrCodeInfo? {
        val trimmed = contents.trim()
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return QrCodeInfo(Application.QR_CODE_VERSION, trimmed)
        }
        return try {
            val info = Gson().fromJson(trimmed, QrCodeInfo::class.java)
            if (info?.url.isNullOrBlank()) null else info
        } catch (e: JsonSyntaxException) {
            MyLog.w("Error on parsing QR Code result", e)
            null
        }
    }

    fun startWebUploadService() {
        fragment.context?.run {
            val intent = Intent(this, WebUploadService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                this.startForegroundService(intent)
            } else {
                this.startService(intent)
            }
        }
    }

    fun stopWebUploadService() {
        fragment.context?.run {
            val intent = Intent(this, WebUploadService::class.java)
            stopService(intent)
        }
    }

}