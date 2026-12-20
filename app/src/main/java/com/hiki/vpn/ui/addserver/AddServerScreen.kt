package com.hiki.vpn.ui.addserver

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hiki.vpn.domain.model.ProtocolConfig
import com.hiki.vpn.domain.model.ServerGroup
import com.hiki.vpn.domain.model.ServerProfile
import com.hiki.vpn.domain.model.Transport
import com.hiki.vpn.ui.components.HikiCard
import com.hiki.vpn.ui.components.HikiCenteredColumn
import com.hiki.vpn.ui.components.HikiOutlinedButton
import com.hiki.vpn.ui.components.HikiPrimaryButton
import com.hiki.vpn.ui.components.HikiSwitchRow
import com.hiki.vpn.ui.components.HikiTextField
import com.hiki.vpn.ui.components.HikiTopBar
import com.hiki.vpn.ui.components.MessageBanner
import com.hiki.vpn.ui.components.ProtocolBadge
import com.hiki.vpn.ui.components.SectionLabel

@Composable
fun AddServerScreen(
    viewModel: AddServerViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    var clipboardNotice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state.saved) {
        if (state.saved) onBack()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        HikiTopBar(
            title = if (state.isEditing) "Редактировать сервер" else "Добавить сервер",
            subtitle = if (state.isEditing) "VLESS" else "VLESS · ссылка или ручной ввод",
            onBack = onBack,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            HikiCenteredColumn {
                Spacer(Modifier.height(8.dp))
                when {
                    state.loading -> {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    state.editingUnsupported -> {
                        MessageBanner(
                            message = state.formError
                                ?: "Редактирование этого протокола пока не поддерживается",
                            isError = true,
                        )
                    }

                    else -> {
                        if (!state.isEditing) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ModeTab(
                                    label = "Ссылка",
                                    selected = state.mode == AddServerMode.LINK,
                                    onClick = {
                                        clipboardNotice = null
                                        viewModel.setMode(AddServerMode.LINK)
                                    },
                                )
                                ModeTab(
                                    label = "Вручную",
                                    selected = state.mode == AddServerMode.MANUAL,
                                    onClick = {
                                        clipboardNotice = null
                                        viewModel.setMode(AddServerMode.MANUAL)
                                    },
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                        }

                        if (state.groups.isNotEmpty()) {
                            GroupDropdown(
                                groups = state.groups,
                                selectedGroupId = state.selectedGroupId,
                                onSelect = viewModel::updateGroup,
                            )
                            Spacer(Modifier.height(14.dp))
                        }

                        if (state.mode == AddServerMode.LINK && !state.isEditing) {
                            LinkForm(
                                state = state,
                                clipboardNotice = clipboardNotice,
                                onClipboardNotice = { clipboardNotice = it },
                                onLinkChange = { value ->
                                    clipboardNotice = null
                                    viewModel.updateLinkInput(value)
                                },
                                onPaste = {
                                    val text = clipboard.getText()?.text?.trim().orEmpty()
                                    if (text.isBlank()) {
                                        clipboardNotice = "Буфер обмена пуст или не содержит текста"
                                    } else {
                                        clipboardNotice = null
                                        viewModel.updateLinkInput(text)
                                    }
                                },
                                onParse = {
                                    clipboardNotice = null
                                    viewModel.parseLink()
                                },
                                onSave = viewModel::saveParsed,
                            )
                        } else {
                            ManualForm(
                                state = state,
                                viewModel = viewModel,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(28.dp))
            }
        }
    }
}

@Composable
private fun RowScope.ModeTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    val background = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = Modifier
            .weight(1f)
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = background,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
        ),
    ) {
        Box(
            modifier = Modifier.padding(vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
            )
        }
    }
}

@Composable
private fun LinkForm(
    state: AddServerUiState,
    clipboardNotice: String?,
    onClipboardNotice: (String?) -> Unit,
    onLinkChange: (String) -> Unit,
    onPaste: () -> Unit,
    onParse: () -> Unit,
    onSave: () -> Unit,
) {
    HikiTextField(
        value = state.linkInput,
        onValueChange = onLinkChange,
        label = "Ссылка vless://…",
        singleLine = false,
        minLines = 3,
        placeholder = "vless://uuid@host:443?security=tls&type=tcp#Название",
    )
    Spacer(Modifier.height(10.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HikiOutlinedButton(
            text = "Вставить",
            onClick = onPaste,
            modifier = Modifier.weight(1f),
            icon = Icons.Rounded.ContentPaste,
        )
        HikiPrimaryButton(
            text = "Разобрать",
            onClick = onParse,
            modifier = Modifier.weight(1f),
            icon = Icons.Rounded.Search,
        )
    }
    Spacer(Modifier.height(10.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HikiOutlinedButton(
            text = "QR-код",
            onClick = {},
            enabled = false,
            modifier = Modifier.weight(1f),
            icon = Icons.Rounded.QrCodeScanner,
        )
        HikiOutlinedButton(
            text = "Из файла",
            onClick = {},
            enabled = false,
            modifier = Modifier.weight(1f),
            icon = Icons.Rounded.UploadFile,
        )
    }
    Spacer(Modifier.height(4.dp))
    Text(
        text = "Импорт QR-кодов и файлов появится на этапе 2.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (clipboardNotice != null) {
        Spacer(Modifier.height(10.dp))
        MessageBanner(message = clipboardNotice, onDismiss = { onClipboardNotice(null) })
    }
    state.parseError?.let { error ->
        Spacer(Modifier.height(10.dp))
        MessageBanner(message = error, isError = true)
    }

    state.parsedProfile?.let { parsed ->
        Spacer(Modifier.height(16.dp))
        ParsedPreview(parsed = parsed, onSave = onSave)
    }
}

@Composable
private fun ParsedPreview(parsed: ServerProfile, onSave: () -> Unit) {
    HikiCard {
        SectionLabel("Распознанный сервер")
        Text(
            text = parsed.displayName,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProtocolBadge(parsed.protocol)
            Spacer(Modifier.width(8.dp))
            Text(
                text = parsed.endpoint,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(12.dp))
        val config = parsed.config as? ProtocolConfig.Vless
        if (config != null) {
            InfoLine("Транспорт", transportLabel(config.transport))
            InfoLine("TLS", if (config.tls) "включён" else "выключен")
            if (config.tls) {
                InfoLine("SNI", config.sni ?: "не задан")
                InfoLine("Fingerprint", config.fingerprint ?: "не задан")
            }
            if (!config.realityPublicKey.isNullOrBlank()) {
                InfoLine("Reality", "включён")
            }
            config.flow?.let { InfoLine("Flow", it) }
        }
        Spacer(Modifier.height(14.dp))
        HikiPrimaryButton(text = "Сохранить сервер", onClick = onSave)
    }
}

@Composable
private fun ManualForm(
    state: AddServerUiState,
    viewModel: AddServerViewModel,
) {
    state.formError?.let { error ->
        MessageBanner(message = error, isError = true)
        Spacer(Modifier.height(12.dp))
    }

    SectionLabel("Основное")
    HikiTextField(
        value = state.name,
        onValueChange = viewModel::updateName,
        label = "Название (необязательно)",
        placeholder = "Например, Германия",
    )
    Spacer(Modifier.height(10.dp))
    HikiTextField(
        value = state.host,
        onValueChange = viewModel::updateHost,
        label = "Адрес сервера",
        placeholder = "example.com или 203.0.113.10",
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
    )
    Spacer(Modifier.height(10.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HikiTextField(
            value = state.portText,
            onValueChange = viewModel::updatePort,
            label = "Порт",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(0.4f),
        )
        HikiTextField(
            value = state.uuid,
            onValueChange = viewModel::updateUuid,
            label = "UUID",
            placeholder = "xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
            modifier = Modifier.weight(0.6f),
        )
    }

    Spacer(Modifier.height(10.dp))
    SectionLabel("TLS")
    HikiCard(padding = 14.dp) {
        HikiSwitchRow(
            title = "TLS / Reality",
            subtitle = "Шифрование соединения с сервером",
            checked = state.tls,
            onCheckedChange = viewModel::updateTls,
        )
        if (state.tls) {
            Spacer(Modifier.height(6.dp))
            HikiTextField(
                value = state.sni,
                onValueChange = viewModel::updateSni,
                label = "SNI / server_name (необязательно)",
                placeholder = "example.com",
            )
            Spacer(Modifier.height(10.dp))
            HikiTextField(
                value = state.fingerprint,
                onValueChange = viewModel::updateFingerprint,
                label = "uTLS fingerprint (необязательно)",
                placeholder = "chrome",
            )
            Spacer(Modifier.height(2.dp))
            HikiSwitchRow(
                title = "Разрешить небезопасный сертификат",
                subtitle = "Только для тестовых серверов",
                checked = state.allowInsecure,
                onCheckedChange = viewModel::updateAllowInsecure,
            )
        }
    }

    Spacer(Modifier.height(10.dp))
    SectionLabel("Транспорт")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Transport.entries.forEach { transport ->
            FilterChip(
                selected = state.transport == transport,
                onClick = { viewModel.updateTransport(transport) },
                label = { Text(transportLabel(transport)) },
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    when (state.transport) {
        Transport.TCP -> {
            HikiTextField(
                value = state.flow,
                onValueChange = viewModel::updateFlow,
                label = "Flow (необязательно)",
                placeholder = "xtls-rprx-vision",
            )
        }

        Transport.WS -> {
            HikiTextField(
                value = state.wsPath,
                onValueChange = viewModel::updateWsPath,
                label = "WS path",
                placeholder = "/",
            )
            Spacer(Modifier.height(10.dp))
            HikiTextField(
                value = state.wsHost,
                onValueChange = viewModel::updateWsHost,
                label = "WS Host header (необязательно)",
                placeholder = "example.com",
            )
        }

        Transport.GRPC -> {
            HikiTextField(
                value = state.grpcServiceName,
                onValueChange = viewModel::updateGrpcServiceName,
                label = "gRPC service_name",
                placeholder = "ServiceName",
            )
        }
    }

    Spacer(Modifier.height(14.dp))
    HikiPrimaryButton(
        text = if (state.isEditing) "Сохранить изменения" else "Сохранить сервер",
        onClick = viewModel::saveManual,
    )
    Spacer(Modifier.height(8.dp))
    Text(
        text = "На этапе 1 движок поддерживает только VLESS. Остальные протоколы появятся на этапе 2.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun GroupDropdown(
    groups: List<ServerGroup>,
    selectedGroupId: Long?,
    onSelect: (Long?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedName = groups.firstOrNull { it.id == selectedGroupId }?.name ?: "Без группы"
    Box(modifier = Modifier.fillMaxWidth()) {
        HikiOutlinedButton(
            text = "Группа: $selectedName",
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth(),
            icon = Icons.Rounded.Folder,
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            DropdownMenuItem(
                text = { Text("Без группы") },
                onClick = {
                    onSelect(null)
                    expanded = false
                },
            )
            groups.forEach { group ->
                DropdownMenuItem(
                    text = { Text(group.name) },
                    onClick = {
                        onSelect(group.id)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.4f),
        )
    }
}

private fun transportLabel(transport: Transport): String = when (transport) {
    Transport.TCP -> "TCP"
    Transport.WS -> "WebSocket"
    Transport.GRPC -> "gRPC"
}
