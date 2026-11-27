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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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
        NoteEntity::class,
        NoteAttachmentEntity::class,
        TodoListEntity::class,
        TodoTaskEntity::class,
        ShoppingListEntity::class,
        ShoppingItemEntity::class,
        ReminderEntity::class,
        SavedSignatureEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class OmniKitDatabase : RoomDatabase() {
    abstract fun toolUsageDao(): ToolUsageDao
    abstract fun operationHistoryDao(): OperationHistoryDao
    abstract fun recentFileDao(): RecentFileDao
    abstract fun noteDao(): NoteDao
    abstract fun noteAttachmentDao(): NoteAttachmentDao
    abstract fun todoDao(): TodoDao
    abstract fun shoppingDao(): ShoppingDao
    abstract fun reminderDao(): ReminderDao
    abstract fun savedSignatureDao(): SavedSignatureDao

    companion object {
        /**
         * Non-destructive migration from v1 to v2.
         * Preserves tool_usage, operation_history, and recent_files untouched.
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `notes` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `folderName` TEXT NOT NULL,
                        `plainText` TEXT NOT NULL,
                        `richContentJson` TEXT NOT NULL,
                        `isPinned` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_folderName` ON `notes` (`folderName`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_isPinned` ON `notes` (`isPinned`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_updatedAt` ON `notes` (`updatedAt`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `note_attachments` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `noteId` INTEGER NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `internalPath` TEXT NOT NULL,
                        `addedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`noteId`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_attachments_noteId` ON `note_attachments` (`noteId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `todo_lists` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_todo_lists_updatedAt` ON `todo_lists` (`updatedAt`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `todo_tasks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `listId` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `priority` INTEGER NOT NULL,
                        `dueDateMillis` INTEGER,
                        `isCompleted` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`listId`) REFERENCES `todo_lists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_todo_tasks_listId` ON `todo_tasks` (`listId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_todo_tasks_isCompleted` ON `todo_tasks` (`isCompleted`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_todo_tasks_sortOrder` ON `todo_tasks` (`sortOrder`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `shopping_lists` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_shopping_lists_updatedAt` ON `shopping_lists` (`updatedAt`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `shopping_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `listId` INTEGER NOT NULL,
                        `name` TEXT NOT NULL,
                        `quantity` TEXT NOT NULL,
                        `unit` TEXT NOT NULL,
                        `isPurchased` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`listId`) REFERENCES `shopping_lists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_shopping_items_listId` ON `shopping_items` (`listId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_shopping_items_isPurchased` ON `shopping_items` (`isPurchased`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `reminders` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `triggerAtMillis` INTEGER NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `isDismissed` INTEGER NOT NULL,
                        `requestCode` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_reminders_triggerAtMillis` ON `reminders` (`triggerAtMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_reminders_isDismissed` ON `reminders` (`isDismissed`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saved_signatures` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `imagePath` TEXT NOT NULL,
                        `strokesJson` TEXT NOT NULL,
                        `hasTransparentBg` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_saved_signatures_updatedAt` ON `saved_signatures` (`updatedAt`)")
            }
        }

        fun build(context: Context): OmniKitDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                OmniKitDatabase::class.java,
                "omnikit_offline.db",
            )
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
