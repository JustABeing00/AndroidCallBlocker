package com.yash.caller.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import android.content.Context
import kotlinx.coroutines.flow.Flow

/** One call that Caller actually blocked. Stored only on this device. */
@Entity(tableName = "blocked_calls")
data class BlockedCallEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "timestamp") val timestamp: Long,
    @ColumnInfo(name = "number") val number: String?,
    @ColumnInfo(name = "reason") val reason: String,
)

@Dao
interface BlockedCallDao {
    @Insert
    suspend fun insert(entity: BlockedCallEntity)

    @Query("SELECT * FROM blocked_calls ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<BlockedCallEntity>>

    @Query("SELECT * FROM blocked_calls ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<BlockedCallEntity>>

    @Query("DELETE FROM blocked_calls")
    suspend fun clear()
}

@Database(entities = [BlockedCallEntity::class], version = 1, exportSchema = false)
abstract class CallerDatabase : RoomDatabase() {

    abstract fun blockedCallDao(): BlockedCallDao

    companion object {
        @Volatile
        private var instance: CallerDatabase? = null

        fun get(context: Context): CallerDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    CallerDatabase::class.java,
                    "caller.db",
                ).build().also { instance = it }
            }
    }
}
