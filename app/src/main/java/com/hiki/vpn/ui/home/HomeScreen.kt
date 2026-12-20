package com.hiki.vpn.ui.home

import android.app.Activity
import android.net.VpnService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hiki.vpn.domain.model.ConnectionState
import com.hiki.vpn.domain.model.ServerProfile
import com.hiki.vpn.domain.model.TrafficSnapshot
import com.hiki.vpn.ui.components.HikiCard
import com.hiki.vpn.ui.components.HikiCenteredColumn
import com.hiki.vpn.ui.components.HikiTopBar
import com.hiki.vpn.ui.components.MessageBanner
import com.hiki.vpn.ui.components.ProtocolBadge
import com.hiki.vpn.ui.components.SectionLabel
import com.hiki.vpn.ui.components.StatusDot
import com.hiki.vpn.ui.theme.HikiAmber
import com.hiki.vpn.ui.theme.HikiCyan
import com.hiki.vpn.ui.theme.HikiGreen
import com.hiki.vpn.ui.theme.HikiRed
import com.hiki.vpn.ui.util.formatBytes
import com.hiki.vpn.ui.util.formatSpeed

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenServers: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var permissionError by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            permissionError = null
            viewModel.connect()
        } else {
            permissionError = "Разрешение VPN не выдано — подключение невозможно"
        }
    }

    val requestConnect: () -> Unit = {
        val prepareIntent = VpnService.prepare(context)
        if (prepareIntent != null) {
            permissionLauncher.launch(prepareIntent)
        } else {
            viewModel.connect()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        HikiTopBar(
            title = "HIKI VPN",
            subtitle = "этап 1 · архитектурный каркас",
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            HikiCenteredColumn {
                Spacer(Modifier.height(8.dp))

                ConnectionHero(
                    state = state.connectionState,
                    activeServer = state.activeServer,
                    onConnect = requestConnect,
                    onDisconnect = viewModel::disconnect,
                )

                Spacer(Modifier.height(14.dp))

                val failed = state.connectionState as? ConnectionState.Failed
                val errorText = permissionError ?: failed?.message
                if (errorText != null) {
                    MessageBanner(
                        message = errorText,
                        isError = true,
                        onDismiss = { permissionError = null },
                    )
                    Spacer(Modifier.height(10.dp))
                }

                if (state.logMessage != null && failed == null) {
                    MessageBanner(message = state.logMessage.orEmpty())
                    Spacer(Modifier.height(10.dp))
                }

                SectionLabel("Активный сервер")
                ActiveServerCard(state.activeServer, onOpenServers)

                Spacer(Modifier.height(16.dp))

                SectionLabel("Трафик сессии")
                TrafficCard(state.connectionState, state.traffic)

                Spacer(Modifier.height(16.dp))

                SectionLabel("Внешний IP")
                IpCard(
                    state = state,
                    onRefreshBaseline = viewModel::refreshBaseline,
                )

                Spacer(Modifier.height(28.dp))

                Text(
                    text = "Движок: sing-box 1.14.9 · libbox.aar\nGPL-3.0 · HIKI VPN · этап 1",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun StatusPill(state: ConnectionState) {
    val (label, color) = when (state) {
        is ConnectionState.Disconnected -> "Отключено" to MaterialTheme.colorScheme.onSurfaceVariant
        is ConnectionState.Connecting -> "Подключение" to HikiAmber
        is ConnectionState.Connected -> "Защищено" to HikiGreen
        is ConnectionState.Failed -> "Ошибка" to HikiRed
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.12f),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusDot(color, size = 7.dp)
            Spacer(Modifier.width(6.dp))
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = color)
        }
    }
}

@Composable
private fun ConnectionHero(
    state: ConnectionState,
    activeServer: ServerProfile?,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
) {
    val shape = MaterialTheme.shapes.extraLarge
    val connected = state is ConnectionState.Connected
    val connecting = state is ConnectionState.Connecting

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.surfaceVariant,
                        MaterialTheme.colorScheme.surface,
                    ),
                ),
            )
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), shape)
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        StatusPill(state)
        Spacer(Modifier.height(20.dp))
        ConnectButton(
            state = state,
            onClick = { if (connected) onDisconnect() else onConnect() },
        )
        Spacer(Modifier.height(16.dp))
        val description = when (state) {
            is ConnectionState.Disconnected ->
                if (activeServer == null) "Выберите сервер, чтобы подключиться"
                else "Готово к подключению · ${activeServer.displayName}"

            is ConnectionState.Connecting ->
                "Устанавливаем туннель · ${activeServer?.displayName ?: "сервер"}"

            is ConnectionState.Connected ->
                "Трафик идёт через туннель · ${activeServer?.displayName ?: "сервер"}"

            is ConnectionState.Failed ->
                "Подключение не удалось — подробности ниже"
        }
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ConnectButton(state: ConnectionState, onClick: () -> Unit) {
    val connected = state is ConnectionState.Connected
    val connecting = state is ConnectionState.Connecting
    val accent = when {
        connecting -> HikiAmber
        connected -> HikiGreen
        else -> MaterialTheme.colorScheme.primary
    }
    val contentColor = if (connecting) Color(0xFF211803) else Color.White

    val transition = rememberInfiniteTransition(label = "connectPulse")
    val pulseScale by transition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseScale",
    )
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.22f,
        targetValue = 0.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseAlpha",
    )

    Box(modifier = Modifier.size(196.dp), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(170.dp)
                .scale(pulseScale)
                .clip(CircleShape)
                .background(accent.copy(alpha = pulseAlpha)),
        )
        Box(
            modifier = Modifier
                .size(148.dp)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(accent, accent.copy(alpha = 0.76f)),
                    ),
                )
                .clickable(enabled = !connecting, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (connecting) {
                    CircularProgressIndicator(
                        color = contentColor,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(34.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "ПОДКЛЮЧЕНИЕ",
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor,
                        fontWeight = FontWeight.Bold,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PowerSettingsNew,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(32.dp),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (connected) "ОТКЛЮЧИТЬ" else "ПОДКЛЮЧИТЬ",
                        style = MaterialTheme.typography.labelLarge,
                        color = contentColor,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveServerCard(server: ServerProfile?, onOpenServers: () -> Unit) {
    if (server == null) {
        HikiCard(onClick = onOpenServers) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Сервер не выбран",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Добавьте сервер или выберите из списка",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowRight,
                    contentDescription = "Открыть список серверов",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }

    HikiCard(onClick = onOpenServers) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = server.displayName,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProtocolBadge(server.protocol)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = server.endpoint,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowRight,
                contentDescription = "Открыть список серверов",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TrafficCard(state: ConnectionState, traffic: TrafficSnapshot) {
    val connected = state is ConnectionState.Connected
    val showNumbers = connected && traffic.available
    HikiCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TrafficMetric(
                title = "Исходящий",
                total = if (showNumbers) formatBytes(traffic.uploadBytes) else "—",
                speed = if (showNumbers) formatSpeed(traffic.uploadSpeedBytesPerSec) else null,
                icon = Icons.Rounded.ArrowUpward,
                tint = HikiCyan,
            )
            Box(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .width(1.dp)
                    .height(46.dp)
                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
            )
            TrafficMetric(
                title = "Входящий",
                total = if (showNumbers) formatBytes(traffic.downloadBytes) else "—",
                speed = if (showNumbers) formatSpeed(traffic.downloadSpeedBytesPerSec) else null,
                icon = Icons.Rounded.ArrowDownward,
                tint = HikiGreen,
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = when {
                !connected -> "Нет активной сессии"
                !traffic.available -> "Статистика трафика ещё недоступна"
                else -> "Данные sing-box CommandClient за текущую сессию"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RowScope.TrafficMetric(
    title: String,
    total: String,
    speed: String?,
    icon: ImageVector,
    tint: Color,
) {
    Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = total,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
            )
            if (speed != null) {
                Text(
                    text = speed,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun IpCard(state: HomeUiState, onRefreshBaseline: () -> Unit) {
    val connected = state.connectionState is ConnectionState.Connected
    val tunnelValue = when {
        !connected -> "—"
        state.tunnelIp != null -> state.tunnelIp
        state.ipCheckDone -> "не удалось проверить"
        else -> "проверка…"
    }
    HikiCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Без VPN",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = state.baselineIp ?: "…",
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            IconButton(
                onClick = onRefreshBaseline,
                enabled = !connected && state.connectionState !is ConnectionState.Connecting,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Обновить IP без VPN",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(vertical = 10.dp),
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
        )
        Text(
            text = "Через туннель",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = tunnelValue,
            style = MaterialTheme.typography.titleMedium,
            fontFamily = FontFamily.Monospace,
            color = if (connected && state.tunnelIp != null) HikiGreen else MaterialTheme.colorScheme.onSurface,
        )
        if (connected && state.ipCheckDone && state.tunnelIp != null &&
            state.baselineIp != null && state.tunnelIp == state.baselineIp
        ) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = HikiAmber,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Внешний IP не изменился — проверьте сервер и маршрутизацию.",
                    style = MaterialTheme.typography.bodySmall,
                    color = HikiAmber,
                )
            }
        }
        if (connected && state.ipCheckDone && state.tunnelIp == null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "VPN-туннель запущен, но запрос к сервису проверки IP через него не прошёл.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
