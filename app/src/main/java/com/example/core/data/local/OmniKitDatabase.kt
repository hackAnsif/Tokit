package com.example.core.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "tool_usage")
data class ToolUsageEntity(
    @PrimaryKey val toolId: String,
    val isFavorite: Boolean = false,
    val useCount: Int = 0,
    val lastUsedAt: Long = 0L,
)

@Entity(tableName = "operation_history")
data class OperationHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val toolId: String,
    val toolTitle: String,
    val categoryName: String,
    val summary: String,
    val outputName: String?,
    val outputSizeBytes: Long?,
    val timestamp: Long,
)

@Entity(tableName = "recent_files")
data class RecentFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val displayName: String,
    val uriString: String,
    val mimeType: String,
    val sizeBytes: Long,
    val lastOpenedAt: Long,
)

@Dao
interface ToolUsageDao {
    @Query("SELECT * FROM tool_usage")
    fun observeAllUsage(): Flow<List<ToolUsageEntity>>

    @Query("SELECT * FROM tool_usage WHERE isFavorite = 1 ORDER BY lastUsedAt DESC, toolId ASC")
    fun observeFavorites(): Flow<List<ToolUsageEntity>>

    @Query("SELECT * FROM tool_usage WHERE useCount > 0 ORDER BY useCount DESC, lastUsedAt DESC LIMIT :limit")
    fun observeFrequentlyUsed(limit: Int = 6): Flow<List<ToolUsageEntity>>

    @Query("SELECT * FROM tool_usage WHERE toolId = :toolId LIMIT 1")
    suspend fun getUsage(toolId: String): ToolUsageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(usage: ToolUsageEntity)
}

@Dao
interface OperationHistoryDao {
    @Query("SELECT * FROM operation_history ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<OperationHistoryEntity>>

    @Query("SELECT * FROM operation_history ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int = 5): Flow<List<OperationHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: OperationHistoryEntity)

    @Query("DELETE FROM operation_history")
    suspend fun clearAll()
}

@Dao
interface RecentFileDao {
    @Query("SELECT * FROM recent_files ORDER BY lastOpenedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 6): Flow<List<RecentFileEntity>>

    @Query("DELETE FROM recent_files WHERE uriString = :uriString")
    suspend fun deleteByUri(uriString: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(file: RecentFileEntity)

    @Query("DELETE FROM recent_files")
    suspend fun clearAll()
}

@Database(
    entities = [
        ToolUsageEntity::class,
        OperationHistoryEntity::class,
        RecentFileEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class OmniKitDatabase : RoomDatabase() {
    abstract fun toolUsageDao(): ToolUsageDao
    abstract fun operationHistoryDao(): OperationHistoryDao
    abstract fun recentFileDao(): RecentFileDao

    companion object {
        fun build(context: Context): OmniKitDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                OmniKitDatabase::class.java,
                "omnikit_offline.db",
            ).build()
    }
}
