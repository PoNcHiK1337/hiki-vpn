package com.hiki.vpn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hiki.vpn.engine.VpnState

@Composable
fun DashboardScreen(
    state: VpnState,
    baselineIp: String?,
    tunnelIp: String?,
    ipCheckDone: Boolean,
    profileText: String,
    profileMessage: String?,
    profilePath: String,
    onProfileTextChange: (String) -> Unit,
    onSaveProfile: () -> Unit,
    onCheckConfig: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
) {
    var showProfile by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "HIKI VPN",
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = "этап 0 · проверка движка sing-box",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(32.dp))

        StatusBadge(state)

        Spacer(Modifier.height(28.dp))

        ConnectButton(state = state, onConnect = onConnect, onDisconnect = onDisconnect)

        Spacer(Modifier.height(28.dp))

        IpCard(baselineIp = baselineIp, tunnelIp = tunnelIp, state = state, ipCheckDone = ipCheckDone)

        if (state is VpnState.Error) {
            Spacer(Modifier.height(16.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0x33FF6B6B)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = state.message,
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }

        Spacer(Modifier.height(24.dp))

        OutlinedButton(onClick = { showProfile = !showProfile }, modifier = Modifier.fillMaxWidth()) {
            Text(if (showProfile) "Скрыть профиль" else "Тестовый профиль (VLESS)")
        }

        if (showProfile) {
            Spacer(Modifier.height(12.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        text = "Файл: $profilePath",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = FontFamily.Monospace,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = profileText,
                        onValueChange = onProfileTextChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                        label = { Text("JSON профиля") },
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onSaveProfile, modifier = Modifier.weight(1f)) {
                            Text("Сохранить")
                        }
                        OutlinedButton(onClick = onCheckConfig, modifier = Modifier.weight(1f)) {
                            Text("checkConfig")
                        }
                    }
                    if (profileMessage != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = profileMessage,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(32.dp))
        Text(
            text = "Движок: sing-box 1.14.9 · libbox.aar (arm64-v8a)\nGPL-3.0 · HIKI VPN",
            fontSize = 10.sp,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StatusBadge(state: VpnState) {
    val (text, color) = when (state) {
        is VpnState.Idle -> "Отключено" to MaterialTheme.colorScheme.onSurfaceVariant
        is VpnState.Connecting -> "Подключение…" to Color(0xFFFFC857)
        is VpnState.Connected -> "Подключено" to Color(0xFF4CD97B)
        is VpnState.Error -> "Ошибка" to MaterialTheme.colorScheme.error
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(Modifier.width(8.dp))
        Text(text = text, fontSize = 14.sp, color = color, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ConnectButton(state: VpnState, onConnect: () -> Unit, onDisconnect: () -> Unit) {
    val connected = state is VpnState.Connected
    val connecting = state is VpnState.Connecting
    val background = when {
        connecting -> MaterialTheme.colorScheme.surfaceVariant
        connected -> Color(0xFF1E4FA8)
        else -> MaterialTheme.colorScheme.primary
    }
    Box(
        modifier = Modifier
            .size(168.dp)
            .clip(CircleShape)
            .background(background)
            .clickable(enabled = !connecting) {
                if (connected) onDisconnect() else onConnect()
            },
        contentAlignment = Alignment.Center,
    ) {
        if (connecting) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 3.dp)
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (connected) "ОТКЛЮЧИТЬ" else "ПОДКЛЮЧИТЬ",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                )
                if (connected) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "VPN активен",
                        color = Color(0xCCFFFFFF),
                        fontSize = 11.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun IpCard(baselineIp: String?, tunnelIp: String?, state: VpnState, ipCheckDone: Boolean) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            IpRow("IP без VPN", baselineIp ?: "…")
            val tunnelValue = when {
                state !is VpnState.Connected -> "—"
                tunnelIp != null -> tunnelIp
                ipCheckDone -> "не удалось проверить"
                else -> "проверка…"
            }
            IpRow("IP через туннель", tunnelValue)
        }
    }
}

@Composable
private fun IpRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
