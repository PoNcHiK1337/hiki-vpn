package com.hiki.vpn.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.hiki.vpn.data.local.entity.ServerEntity
import com.hiki.vpn.data.local.entity.ServerGroupEntity
import com.hiki.vpn.data.local.entity.SubscriptionEntity
import com.hiki.vpn.data.local.entity.TrafficStatEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ServerDao {
    @Query(
        "SELECT * FROM servers ORDER BY favorite DESC, " +
            "CASE WHEN name = '' THEN host ELSE name END COLLATE NOCASE ASC",
    )
    fun observeAll(): Flow<List<ServerEntity>>

    @Query("SELECT * FROM servers WHERE id = :id")
    suspend fun getById(id: Long): ServerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ServerEntity): Long

    @Update
    suspend fun update(entity: ServerEntity)

    @Query("DELETE FROM servers WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT COUNT(*) FROM servers")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM servers WHERE subscriptionId = :subscriptionId")
    fun observeCountBySubscription(subscriptionId: Long): Flow<Int>

    @Query("UPDATE servers SET groupId = NULL WHERE groupId = :groupId")
    suspend fun detachGroup(groupId: Long)

    @Query("UPDATE servers SET subscriptionId = NULL WHERE subscriptionId = :subscriptionId")
    suspend fun detachSubscription(subscriptionId: Long)
}

@Dao
interface ServerGroupDao {
    @Query("SELECT * FROM server_groups ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<ServerGroupEntity>>

    @Query("SELECT COUNT(*) FROM server_groups WHERE name = :name COLLATE NOCASE")
    suspend fun countByName(name: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: ServerGroupEntity): Long

    @Query("DELETE FROM server_groups WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface SubscriptionDao {
    @Query("SELECT * FROM subscriptions ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscriptions WHERE id = :id")
    suspend fun getById(id: Long): SubscriptionEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: SubscriptionEntity): Long

    @Update
    suspend fun update(entity: SubscriptionEntity)

    @Query("DELETE FROM subscriptions WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface StatsDao {
    @Insert
    suspend fun insert(entity: TrafficStatEntity): Long

    @Query("SELECT * FROM traffic_stats ORDER BY recordedAt DESC")
    fun observeAll(): Flow<List<TrafficStatEntity>>

    @Query("SELECT COUNT(*) FROM traffic_stats")
    suspend fun count(): Int
}
