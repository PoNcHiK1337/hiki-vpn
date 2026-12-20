package com.hiki.vpn.ui.subscriptions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hiki.vpn.domain.model.Subscription
import com.hiki.vpn.ui.components.EmptyState
import com.hiki.vpn.ui.components.HikiCard
import com.hiki.vpn.ui.components.HikiContentMaxWidth
import com.hiki.vpn.ui.components.HikiTextField
import com.hiki.vpn.ui.components.HikiTopBar
import com.hiki.vpn.ui.components.MessageBanner
import com.hiki.vpn.ui.components.ProtocolBadge
import com.hiki.vpn.ui.util.formatDateTime

@Composable
fun SubscriptionsScreen(viewModel: SubscriptionsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showAddDialog by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<Subscription?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        HikiTopBar(
            title = "Подписки",
            subtitle = "ссылки на списки серверов",
            actions = {
                IconButton(onClick = { showAddDialog = true }) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Добавить подписку",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            },
        )

        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            MessageBanner(
                message = "Этап 1: подписку можно сохранить или удалить. Загрузка и импорт серверов запланированы на этап 3 — «Обновить» пока не выполняет сетевых запросов.",
            )
            state.feedback?.let { feedback ->
                Spacer(Modifier.height(8.dp))
                MessageBanner(
                    message = feedback.message,
                    isError = feedback.isError,
                    onDismiss = viewModel::clearFeedback,
                )
            }
        }

        if (state.items.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.Sync,
                title = "Подписок пока нет",
                description = "Добавьте ссылку на подписку в формате https://… Импорт серверов из подписок появится на этапе 3.",
                actionLabel = "Добавить подписку",
                onAction = { showAddDialog = true },
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                items(state.items, key = { it.subscription.id }) { item ->
                    SubscriptionCard(
                        item = item,
                        onRefresh = { viewModel.refreshSubscription(item.subscription) },
                        onDelete = { deleteTarget = item.subscription },
                        modifier = Modifier.widthIn(max = HikiContentMaxWidth).fillMaxWidth(),
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AddSubscriptionDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { name, url ->
                viewModel.addSubscription(name, url)
                showAddDialog = false
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Удалить подписку?") },
            text = {
                Text("Подписка «${target.name}» будет удалена. Импортированные из неё серверы (если есть) останутся в списке серверов.")
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteSubscription(target)
                    deleteTarget = null
                }) {
                    Text("Удалить", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("Отмена")
                }
            },
        )
    }
}

@Composable
private fun SubscriptionCard(
    item: SubscriptionItem,
    onRefresh: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val subscription = item.subscription
    HikiCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = subscription.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subscription.url,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onRefresh) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Обновить подписку",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Удалить подписку",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        Spacer(Modifier.height(8.dp))
        InfoRow(
            label = "Последнее обновление",
            value = subscription.lastUpdatedAt?.let { formatDateTime(it) } ?: "ещё не выполнялось",
        )
        InfoRow(
            label = "Серверов импортировано",
            value = item.importedServers.size.toString(),
        )
        if (!subscription.lastError.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Ошибка обновления: ${subscription.lastError}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Spacer(Modifier.height(8.dp))
        if (item.importedServers.isEmpty()) {
            Text(
                text = "Импортированные серверы появятся здесь после реализации подписок (этап 3).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            item.importedServers.forEach { server ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProtocolBadge(server.protocol)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = server.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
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
        )
    }
}

@Composable
private fun AddSubscriptionDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, url: String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    val trimmedUrl = url.trim()
    val looksLikeUrl = trimmedUrl.startsWith("http://", ignoreCase = true) ||
        trimmedUrl.startsWith("https://", ignoreCase = true)
    val showUrlError = trimmedUrl.isNotEmpty() && !looksLikeUrl

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новая подписка") },
        text = {
            Column {
                Text(
                    text = "На этапе 1 сохраняется только ссылка. Название можно не указывать.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                HikiTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = "Название (необязательно)",
                    placeholder = "Например, Моя подписка",
                )
                Spacer(Modifier.height(10.dp))
                HikiTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = "Ссылка на подписку",
                    placeholder = "https://example.com/sub/…",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    isError = showUrlError,
                    supportingText = if (showUrlError) "Ссылка должна начинаться с http:// или https://" else null,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = looksLikeUrl,
                onClick = { onConfirm(name, trimmedUrl) },
            ) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        },
    )
}
