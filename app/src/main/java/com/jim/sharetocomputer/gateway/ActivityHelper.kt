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

package com.jim.sharetocomputer.gateway

import android.app.Instrumentation
import android.content.Intent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.FragmentActivity
import com.google.zxing.integration.android.IntentIntegrator
import com.jim.sharetocomputer.AllOpen
import com.jim.sharetocomputer.coroutines.TestableDispatchers
import com.jim.sharetocomputer.logging.MyLog
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.UUID
import kotlin.coroutines.resume

@AllOpen
class ActivityHelper {

    @OptIn(DelicateCoroutinesApi::class)
    suspend fun startActivityForResult(
        activity: FragmentActivity,
        intent: Intent
    ): Instrumentation.ActivityResult? {
        if (activity.isFinishing) {
            return null
        }
        val key = "activity_helper_${UUID.randomUUID()}"
        return suspendCancellableCoroutine { cont ->
            var launcher: ActivityResultLauncher<Intent>? = null
            GlobalScope.launch(TestableDispatchers.Main) {
                launcher = activity.activityResultRegistry.register(
                    key,
                    ActivityResultContracts.StartActivityForResult()
                ) { activityResult ->
                    MyLog.i("onActivityResult ${activityResult.resultCode}|${activityResult.data?.extras?.keySet()}")
                    launcher?.unregister()
                    if (cont.isActive) {
                        cont.resume(
                            Instrumentation.ActivityResult(
                                activityResult.resultCode,
                                activityResult.data
                            )
                        )
                    }
                }
                launcher?.launch(intent)
            }
            cont.invokeOnCancellation {
                launcher?.unregister()
            }
        }
    }

    @Suppress("DEPRECATION")
    suspend fun startQrCodeScan(activity: FragmentActivity): Instrumentation.ActivityResult? {
        if (activity.isFinishing) {
            return null
        }
        val intent = IntentIntegrator(activity).createScanIntent()
        return startActivityForResult(activity, intent)
    }

}
