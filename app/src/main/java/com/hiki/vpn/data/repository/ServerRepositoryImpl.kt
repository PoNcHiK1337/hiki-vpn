package com.hiki.vpn.data.repository

import com.hiki.vpn.data.local.dao.ServerDao
import com.hiki.vpn.data.local.dao.ServerGroupDao
import com.hiki.vpn.data.local.entity.ServerEntity
import com.hiki.vpn.data.local.entity.ServerGroupEntity
import com.hiki.vpn.data.security.CryptoManager
import com.hiki.vpn.data.security.ProtocolConfigCodec
import com.hiki.vpn.data.settings.SettingsDataStore
import com.hiki.vpn.domain.model.ProtocolConfig
import com.hiki.vpn.domain.model.ServerGroup
import com.hiki.vpn.domain.model.ServerProfile
import com.hiki.vpn.domain.model.VpnProtocol
import com.hiki.vpn.domain.repository.ServerRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class ServerRepositoryImpl(
    private val serverDao: ServerDao,
    private val groupDao: ServerGroupDao,
    private val settingsDataStore: SettingsDataStore,
    private val crypto: CryptoManager,
    private val codec: ProtocolConfigCodec,
) : ServerRepository {

    override fun observeServers(): Flow<List<ServerProfile>> =
        serverDao.observeAll()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(Dispatchers.Default)

    override fun observeActiveServer(): Flow<ServerProfile?> =
        combine(serverDao.observeAll(), settingsDataStore.activeServerId) { entities, activeId ->
            if (activeId == null) null else entities.firstOrNull { it.id == activeId }?.toDomain()
        }.flowOn(Dispatchers.Default)

    override fun observeGroups(): Flow<List<ServerGroup>> =
        groupDao.observeAll()
            .map { list -> list.map { ServerGroup(id = it.id, name = it.name, createdAt = it.createdAt) } }
            .flowOn(Dispatchers.Default)

    override suspend fun getById(id: Long): ServerProfile? = withContext(Dispatchers.Default) {
        serverDao.getById(id)?.toDomain()
    }

    override suspend fun getActive(): ServerProfile? {
        val id = settingsDataStore.activeServerId.first() ?: return null
        return getById(id)
    }

    override suspend fun save(profile: ServerProfile): Long = withContext(Dispatchers.Default) {
        val now = System.currentTimeMillis()
        val entity = ServerEntity(
            id = profile.id,
            name = profile.name.trim(),
            protocol = profile.protocol.name,
            host = profile.host.trim(),
            port = profile.port,
            configEncrypted = crypto.encrypt(codec.encode(profile.config)),
            groupId = profile.groupId,
            subscriptionId = profile.subscriptionId,
            favorite = profile.favorite,
            rawLinkEncrypted = profile.rawLink?.let { crypto.encrypt(it) },
            createdAt = if (profile.createdAt > 0L) profile.createdAt else now,
            updatedAt = now,
        )

        if (profile.id == 0L) {
            val newId = serverDao.insert(entity)
            if (settingsDataStore.activeServerId.first() == null) {
                settingsDataStore.setActiveServerId(newId)
            }
            newId
        } else {
            val existing = serverDao.getById(profile.id)
            if (existing == null) {
                val newId = serverDao.insert(entity.copy(id = 0L))
                if (settingsDataStore.activeServerId.first() == null) {
                    settingsDataStore.setActiveServerId(newId)
                }
                newId
            } else {
                serverDao.update(entity.copy(createdAt = existing.createdAt))
                profile.id
            }
        }
    }

    override suspend fun delete(id: Long) {
        withContext(Dispatchers.IO) {
            serverDao.delete(id)
            if (settingsDataStore.activeServerId.first() == id) {
                settingsDataStore.setActiveServerId(null)
            }
        }
    }

    override suspend fun setActive(id: Long?) {
        settingsDataStore.setActiveServerId(id)
    }

    override suspend fun createGroup(name: String): Long {
        val normalized = name.trim()
        require(normalized.isNotEmpty()) { "Название группы не может быть пустым" }
        require(normalized.length <= 64) { "Название группы слишком длинное (максимум 64 символа)" }
        if (groupDao.countByName(normalized) > 0) {
            throw IllegalArgumentException("Группа с названием «$normalized» уже существует")
        }
        return groupDao.insert(ServerGroupEntity(name = normalized, createdAt = System.currentTimeMillis()))
    }

    override suspend fun deleteGroup(id: Long) {
        withContext(Dispatchers.IO) {
            serverDao.detachGroup(id)
            groupDao.delete(id)
        }
    }

    override suspend fun isEmpty(): Boolean = serverDao.count() == 0

    private fun ServerEntity.toDomain(): ServerProfile {
        val protocol = VpnProtocol.fromStorageName(protocol) ?: VpnProtocol.VLESS
        val decodedConfig = crypto.decrypt(configEncrypted)?.let { codec.decode(it) }
            ?: ProtocolConfig.Raw(format = "unreadable")
        return ServerProfile(
            id = id,
            name = name,
            protocol = protocol,
            host = host,
            port = port,
            config = decodedConfig,
            groupId = groupId,
            subscriptionId = subscriptionId,
            favorite = favorite,
            rawLink = rawLinkEncrypted?.let { crypto.decrypt(it) },
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }
}
