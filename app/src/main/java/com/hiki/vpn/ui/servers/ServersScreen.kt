package com.hiki.vpn.ui.servers

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hiki.vpn.domain.model.ServerProfile
import com.hiki.vpn.ui.components.EmptyState
import com.hiki.vpn.ui.components.HikiCard
import com.hiki.vpn.ui.components.HikiContentMaxWidth
import com.hiki.vpn.ui.components.HikiTextField
import com.hiki.vpn.ui.components.HikiTopBar
import com.hiki.vpn.ui.components.MessageBanner
import com.hiki.vpn.ui.components.ProtocolBadge
import com.hiki.vpn.ui.components.StatusDot
import com.hiki.vpn.ui.theme.HikiAmber
import com.hiki.vpn.ui.theme.HikiGreen

@Composable
fun ServersScreen(
    viewModel: ServersViewModel,
    onAddServer: () -> Unit,
    onEditServer: (Long) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var deleteTarget by remember { mutableStateOf<ServerProfile?>(null) }
    var showGroupDialog by remember { mutableStateOf(false) }
    var groupName by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        HikiTopBar(
            title = "Серверы",
            subtitle = if (state.servers.isEmpty()) "профили подключения" else "Профилей: ${state.servers.size}",
            actions = {
                IconButton(onClick = {
                    groupName = ""
                    showGroupDialog = true
                }) {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = "Новая группа",
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                IconButton(onClick = onAddServer) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Добавить сервер",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            },
        )

        if (state.groups.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = state.groupFilterId == null,
                    onClick = { viewModel.setGroupFilter(null) },
                    label = { Text("Все") },
                )
                state.groups.forEach { group ->
                    FilterChip(
                        selected = state.groupFilterId == group.id,
                        onClick = { viewModel.setGroupFilter(group.id) },
                        label = { Text(group.name) },
                    )
                }
            }
        }

        state.feedback?.let { feedback ->
            MessageBanner(
                message = feedback.message,
                isError = feedback.isError,
                onDismiss = viewModel::clearFeedback,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )
        }

        if (state.visibleServers.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                if (state.servers.isEmpty()) {
                    EmptyState(
                        icon = Icons.Rounded.Storage,
                        title = "Серверов пока нет",
                        description = "Добавьте VLESS-сервер по ссылке vless:// или вручную. " +
                            "Параметры доступа сохраняются в зашифрованном виде.",
                        actionLabel = "Добавить сервер",
                        onAction = onAddServer,
                    )
                } else {
                    EmptyState(
                        icon = Icons.Rounded.Folder,
                        title = "В этой группе пока пусто",
                        description = "Выберите группу «Все» или назначьте сервер в эту группу при редактировании.",
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                items(state.visibleServers, key = { it.id }) { profile ->
                    ServerCard(
                        profile = profile,
                        isActive = profile.id == state.activeServerId,
                        modifier = Modifier.widthIn(max = HikiContentMaxWidth).fillMaxWidth(),
                        onSelect = { viewModel.selectServer(profile) },
                        onEdit = { onEditServer(profile.id) },
                        onDelete = { deleteTarget = profile },
                        onToggleFavorite = { viewModel.toggleFavorite(profile) },
                    )
                }
            }
        }
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Удалить сервер?") },
            text = {
                Text("Профиль «${target.displayName}» будет удалён. Это действие нельзя отменить.")
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteServer(target)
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

    if (showGroupDialog) {
        AlertDialog(
            onDismissRequest = { showGroupDialog = false },
            title = { Text("Новая группа") },
            text = {
                Column {
                    Text(
                        text = "Группы помогают фильтровать список серверов. Название можно выбрать при добавлении или редактировании сервера.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    HikiTextField(
                        value = groupName,
                        onValueChange = { groupName = it },
                        label = "Название группы",
                        placeholder = "Например, Работа",
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = groupName.isNotBlank(),
                    onClick = {
                        viewModel.createGroup(groupName)
                        showGroupDialog = false
                    },
                ) {
                    Text("Создать")
                }
            },
            dismissButton = {
                TextButton(onClick = { showGroupDialog = false }) {
                    Text("Отмена")
                }
            },
        )
    }
}

@Composable
private fun ServerCard(
    profile: ServerProfile,
    isActive: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    HikiCard(
        modifier = modifier,
        onClick = if (isActive) null else onSelect,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(
                        if (isActive) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = profile.displayName.take(1).uppercase().ifBlank { "?" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isActive) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = profile.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isActive) {
                        Spacer(Modifier.width(8.dp))
                        ActiveBadge()
                    }
                }
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProtocolBadge(profile.protocol)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = profile.endpoint,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (profile.favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = if (profile.favorite) "Убрать из избранного" else "В избранное",
                    tint = if (profile.favorite) HikiAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onEdit) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Редактировать",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Удалить",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ActiveBadge() {
    Surface(
        shape = RoundedCornerShape(50),
        color = HikiGreen.copy(alpha = 0.14f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusDot(HikiGreen, size = 6.dp)
            Spacer(Modifier.width(4.dp))
            Text(
                text = "Активен",
                style = MaterialTheme.typography.labelSmall,
                color = HikiGreen,
            )
        }
    }
}
