package com.hiki.vpn

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hiki.vpn.data.TestProfile
import com.hiki.vpn.di.AppContainer
import com.hiki.vpn.engine.EngineConfig
import com.hiki.vpn.engine.EngineStatus
import com.hiki.vpn.engine.IpChecker
import com.hiki.vpn.engine.LibboxRuntime
import com.hiki.vpn.engine.VpnState
import com.hiki.vpn.service.HikiVpnService
import com.hiki.vpn.ui.DashboardScreen
import com.hiki.vpn.ui.theme.HikiTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            HikiTheme {
                val state by EngineStatus.state.collectAsStateWithLifecycle()
                val baselineIp by EngineStatus.baselineIp.collectAsStateWithLifecycle()
                val tunnelIp by EngineStatus.tunnelIp.collectAsStateWithLifecycle()
                val ipCheckDone by EngineStatus.ipCheckDone.collectAsStateWithLifecycle()

                val store = AppContainer.profileStore
                var profileText by remember { mutableStateOf(store.rawText()) }
                var profileMessage by remember { mutableStateOf<String?>(null) }
                val scope = rememberCoroutineScope()

                val vpnPermissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.StartActivityForResult(),
                ) { result ->
                    if (result.resultCode == Activity.RESULT_OK) {
                        startVpnService(HikiVpnService.ACTION_CONNECT)
                    } else {
                        profileMessage = "Пользователь не выдал разрешение VPN"
                    }
                }

                val notificationPermissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission(),
                ) { }

                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                        PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    }
                }

                LaunchedEffect(Unit) {
                    if (EngineStatus.baselineIp.value == null && EngineStatus.state.value is VpnState.Idle) {
                        runCatching { IpChecker.fetch() }
                            .onSuccess { EngineStatus.setBaselineIp(it) }
                            .onFailure { EngineStatus.log("IP до VPN: ${it.message}") }
                    }
                }

                DashboardScreen(
                    state = state,
                    baselineIp = baselineIp,
                    tunnelIp = tunnelIp,
                    ipCheckDone = ipCheckDone,
                    profileText = profileText,
                    profileMessage = profileMessage,
                    profilePath = store.profileFile.absolutePath,
                    onProfileTextChange = { profileText = it },
                    onSaveProfile = {
                        val result = store.saveRaw(profileText)
                        profileMessage = result.fold(
                            onSuccess = { "Профиль сохранён: ${store.profileFile.absolutePath}" },
                            onFailure = { "Ошибка JSON: ${it.message}" },
                        )
                    },
                    onCheckConfig = {
                        scope.launch {
                            profileMessage = withContext(Dispatchers.IO) {
                                runCatching {
                                    val profile = TestProfile.fromJson(profileText)
                                    val json = EngineConfig.build(profile)
                                    LibboxRuntime.checkConfig(json)
                                    "checkConfig: OK (${json.length} байт)"
                                }.getOrElse { "checkConfig: ошибка — ${it.message}" }
                            }
                        }
                    },
                    onConnect = {
                        val prepareIntent = VpnService.prepare(this@MainActivity)
                        if (prepareIntent != null) {
                            vpnPermissionLauncher.launch(prepareIntent)
                        } else {
                            startVpnService(HikiVpnService.ACTION_CONNECT)
                        }
                    },
                    onDisconnect = {
                        startService(
                            Intent(this@MainActivity, HikiVpnService::class.java)
                                .setAction(HikiVpnService.ACTION_DISCONNECT),
                        )
                    },
                )
            }
        }
    }

    private fun startVpnService(action: String) {
        val intent = Intent(this, HikiVpnService::class.java).setAction(action)
        ContextCompat.startForegroundService(this, intent)
    }
}
