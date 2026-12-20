package com.hiki.vpn.ui.addserver

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hiki.vpn.domain.model.ProtocolConfig
import com.hiki.vpn.domain.model.ServerGroup
import com.hiki.vpn.domain.model.ServerProfile
import com.hiki.vpn.domain.model.Transport
import com.hiki.vpn.domain.model.VpnProtocol
import com.hiki.vpn.domain.repository.ServerRepository
import com.hiki.vpn.parser.LinkParseResult
import com.hiki.vpn.parser.LinkParserRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class AddServerMode { LINK, MANUAL }

data class AddServerUiState(
    val isEditing: Boolean = false,
    val loading: Boolean = false,
    val editingUnsupported: Boolean = false,
    val mode: AddServerMode = AddServerMode.LINK,
    val linkInput: String = "",
    val parsedProfile: ServerProfile? = null,
    val parseError: String? = null,
    // Ручной ввод VLESS
    val name: String = "",
    val host: String = "",
    val portText: String = "443",
    val uuid: String = "",
    val flow: String = "",
    val tls: Boolean = true,
    val sni: String = "",
    val allowInsecure: Boolean = false,
    val fingerprint: String = "chrome",
    val transport: Transport = Transport.TCP,
    val wsPath: String = "",
    val wsHost: String = "",
    val grpcServiceName: String = "",
    val selectedGroupId: Long? = null,
    val groups: List<ServerGroup> = emptyList(),
    val formError: String? = null,
    val saved: Boolean = false,
)

class AddServerViewModel(
    private val profileId: Long,
    private val serverRepository: ServerRepository,
    private val parserRegistry: LinkParserRegistry,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AddServerUiState(
            isEditing = profileId > 0L,
            loading = profileId > 0L,
        ),
    )
    val uiState: StateFlow<AddServerUiState> = _uiState.asStateFlow()

    private var editingProfile: ServerProfile? = null

    init {
        viewModelScope.launch {
            serverRepository.observeGroups().collect { groups ->
                _uiState.update { it.copy(groups = groups) }
            }
        }
        if (profileId > 0L) {
            viewModelScope.launch {
                val profile = serverRepository.getById(profileId)
                if (profile == null) {
                    _uiState.update {
                        it.copy(
                            loading = false,
                            isEditing = false,
                            formError = "Сервер не найден — возможно, он был удалён",
                        )
                    }
                } else {
                    editingProfile = profile
                    _uiState.update { it.prefillFrom(profile) }
                }
            }
        }
    }

    // ------------------------------------------------------------- link mode

    fun setMode(mode: AddServerMode) {
        _uiState.update { it.copy(mode = mode, parseError = null, formError = null) }
    }

    fun updateLinkInput(value: String) {
        _uiState.update { it.copy(linkInput = value, parsedProfile = null, parseError = null) }
    }

    fun parseLink() {
        when (val result = parserRegistry.parse(_uiState.value.linkInput)) {
            is LinkParseResult.Success -> _uiState.update {
                it.copy(parsedProfile = result.profile, parseError = null)
            }

            is LinkParseResult.Unsupported -> _uiState.update {
                it.copy(parsedProfile = null, parseError = result.message)
            }

            is LinkParseResult.Failure -> _uiState.update {
                it.copy(parsedProfile = null, parseError = result.message)
            }
        }
    }

    fun saveParsed() {
        val parsed = _uiState.value.parsedProfile ?: return
        viewModelScope.launch {
            runCatching { serverRepository.save(parsed.copy(groupId = _uiState.value.selectedGroupId)) }
                .onSuccess { _uiState.update { it.copy(saved = true, parseError = null) } }
                .onFailure { error ->
                    _uiState.update { state ->
                        state.copy(parseError = "Не удалось сохранить сервер: ${error.message}")
                    }
                }
        }
    }

    // ----------------------------------------------------------- manual mode

    fun updateName(value: String) = _uiState.update { it.copy(name = value, formError = null) }
    fun updateHost(value: String) = _uiState.update { it.copy(host = value, formError = null) }
    fun updatePort(value: String) = _uiState.update { it.copy(portText = value.filter { ch -> ch.isDigit() }, formError = null) }
    fun updateUuid(value: String) = _uiState.update { it.copy(uuid = value.trim(), formError = null) }
    fun updateFlow(value: String) = _uiState.update { it.copy(flow = value, formError = null) }
    fun updateTls(value: Boolean) = _uiState.update { it.copy(tls = value, formError = null) }
    fun updateSni(value: String) = _uiState.update { it.copy(sni = value, formError = null) }
    fun updateAllowInsecure(value: Boolean) = _uiState.update { it.copy(allowInsecure = value) }
    fun updateFingerprint(value: String) = _uiState.update { it.copy(fingerprint = value) }
    fun updateTransport(value: Transport) = _uiState.update { it.copy(transport = value, formError = null) }
    fun updateWsPath(value: String) = _uiState.update { it.copy(wsPath = value) }
    fun updateWsHost(value: String) = _uiState.update { it.copy(wsHost = value) }
    fun updateGrpcServiceName(value: String) = _uiState.update { it.copy(grpcServiceName = value) }
    fun updateGroup(groupId: Long?) = _uiState.update { it.copy(selectedGroupId = groupId) }

    fun saveManual() {
        val s = _uiState.value
        if (s.editingUnsupported) return

        val host = s.host.trim()
        val port = s.portText.trim().toIntOrNull()
        val uuid = s.uuid.trim()
        val error = when {
            host.isEmpty() -> "Укажите адрес сервера"
            host.any { it.isWhitespace() || it == '/' } -> "Адрес сервера содержит недопустимые символы"
            port == null || port !in 1..65535 -> "Порт должен быть числом от 1 до 65535"
            uuid.isEmpty() -> "Укажите UUID"
            runCatching { UUID.fromString(uuid) }.isFailure -> "UUID имеет некорректный формат"
            else -> null
        }
        if (error != null) {
            _uiState.update { it.copy(formError = error) }
            return
        }

        val name = s.name.trim().ifBlank { "$host:$port" }
        val flow = s.flow.trim().ifBlank { null }?.takeIf { s.transport == Transport.TCP }
        val wsPath = s.wsPath.trim().ifBlank { null }?.let { path ->
            if (path.startsWith("/")) path else "/$path"
        }?.takeIf { s.transport == Transport.WS }

        val config = ProtocolConfig.Vless(
            uuid = uuid,
            flow = flow,
            tls = s.tls,
            sni = s.sni.trim().ifBlank { null },
            fingerprint = s.fingerprint.trim().ifBlank { null }?.takeIf { s.tls },
            allowInsecure = s.allowInsecure && s.tls,
            transport = s.transport,
            wsPath = wsPath,
            wsHost = s.wsHost.trim().ifBlank { null }?.takeIf { s.transport == Transport.WS },
            grpcServiceName = s.grpcServiceName.trim().takeIf { s.transport == Transport.GRPC },
        )

        val original = editingProfile
        val profile = ServerProfile(
            id = original?.id ?: 0L,
            name = name,
            protocol = VpnProtocol.VLESS,
            host = host,
            port = port!!,
            config = config,
            groupId = s.selectedGroupId,
            subscriptionId = original?.subscriptionId,
            favorite = original?.favorite ?: false,
            rawLink = original?.rawLink,
            createdAt = original?.createdAt ?: 0L,
            updatedAt = 0L,
        )

        viewModelScope.launch {
            _uiState.update { it.copy(formError = null) }
            runCatching { serverRepository.save(profile) }
                .onSuccess { _uiState.update { it.copy(saved = true) } }
                .onFailure { error ->
                    _uiState.update { state ->
                        state.copy(formError = "Не удалось сохранить сервер: ${error.message}")
                    }
                }
        }
    }

    private fun AddServerUiState.prefillFrom(profile: ServerProfile): AddServerUiState {
        val base = copy(
            loading = false,
            isEditing = true,
            name = profile.name,
            host = profile.host,
            portText = profile.port.toString(),
            selectedGroupId = profile.groupId,
            formError = null,
        )
        val config = profile.config
        if (config !is ProtocolConfig.Vless) {
            return base.copy(
                editingUnsupported = true,
                formError = "Редактирование профилей этого протокола пока не поддерживается (этап 1 поддерживает VLESS)",
            )
        }
        return base.copy(
            mode = AddServerMode.MANUAL,
            uuid = config.uuid,
            flow = config.flow.orEmpty(),
            tls = config.tls,
            sni = config.sni.orEmpty(),
            allowInsecure = config.allowInsecure,
            fingerprint = config.fingerprint.orEmpty(),
            transport = config.transport,
            wsPath = config.wsPath.orEmpty(),
            wsHost = config.wsHost.orEmpty(),
            grpcServiceName = config.grpcServiceName.orEmpty(),
        )
    }
}
