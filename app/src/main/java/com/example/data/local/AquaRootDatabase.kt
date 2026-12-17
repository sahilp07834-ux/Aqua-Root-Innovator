package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface AquaRootDao {
    @Query("SELECT * FROM activity_logs ORDER BY timestampMs DESC LIMIT 30")
    fun observeActivityLogs(): Flow<List<ActivityLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertActivityLog(log: ActivityLogEntity)

    @Query("DELETE FROM activity_logs")
    suspend fun clearActivityLogs()

    @Query("SELECT * FROM orders ORDER BY createdAtMs DESC")
    fun observeOrders(): Flow<List<OrderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrder(order: OrderEntity)
}

@Database(
    entities = [ActivityLogEntity::class, OrderEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AquaRootDatabase : RoomDatabase() {
    abstract fun dao(): AquaRootDao

    companion object {
        @Volatile
        private var INSTANCE: AquaRootDatabase? = null

        fun getInstance(context: Context): AquaRootDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AquaRootDatabase::class.java,
                    "aqua_root_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
