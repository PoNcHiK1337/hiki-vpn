package com.hiki.vpn.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hiki.vpn.BuildConfig
import com.hiki.vpn.domain.model.ThemeMode
import com.hiki.vpn.ui.components.HikiCard
import com.hiki.vpn.ui.components.HikiCenteredColumn
import com.hiki.vpn.ui.components.HikiSwitchRow
import com.hiki.vpn.ui.components.HikiTopBar
import com.hiki.vpn.ui.components.SectionLabel

@Composable
fun SettingsScreen(viewModel: SettingsViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        HikiTopBar(title = "Настройки", subtitle = "оформление и подключение")

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            HikiCenteredColumn {
                Spacer(Modifier.height(8.dp))

                SectionLabel("Оформление")
                HikiCard {
                    Text(
                        text = "Тема оформления",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Тёмная тема выбрана по умолчанию (dark-first). Выбор сохраняется в DataStore.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                label = { Text(themeLabel(mode)) },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                SectionLabel("Подключение")
                HikiCard {
                    HikiSwitchRow(
                        title = "Автоподключение при запуске",
                        subtitle = "Настройка сохраняется. Автоматический запуск VPN при открытии приложения появится на этапе 4.",
                        checked = settings.autoConnect,
                        onCheckedChange = viewModel::setAutoConnect,
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 6.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                    )
                    HikiSwitchRow(
                        title = "Уведомления",
                        subtitle = "Постоянное уведомление foreground-сервиса обязательно, пока VPN активен. Настройка сохраняется для будущих версий.",
                        checked = settings.notificationsEnabled,
                        onCheckedChange = viewModel::setNotificationsEnabled,
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 6.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                    )
                    StaticRow("DNS", "Через туннель (hijack)")
                    StaticRow("Маршрутизация", "Весь трафик устройства")
                    StaticRow("Раздельное туннелирование", "Этап 4")
                    StaticRow("Автопереподключение", "Этап 4")
                }

                Spacer(Modifier.height(16.dp))
                SectionLabel("О приложении")
                HikiCard {
                    StaticRow("Версия", BuildConfig.VERSION_NAME)
                    StaticRow("VPN-движок", "sing-box 1.14.9 · libbox.aar")
                    StaticRow("Лицензия", "GPL-3.0")
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "HIKI VPN — этап 1 (архитектурный каркас). Проект в активной разработке. " +
                            "Подключение к пользовательскому VLESS-серверу требует фактической проверки на устройстве.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(Modifier.height(28.dp))
            }
        }
    }
}

@Composable
private fun StaticRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun themeLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.SYSTEM -> "Система"
    ThemeMode.DARK -> "Тёмная"
    ThemeMode.LIGHT -> "Светлая"
}
