package com.hiki.vpn.ui.servers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hiki.vpn.domain.model.ServerGroup
import com.hiki.vpn.domain.model.ServerProfile
import com.hiki.vpn.domain.repository.ServerRepository
import com.hiki.vpn.ui.ViewModelFeedback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ServersUiState(
    val servers: List<ServerProfile> = emptyList(),
    val groups: List<ServerGroup> = emptyList(),
    val activeServerId: Long? = null,
    val groupFilterId: Long? = null,
    val feedback: ViewModelFeedback? = null,
) {
    val visibleServers: List<ServerProfile>
        get() = if (groupFilterId == null) servers else servers.filter { it.groupId == groupFilterId }

    val activeServer: ServerProfile?
        get() = servers.firstOrNull { it.id == activeServerId }
}

class ServersViewModel(
    private val serverRepository: ServerRepository,
) : ViewModel() {

    private val groupFilter = MutableStateFlow<Long?>(null)
    private val feedback = MutableStateFlow<ViewModelFeedback?>(null)

    val uiState: StateFlow<ServersUiState> = combine(
        serverRepository.observeServers(),
        serverRepository.observeGroups(),
        serverRepository.observeActiveServer(),
        groupFilter,
        feedback,
    ) { servers, groups, active, filterId, message ->
        ServersUiState(
            servers = servers,
            groups = groups,
            activeServerId = active?.id,
            groupFilterId = filterId,
            feedback = message,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ServersUiState())

    fun selectServer(profile: ServerProfile) {
        viewModelScope.launch {
            runCatching { serverRepository.setActive(profile.id) }
                .onFailure { feedback.value = ViewModelFeedback("Не удалось выбрать сервер: ${it.message}", true) }
        }
    }

    fun deleteServer(profile: ServerProfile) {
        viewModelScope.launch {
            runCatching { serverRepository.delete(profile.id) }
                .onSuccess { feedback.value = ViewModelFeedback("Сервер «${profile.displayName}» удалён") }
                .onFailure { feedback.value = ViewModelFeedback("Не удалось удалить сервер: ${it.message}", true) }
        }
    }

    fun toggleFavorite(profile: ServerProfile) {
        viewModelScope.launch {
            runCatching { serverRepository.save(profile.copy(favorite = !profile.favorite)) }
                .onFailure { feedback.value = ViewModelFeedback("Не удалось обновить профиль: ${it.message}", true) }
        }
    }

    fun createGroup(name: String) {
        viewModelScope.launch {
            val normalized = name.trim()
            runCatching { serverRepository.createGroup(normalized) }
                .onSuccess { feedback.value = ViewModelFeedback("Группа «$normalized» создана") }
                .onFailure { feedback.value = ViewModelFeedback(it.message ?: "Не удалось создать группу", true) }
        }
    }

    fun setGroupFilter(groupId: Long?) {
        groupFilter.value = groupId
    }

    fun clearFeedback() {
        feedback.value = null
    }
}
