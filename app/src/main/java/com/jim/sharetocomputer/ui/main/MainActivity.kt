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
package com.jim.sharetocomputer.ui.main

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.IntentCompat
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.jim.sharetocomputer.ShareServerService
import com.jim.sharetocomputer.data.SharedItemsRepository
import com.jim.sharetocomputer.ext.isOnWifi
import com.jim.sharetocomputer.logging.MyLog
import com.jim.sharetocomputer.ui.hub.AboutScreen
import com.jim.sharetocomputer.ui.hub.HubScreen
import com.jim.sharetocomputer.ui.hub.SettingsScreen
import com.jim.sharetocomputer.ui.theme.ShareToComputerTheme
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {

    private val repository: SharedItemsRepository by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MyLog.i("onCreate")
        enableEdgeToEdge()

        if (savedInstanceState == null) {
            handleShareIntent(intent)
        }

        setContent {
            ShareToComputerTheme {
                val navController = rememberNavController()
                NavHost(
                    navController = navController,
                    startDestination = ROUTE_HUB
                ) {
                    composable(ROUTE_HUB) {
                        HubScreen(
                            onOpenSettings = {
                                navController.navigate(ROUTE_SETTINGS)
                            }
                        )
                    }
                    composable(ROUTE_SETTINGS) {
                        SettingsScreen(
                            onBack = { navController.popBackStack() },
                            onOpenAbout = {
                                navController.navigate(ROUTE_ABOUT)
                            }
                        )
                    }
                    composable(ROUTE_ABOUT) {
                        AboutScreen(
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
    }

    override fun onDestroy() {
        MyLog.i("onDestroy")
        super.onDestroy()
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action
        val type = intent.type
        var addedSomething = false

        when {
            action == Intent.ACTION_SEND && type?.startsWith("text") == true -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                if (!text.isNullOrBlank()) {
                    repository.addText(text)
                    addedSomething = true
                }
            }
            action == Intent.ACTION_SEND -> {
                val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                if (uri != null) {
                    repository.addFiles(listOf(uri))
                    addedSomething = true
                }
            }
            action == Intent.ACTION_SEND_MULTIPLE -> {
                val uris = IntentCompat.getParcelableArrayListExtra(
                    intent,
                    Intent.EXTRA_STREAM,
                    Uri::class.java
                )
                if (!uris.isNullOrEmpty()) {
                    repository.addFiles(uris)
                    addedSomething = true
                }
            }
            action != null && action != Intent.ACTION_MAIN -> {
                MyLog.w("Unknown action: $action|$type")
            }
        }

        if (addedSomething && !ShareServerService.isRunning.value && isOnWifi()) {
            ShareServerService.start(this)
        }
    }

    companion object {
        private const val ROUTE_HUB = "hub"
        private const val ROUTE_SETTINGS = "settings"
        private const val ROUTE_ABOUT = "about"
    }
}
