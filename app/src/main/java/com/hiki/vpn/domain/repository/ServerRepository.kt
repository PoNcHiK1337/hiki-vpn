package com.hiki.vpn.domain.repository

import com.hiki.vpn.domain.model.ServerGroup
import com.hiki.vpn.domain.model.ServerProfile
import kotlinx.coroutines.flow.Flow

interface ServerRepository {
    fun observeServers(): Flow<List<ServerProfile>>
    fun observeActiveServer(): Flow<ServerProfile?>
    fun observeGroups(): Flow<List<ServerGroup>>

    suspend fun getById(id: Long): ServerProfile?
    suspend fun getActive(): ServerProfile?
    suspend fun save(profile: ServerProfile): Long
    suspend fun delete(id: Long)
    suspend fun setActive(id: Long?)
    suspend fun createGroup(name: String): Long
    suspend fun deleteGroup(id: Long)
    suspend fun isEmpty(): Boolean
}
