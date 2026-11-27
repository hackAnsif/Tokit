package com.example.feature.organizer

import android.net.Uri
import com.example.core.data.local.NoteAttachmentDao
import com.example.core.data.local.NoteAttachmentEntity
import com.example.core.data.local.NoteDao
import com.example.core.data.local.NoteEntity
import com.example.core.data.local.ReminderDao
import com.example.core.data.local.ReminderEntity
import com.example.core.data.local.ShoppingDao
import com.example.core.data.local.ShoppingItemEntity
import com.example.core.data.local.ShoppingListEntity
import com.example.core.data.local.TodoDao
import com.example.core.data.local.TodoListEntity
import com.example.core.data.local.TodoTaskEntity
import com.example.feature.organizer.reminders.ReminderScheduler
import com.example.feature.organizer.richtext.RichDocument
import com.example.feature.organizer.richtext.RichDocumentCodec
import kotlinx.coroutines.flow.Flow
import kotlin.math.abs

class OrganizerRepository(
    private val noteDao: NoteDao,
    private val noteAttachmentDao: NoteAttachmentDao,
    private val todoDao: TodoDao,
    private val shoppingDao: ShoppingDao,
    private val reminderDao: ReminderDao,
    val attachmentHelper: AttachmentHelper,
    val reminderScheduler: ReminderScheduler,
) {
    // ---- Rich Notes ----
    fun observeAllNotes(): Flow<List<NoteEntity>> = noteDao.observeAllNotes()
    fun observeFolders(): Flow<List<String>> = noteDao.observeFolders()
    fun observeAttachmentsForNote(noteId: Long): Flow<List<NoteAttachmentEntity>> =
        noteAttachmentDao.observeForNote(noteId)

    suspend fun getNoteById(id: Long): NoteEntity? = noteDao.getNoteById(id)

    suspend fun createEmptyNote(folderName: String = "General"): NoteEntity {
        val now = System.currentTimeMillis()
        val cleanFolder = folderName.trim().ifEmpty { "General" }
        val doc = RichDocument()
        val entity = NoteEntity(
            title = "",
            folderName = cleanFolder,
            plainText = "",
            richContentJson = RichDocumentCodec.encode(doc),
            isPinned = false,
            createdAt = now,
            updatedAt = now,
        )
        val id = noteDao.insertNote(entity)
        return entity.copy(id = id)
    }

    suspend fun saveNote(
        noteId: Long?,
        title: String,
        folderName: String,
        document: RichDocument,
        isPinned: Boolean,
        createdAt: Long? = null,
    ): NoteEntity {
        val now = System.currentTimeMillis()
        val existing = noteId?.let { noteDao.getNoteById(it) }
        val cleanFolder = folderName.trim().ifEmpty { "General" }
        val json = RichDocumentCodec.encode(document)
        return if (existing != null) {
            val updated = existing.copy(
                title = title,
                folderName = cleanFolder,
                plainText = document.text,
                richContentJson = json,
                isPinned = isPinned,
                updatedAt = now,
            )
            noteDao.updateNote(updated)
            updated
        } else {
            val entity = NoteEntity(
                title = title,
                folderName = cleanFolder,
                plainText = document.text,
                richContentJson = json,
                isPinned = isPinned,
                createdAt = createdAt ?: now,
                updatedAt = now,
            )
            val id = noteDao.insertNote(entity)
            entity.copy(id = id)
        }
    }

    suspend fun togglePinNote(note: NoteEntity) {
        noteDao.updateNote(
            note.copy(
                isPinned = !note.isPinned,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun duplicateNote(note: NoteEntity): NoteEntity {
        val now = System.currentTimeMillis()
        val copyTitle = if (note.title.isBlank()) "Untitled Note (Copy)" else "${note.title} (Copy)"
        val copy = NoteEntity(
            title = copyTitle,
            folderName = note.folderName,
            plainText = note.plainText,
            richContentJson = note.richContentJson,
            isPinned = false,
            createdAt = now,
            updatedAt = now,
        )
        val id = noteDao.insertNote(copy)
        return copy.copy(id = id)
    }

    suspend fun deleteNote(noteId: Long) {
        val attachments = noteAttachmentDao.getForNoteOnce(noteId)
        attachments.forEach { attachmentHelper.deleteAttachmentFile(it.internalPath) }
        attachmentHelper.deleteNoteAttachmentFolder(noteId)
        noteDao.deleteNoteById(noteId)
    }

    suspend fun addAttachments(noteId: Long, uris: List<Uri>): List<NoteAttachmentEntity> {
        val added = mutableListOf<NoteAttachmentEntity>()
        uris.forEach { uri ->
            val entity = attachmentHelper.copyUriToPrivateAttachment(noteId, uri)
            val id = noteAttachmentDao.insertAttachment(entity)
            added.add(entity.copy(id = id))
        }
        return added
    }

    suspend fun removeAttachment(attachment: NoteAttachmentEntity) {
        noteAttachmentDao.deleteAttachmentById(attachment.id)
        attachmentHelper.deleteAttachmentFile(attachment.internalPath)
    }

    // ---- To-Do Lists ----
    fun observeTodoLists(): Flow<List<TodoListEntity>> = todoDao.observeLists()
    fun observeAllTodoTasks(): Flow<List<TodoTaskEntity>> = todoDao.observeAllTasks()

    suspend fun createTodoList(name: String): TodoListEntity {
        val now = System.currentTimeMillis()
        val entity = TodoListEntity(name = name.trim().ifEmpty { "Tasks" }, createdAt = now, updatedAt = now)
        val id = todoDao.insertList(entity)
        return entity.copy(id = id)
    }

    suspend fun renameTodoList(list: TodoListEntity, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        todoDao.updateList(list.copy(name = clean, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteTodoList(listId: Long) {
        todoDao.deleteListById(listId)
    }

    suspend fun addTodoTask(
        listId: Long,
        title: String,
        description: String,
        priority: Int,
        dueDateMillis: Long?,
    ): Long {
        val now = System.currentTimeMillis()
        val sortOrder = todoDao.nextSortOrder(listId)
        val task = TodoTaskEntity(
            listId = listId,
            title = title.trim(),
            description = description.trim(),
            priority = priority.coerceIn(0, 2),
            dueDateMillis = dueDateMillis,
            isCompleted = false,
            sortOrder = sortOrder,
            createdAt = now,
            updatedAt = now,
        )
        return todoDao.insertTask(task)
    }

    suspend fun updateTodoTask(task: TodoTaskEntity) {
        todoDao.updateTask(task.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun toggleTodoTaskCompleted(task: TodoTaskEntity) {
        todoDao.updateTask(
            task.copy(
                isCompleted = !task.isCompleted,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun swapTodoTaskOrder(first: TodoTaskEntity, second: TodoTaskEntity) {
        todoDao.swapTaskOrder(first, second)
    }

    suspend fun deleteTodoTask(taskId: Long) {
        todoDao.deleteTaskById(taskId)
    }

    // ---- Shopping Lists ----
    fun observeShoppingLists(): Flow<List<ShoppingListEntity>> = shoppingDao.observeLists()
    fun observeAllShoppingItems(): Flow<List<ShoppingItemEntity>> = shoppingDao.observeAllItems()

    suspend fun createShoppingList(name: String): ShoppingListEntity {
        val now = System.currentTimeMillis()
        val entity = ShoppingListEntity(name = name.trim().ifEmpty { "Groceries" }, createdAt = now, updatedAt = now)
        val id = shoppingDao.insertList(entity)
        return entity.copy(id = id)
    }

    suspend fun renameShoppingList(list: ShoppingListEntity, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        shoppingDao.updateList(list.copy(name = clean, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteShoppingList(listId: Long) {
        shoppingDao.deleteListById(listId)
    }

    suspend fun addShoppingItem(
        listId: Long,
        name: String,
        quantity: String,
        unit: String,
    ): Long {
        val now = System.currentTimeMillis()
        val sortOrder = shoppingDao.nextSortOrder(listId)
        val item = ShoppingItemEntity(
            listId = listId,
            name = name.trim(),
            quantity = quantity.trim().ifEmpty { "1" },
            unit = unit.trim().ifEmpty { "pcs" },
            isPurchased = false,
            sortOrder = sortOrder,
            createdAt = now,
            updatedAt = now,
        )
        return shoppingDao.insertItem(item)
    }

    suspend fun updateShoppingItem(item: ShoppingItemEntity) {
        shoppingDao.updateItem(item.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun toggleShoppingItemPurchased(item: ShoppingItemEntity) {
        shoppingDao.updateItem(
            item.copy(
                isPurchased = !item.isPurchased,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun deleteShoppingItem(itemId: Long) {
        shoppingDao.deleteItemById(itemId)
    }

    suspend fun clearPurchasedItems(listId: Long) {
        shoppingDao.clearPurchasedInList(listId)
    }

    // ---- Offline Reminders ----
    fun observeReminders(): Flow<List<ReminderEntity>> = reminderDao.observeAll()

    suspend fun createOrUpdateReminder(
        existing: ReminderEntity? = null,
        title: String,
        description: String,
        triggerAtMillis: Long,
        isEnabled: Boolean = true,
    ): ReminderEntity {
        val now = System.currentTimeMillis()
        val reqCode = existing?.requestCode ?: (abs((now xor title.hashCode().toLong()).toInt()) % 1_000_000 + 10_000)
        val entity = if (existing != null) {
            existing.copy(
                title = title.trim(),
                description = description.trim(),
                triggerAtMillis = triggerAtMillis,
                isEnabled = isEnabled,
                isDismissed = false,
                updatedAt = now,
            )
        } else {
            ReminderEntity(
                title = title.trim(),
                description = description.trim(),
                triggerAtMillis = triggerAtMillis,
                isEnabled = isEnabled,
                isDismissed = false,
                requestCode = reqCode,
                createdAt = now,
                updatedAt = now,
            )
        }
        val id = if (existing != null) {
            reminderDao.update(entity)
            existing.id
        } else {
            reminderDao.insert(entity)
        }
        val persisted = entity.copy(id = id)
        if (persisted.isEnabled) {
            reminderScheduler.schedule(persisted)
        } else {
            reminderScheduler.cancel(persisted)
        }
        return persisted
    }

    suspend fun toggleReminderEnabled(reminder: ReminderEntity) {
        val nextEnabled = !reminder.isEnabled
        val updated = reminder.copy(
            isEnabled = nextEnabled,
            isDismissed = if (nextEnabled) false else reminder.isDismissed,
            updatedAt = System.currentTimeMillis(),
        )
        reminderDao.update(updated)
        if (nextEnabled) {
            reminderScheduler.schedule(updated)
        } else {
            reminderScheduler.cancel(updated)
        }
    }

    suspend fun dismissReminder(reminder: ReminderEntity) {
        val updated = reminder.copy(
            isDismissed = true,
            isEnabled = false,
            updatedAt = System.currentTimeMillis(),
        )
        reminderDao.update(updated)
        reminderScheduler.cancel(updated)
    }

    suspend fun deleteReminder(reminder: ReminderEntity) {
        reminderScheduler.cancel(reminder)
        reminderDao.deleteById(reminder.id)
    }
}
