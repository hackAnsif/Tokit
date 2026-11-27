package com.example.core.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "notes",
    indices = [
        Index(value = ["folderName"]),
        Index(value = ["isPinned"]),
        Index(value = ["updatedAt"]),
    ],
)
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val folderName: String = "General",
    val plainText: String = "",
    val richContentJson: String = "",
    val isPinned: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "note_attachments",
    foreignKeys = [
        ForeignKey(
            entity = NoteEntity::class,
            parentColumns = ["id"],
            childColumns = ["noteId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["noteId"])],
)
data class NoteAttachmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val noteId: Long,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val internalPath: String,
    val addedAt: Long,
)

@Entity(
    tableName = "todo_lists",
    indices = [Index(value = ["updatedAt"])],
)
data class TodoListEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "todo_tasks",
    foreignKeys = [
        ForeignKey(
            entity = TodoListEntity::class,
            parentColumns = ["id"],
            childColumns = ["listId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["listId"]),
        Index(value = ["isCompleted"]),
        Index(value = ["sortOrder"]),
    ],
)
data class TodoTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val listId: Long,
    val title: String,
    val description: String = "",
    val priority: Int = 1, // 0=Low, 1=Medium, 2=High
    val dueDateMillis: Long? = null,
    val isCompleted: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "shopping_lists",
    indices = [Index(value = ["updatedAt"])],
)
data class ShoppingListEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "shopping_items",
    foreignKeys = [
        ForeignKey(
            entity = ShoppingListEntity::class,
            parentColumns = ["id"],
            childColumns = ["listId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["listId"]),
        Index(value = ["isPurchased"]),
    ],
)
data class ShoppingItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val listId: Long,
    val name: String,
    val quantity: String = "1",
    val unit: String = "pcs",
    val isPurchased: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "reminders",
    indices = [
        Index(value = ["triggerAtMillis"]),
        Index(value = ["isDismissed"]),
    ],
)
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val description: String = "",
    val triggerAtMillis: Long,
    val isEnabled: Boolean = true,
    val isDismissed: Boolean = false,
    val requestCode: Int,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "saved_signatures",
    indices = [Index(value = ["updatedAt"])],
)
data class SavedSignatureEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val imagePath: String,
    val strokesJson: String,
    val hasTransparentBg: Boolean = true,
    val createdAt: Long,
    val updatedAt: Long,
)

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY isPinned DESC, updatedAt DESC")
    fun observeAllNotes(): Flow<List<NoteEntity>>

    @Query("SELECT DISTINCT folderName FROM notes ORDER BY folderName ASC")
    fun observeFolders(): Flow<List<String>>

    @Query("SELECT * FROM notes WHERE id = :id LIMIT 1")
    suspend fun getNoteById(id: Long): NoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: NoteEntity): Long

    @Update
    suspend fun updateNote(note: NoteEntity)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteNoteById(id: Long)
}

@Dao
interface NoteAttachmentDao {
    @Query("SELECT * FROM note_attachments WHERE noteId = :noteId ORDER BY addedAt DESC")
    fun observeForNote(noteId: Long): Flow<List<NoteAttachmentEntity>>

    @Query("SELECT * FROM note_attachments WHERE noteId = :noteId")
    suspend fun getForNoteOnce(noteId: Long): List<NoteAttachmentEntity>

    @Query("SELECT * FROM note_attachments")
    fun observeAll(): Flow<List<NoteAttachmentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttachment(attachment: NoteAttachmentEntity): Long

    @Query("DELETE FROM note_attachments WHERE id = :id")
    suspend fun deleteAttachmentById(id: Long)
}

@Dao
interface TodoDao {
    @Query("SELECT * FROM todo_lists ORDER BY updatedAt DESC, id ASC")
    fun observeLists(): Flow<List<TodoListEntity>>

    @Query("SELECT * FROM todo_tasks WHERE listId = :listId ORDER BY isCompleted ASC, sortOrder ASC, updatedAt DESC")
    fun observeTasksForList(listId: Long): Flow<List<TodoTaskEntity>>

    @Query("SELECT * FROM todo_tasks ORDER BY isCompleted ASC, sortOrder ASC, updatedAt DESC")
    fun observeAllTasks(): Flow<List<TodoTaskEntity>>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM todo_tasks WHERE listId = :listId")
    suspend fun nextSortOrder(listId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertList(list: TodoListEntity): Long

    @Update
    suspend fun updateList(list: TodoListEntity)

    @Query("DELETE FROM todo_lists WHERE id = :id")
    suspend fun deleteListById(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: TodoTaskEntity): Long

    @Update
    suspend fun updateTask(task: TodoTaskEntity)

    @Update
    suspend fun updateTasks(tasks: List<TodoTaskEntity>)

    @Query("DELETE FROM todo_tasks WHERE id = :id")
    suspend fun deleteTaskById(id: Long)

    @Transaction
    suspend fun swapTaskOrder(first: TodoTaskEntity, second: TodoTaskEntity) {
        updateTask(first.copy(sortOrder = second.sortOrder, updatedAt = System.currentTimeMillis()))
        updateTask(second.copy(sortOrder = first.sortOrder, updatedAt = System.currentTimeMillis()))
    }
}

@Dao
interface ShoppingDao {
    @Query("SELECT * FROM shopping_lists ORDER BY updatedAt DESC, id ASC")
    fun observeLists(): Flow<List<ShoppingListEntity>>

    @Query("SELECT * FROM shopping_items WHERE listId = :listId ORDER BY isPurchased ASC, sortOrder ASC, id ASC")
    fun observeItemsForList(listId: Long): Flow<List<ShoppingItemEntity>>

    @Query("SELECT * FROM shopping_items ORDER BY isPurchased ASC, sortOrder ASC, id ASC")
    fun observeAllItems(): Flow<List<ShoppingItemEntity>>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM shopping_items WHERE listId = :listId")
    suspend fun nextSortOrder(listId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertList(list: ShoppingListEntity): Long

    @Update
    suspend fun updateList(list: ShoppingListEntity)

    @Query("DELETE FROM shopping_lists WHERE id = :id")
    suspend fun deleteListById(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: ShoppingItemEntity): Long

    @Update
    suspend fun updateItem(item: ShoppingItemEntity)

    @Query("DELETE FROM shopping_items WHERE id = :id")
    suspend fun deleteItemById(id: Long)

    @Query("DELETE FROM shopping_items WHERE listId = :listId AND isPurchased = 1")
    suspend fun clearPurchasedInList(listId: Long)
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders ORDER BY isDismissed ASC, isEnabled DESC, triggerAtMillis ASC")
    fun observeAll(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE isEnabled = 1 AND isDismissed = 0 AND triggerAtMillis > :nowMillis")
    suspend fun getActiveFutureReminders(nowMillis: Long): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ReminderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(reminder: ReminderEntity): Long

    @Update
    suspend fun update(reminder: ReminderEntity)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE reminders SET isDismissed = 1, isEnabled = 0, updatedAt = :nowMillis WHERE id = :id")
    suspend fun markDismissed(id: Long, nowMillis: Long = System.currentTimeMillis())
}

@Dao
interface SavedSignatureDao {
    @Query("SELECT * FROM saved_signatures ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<SavedSignatureEntity>>

    @Query("SELECT * FROM saved_signatures WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): SavedSignatureEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(signature: SavedSignatureEntity): Long

    @Update
    suspend fun update(signature: SavedSignatureEntity)

    @Query("DELETE FROM saved_signatures WHERE id = :id")
    suspend fun deleteById(id: Long)
}
