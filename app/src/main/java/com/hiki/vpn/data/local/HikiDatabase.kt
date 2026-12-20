package com.hiki.vpn.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.hiki.vpn.data.local.dao.ServerDao
import com.hiki.vpn.data.local.dao.ServerGroupDao
import com.hiki.vpn.data.local.dao.StatsDao
import com.hiki.vpn.data.local.dao.SubscriptionDao
import com.hiki.vpn.data.local.entity.ServerEntity
import com.hiki.vpn.data.local.entity.ServerGroupEntity
import com.hiki.vpn.data.local.entity.SubscriptionEntity
import com.hiki.vpn.data.local.entity.TrafficStatEntity

@Database(
    entities = [
        ServerEntity::class,
        ServerGroupEntity::class,
        SubscriptionEntity::class,
        TrafficStatEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class HikiDatabase : RoomDatabase() {
    abstract fun serverDao(): ServerDao
    abstract fun serverGroupDao(): ServerGroupDao
    abstract fun subscriptionDao(): SubscriptionDao
    abstract fun statsDao(): StatsDao

    companion object {
        const val NAME = "hiki.db"

        fun create(context: Context): HikiDatabase =
            Room.databaseBuilder(context.applicationContext, HikiDatabase::class.java, NAME).build()
    }
}
