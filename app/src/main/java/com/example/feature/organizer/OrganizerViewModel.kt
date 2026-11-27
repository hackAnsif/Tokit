package com.example.feature.organizer

import android.content.Context
import android.net.Uri
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.data.local.NoteAttachmentEntity
import com.example.core.data.local.NoteEntity
import com.example.core.data.local.ReminderEntity
import com.example.core.data.local.ShoppingItemEntity
import com.example.core.data.local.ShoppingListEntity
import com.example.core.data.local.TodoListEntity
import com.example.core.data.local.TodoTaskEntity
import com.example.core.data.repository.ToolboxRepository
import com.example.core.model.ToolCategoryId
import com.example.core.storage.StorageHelper
import com.example.feature.organizer.richtext.NoteExporter
import com.example.feature.organizer.richtext.RichAlignment
import com.example.feature.organizer.richtext.RichDocument
import com.example.feature.organizer.richtext.RichDocumentCodec
import com.example.feature.organizer.richtext.RichFontFamily
import com.example.feature.organizer.richtext.RichHeading
import com.example.feature.organizer.richtext.RichTextEngine
import com.example.feature.organizer.richtext.TypingFormat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

enum class TodoSortMode(val label: String) {
    MANUAL("Custom Order"),
    PRIORITY("Priority"),
    DUE_DATE("Due Date"),
    TITLE("Title A–Z"),
}

private data class RichSnapshot(
    val document: RichDocument,
    val selection: TextRange,
)

data class NoteEditorState(
    val noteId: Long? = null,
    val title: String = "",
    val folderName: String = "General",
    val isPinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val document: RichDocument = RichDocument(),
    val textFieldValue: TextFieldValue = TextFieldValue(""),
    val typingFormat: TypingFormat = TypingFormat(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val saveStatus: String = "Saved",
)

@OptIn(ExperimentalCoroutinesApi::class)
class OrganizerViewModel(
    private val context: Context,
    val repository: OrganizerRepository,
    private val storageHelper: StorageHelper,
    private val toolboxRepository: ToolboxRepository,
) : ViewModel() {

    val notes: StateFlow<List<NoteEntity>> = repository.observeAllNotes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val folders: StateFlow<List<String>> = repository.observeFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val todoLists: StateFlow<List<TodoListEntity>> = repository.observeTodoLists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val todoTasks: StateFlow<List<TodoTaskEntity>> = repository.observeAllTodoTasks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val shoppingLists: StateFlow<List<ShoppingListEntity>> = repository.observeShoppingLists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val shoppingItems: StateFlow<List<ShoppingItemEntity>> = repository.observeAllShoppingItems()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val reminders: StateFlow<List<ReminderEntity>> = repository.observeReminders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _editorState = MutableStateFlow(NoteEditorState())
    val editorState: StateFlow<NoteEditorState> = _editorState.asStateFlow()

    val currentNoteAttachments: StateFlow<List<NoteAttachmentEntity>> = _editorState
        .flatMapLatest { st ->
            val id = st.noteId
            if (id != null && id > 0L) repository.observeAttachmentsForNote(id) else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val undoStack = ArrayDeque<RichSnapshot>()
    private val redoStack = ArrayDeque<RichSnapshot>()
    private var autoSaveJob: Job? = null

    init {
        viewModelScope.launch {
            // Ensure default lists exist on first launch for smooth zero-friction onboarding
            delay(150)
            if (todoLists.value.isEmpty()) {
                repository.createTodoList("Personal Tasks")
            }
            if (shoppingLists.value.isEmpty()) {
                repository.createShoppingList("Groceries")
            }
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun postMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    // =========================================================================
    // RICH NOTES & EDITOR
    // =========================================================================

    fun openNewNote(defaultFolder: String = "General") {
        autoSaveJob?.cancel()
        undoStack.clear()
        redoStack.clear()
        val now = System.currentTimeMillis()
        _editorState.value = NoteEditorState(
            noteId = null,
            title = "",
            folderName = defaultFolder.ifBlank { "General" },
            isPinned = false,
            createdAt = now,
            updatedAt = now,
            document = RichDocument(),
            textFieldValue = TextFieldValue(""),
            typingFormat = TypingFormat(),
            canUndo = false,
            canRedo = false,
            saveStatus = "New note",
        )
    }

    fun openExistingNote(note: NoteEntity) {
        autoSaveJob?.cancel()
        undoStack.clear()
        redoStack.clear()
        val doc = RichDocumentCodec.decode(note.richContentJson, fallbackPlainText = note.plainText)
        _editorState.value = NoteEditorState(
            noteId = note.id,
            title = note.title,
            folderName = note.folderName,
            isPinned = note.isPinned,
            createdAt = note.createdAt,
            updatedAt = note.updatedAt,
            document = doc,
            textFieldValue = TextFieldValue(doc.text, TextRange(doc.text.length)),
            typingFormat = TypingFormat(),
            canUndo = false,
            canRedo = false,
            saveStatus = "Saved",
        )
    }

    fun updateNoteTitle(title: String) {
        _editorState.update { it.copy(title = title, saveStatus = "Saving…") }
        scheduleAutoSave()
    }

    fun updateNoteFolder(folder: String) {
        _editorState.update { it.copy(folderName = folder.trim().ifEmpty { "General" }, saveStatus = "Saving…") }
        scheduleAutoSave()
    }

    fun toggleCurrentNotePinned() {
        _editorState.update { it.copy(isPinned = !it.isPinned, saveStatus = "Saving…") }
        scheduleAutoSave()
    }

    fun onEditorValueChange(newValue: TextFieldValue) {
        val current = _editorState.value
        val oldText = current.document.text
        val newText = newValue.text
        if (oldText == newText) {
            // Selection/cursor changed only: update active typing format at cursor
            val resolved = if (newValue.selection.collapsed) {
                RichTextEngine.resolveTypingFormatAtCursor(current.document, newValue.selection.start)
            } else {
                current.typingFormat
            }
            _editorState.update { it.copy(textFieldValue = newValue, typingFormat = resolved) }
            return
        }

        pushUndoSnapshot(current)
        val updatedDoc = RichTextEngine.applyTextEdit(current.document, newText, current.typingFormat)
        _editorState.update {
            it.copy(
                document = updatedDoc,
                textFieldValue = newValue,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                saveStatus = "Saving…",
            )
        }
        scheduleAutoSave()
    }

    fun undoEdit() {
        val prev = undoStack.removeLastOrNull() ?: return
        val current = _editorState.value
        redoStack.addLast(RichSnapshot(current.document, current.textFieldValue.selection))
        val safeStart = prev.selection.start.coerceIn(0, prev.document.text.length)
        val safeEnd = prev.selection.end.coerceIn(0, prev.document.text.length)
        _editorState.update {
            it.copy(
                document = prev.document,
                textFieldValue = TextFieldValue(prev.document.text, TextRange(safeStart, safeEnd)),
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                saveStatus = "Saving…",
            )
        }
        scheduleAutoSave()
    }

    fun redoEdit() {
        val next = redoStack.removeLastOrNull() ?: return
        val current = _editorState.value
        undoStack.addLast(RichSnapshot(current.document, current.textFieldValue.selection))
        val safeStart = next.selection.start.coerceIn(0, next.document.text.length)
        val safeEnd = next.selection.end.coerceIn(0, next.document.text.length)
        _editorState.update {
            it.copy(
                document = next.document,
                textFieldValue = TextFieldValue(next.document.text, TextRange(safeStart, safeEnd)),
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                saveStatus = "Saving…",
            )
        }
        scheduleAutoSave()
    }

    fun toggleBold() = applyInlineOrTypingTransform(
        typingUpdater = { it.copy(bold = !it.bold) },
        docTransform = { doc, s, e -> RichTextEngine.toggleBold(doc, s, e) },
    )

    fun toggleItalic() = applyInlineOrTypingTransform(
        typingUpdater = { it.copy(italic = !it.italic) },
        docTransform = { doc, s, e -> RichTextEngine.toggleItalic(doc, s, e) },
    )

    fun toggleUnderline() = applyInlineOrTypingTransform(
        typingUpdater = { it.copy(underline = !it.underline) },
        docTransform = { doc, s, e -> RichTextEngine.toggleUnderline(doc, s, e) },
    )

    fun toggleStrikethrough() = applyInlineOrTypingTransform(
        typingUpdater = { it.copy(strikethrough = !it.strikethrough) },
        docTransform = { doc, s, e -> RichTextEngine.toggleStrikethrough(doc, s, e) },
    )

    fun setSelectionFontSize(sizeSp: Int) {
        val cur = _editorState.value
        val lo = min(cur.textFieldValue.selection.start, cur.textFieldValue.selection.end)
        val hi = max(cur.textFieldValue.selection.start, cur.textFieldValue.selection.end)
        pushUndoSnapshot(cur)
        if (hi > lo) {
            val nextDoc = RichTextEngine.setSpanFontSize(cur.document, lo, hi, sizeSp)
            commitDocTransform(nextDoc)
        } else {
            val nextDoc = cur.document.copy(defaultFontSizeSp = sizeSp.coerceIn(12, 32))
            _editorState.update {
                it.copy(
                    document = nextDoc,
                    typingFormat = it.typingFormat.copy(fontSizeSp = sizeSp),
                    canUndo = undoStack.isNotEmpty(),
                    canRedo = redoStack.isNotEmpty(),
                    saveStatus = "Saving…",
                )
            }
            scheduleAutoSave()
        }
    }

    fun setFontFamily(family: RichFontFamily) {
        val cur = _editorState.value
        pushUndoSnapshot(cur)
        commitDocTransform(cur.document.copy(defaultFontFamily = family))
    }

    fun setLineSpacing(multiplier: Float) {
        val cur = _editorState.value
        pushUndoSnapshot(cur)
        commitDocTransform(cur.document.copy(defaultLineSpacing = multiplier.coerceIn(1.0f, 2.5f)))
    }

    fun setTextColor(colorArgb: Int?) = applyInlineOrTypingTransform(
        typingUpdater = { it.copy(textColorArgb = colorArgb) },
        docTransform = { doc, s, e -> RichTextEngine.setSpanTextColor(doc, s, e, colorArgb) },
    )

    fun setHighlightColor(colorArgb: Int?) = applyInlineOrTypingTransform(
        typingUpdater = { it.copy(highlightColorArgb = colorArgb) },
        docTransform = { doc, s, e -> RichTextEngine.setSpanHighlightColor(doc, s, e, colorArgb) },
    )

    fun setHeading(heading: RichHeading) {
        val cur = _editorState.value
        pushUndoSnapshot(cur)
        val sel = cur.textFieldValue.selection
        commitDocTransform(RichTextEngine.setHeadingForSelection(cur.document, sel.start, sel.end, heading))
    }

    fun setAlignment(alignment: RichAlignment) {
        val cur = _editorState.value
        pushUndoSnapshot(cur)
        val sel = cur.textFieldValue.selection
        commitDocTransform(RichTextEngine.setAlignmentForSelection(cur.document, sel.start, sel.end, alignment))
    }

    fun adjustIndent(delta: Int) {
        val cur = _editorState.value
        pushUndoSnapshot(cur)
        val sel = cur.textFieldValue.selection
        commitDocTransform(RichTextEngine.adjustIndentForSelection(cur.document, sel.start, sel.end, delta))
    }

    fun toggleBulletList() {
        val cur = _editorState.value
        pushUndoSnapshot(cur)
        val sel = cur.textFieldValue.selection
        val (nextDoc, cursorRange) = RichTextEngine.toggleBulletList(cur.document, sel.start, sel.end)
        val newCursor = cursorRange.last.coerceIn(0, nextDoc.text.length)
        _editorState.update {
            it.copy(
                document = nextDoc,
                textFieldValue = TextFieldValue(nextDoc.text, TextRange(newCursor)),
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                saveStatus = "Saving…",
            )
        }
        scheduleAutoSave()
    }

    fun toggleNumberedList() {
        val cur = _editorState.value
        pushUndoSnapshot(cur)
        val sel = cur.textFieldValue.selection
        val (nextDoc, cursorRange) = RichTextEngine.toggleNumberedList(cur.document, sel.start, sel.end)
        val newCursor = cursorRange.last.coerceIn(0, nextDoc.text.length)
        _editorState.update {
            it.copy(
                document = nextDoc,
                textFieldValue = TextFieldValue(nextDoc.text, TextRange(newCursor)),
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                saveStatus = "Saving…",
            )
        }
        scheduleAutoSave()
    }

    fun clearFormatting() {
        val cur = _editorState.value
        pushUndoSnapshot(cur)
        val sel = cur.textFieldValue.selection
        val nextDoc = RichTextEngine.clearFormatting(cur.document, sel.start, sel.end)
        _editorState.update {
            it.copy(
                document = nextDoc,
                typingFormat = TypingFormat(),
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                saveStatus = "Saving…",
            )
        }
        scheduleAutoSave()
    }

    private fun applyInlineOrTypingTransform(
        typingUpdater: (TypingFormat) -> TypingFormat,
        docTransform: (RichDocument, Int, Int) -> RichDocument,
    ) {
        val cur = _editorState.value
        val lo = min(cur.textFieldValue.selection.start, cur.textFieldValue.selection.end)
        val hi = max(cur.textFieldValue.selection.start, cur.textFieldValue.selection.end)
        if (hi > lo) {
            pushUndoSnapshot(cur)
            commitDocTransform(docTransform(cur.document, lo, hi))
        } else {
            _editorState.update { it.copy(typingFormat = typingUpdater(it.typingFormat)) }
        }
    }

    private fun commitDocTransform(nextDoc: RichDocument) {
        _editorState.update {
            it.copy(
                document = nextDoc,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                saveStatus = "Saving…",
            )
        }
        scheduleAutoSave()
    }

    private fun pushUndoSnapshot(state: NoteEditorState) {
        undoStack.addLast(RichSnapshot(state.document, state.textFieldValue.selection))
        if (undoStack.size > 60) undoStack.removeFirst()
        redoStack.clear()
    }

    private fun scheduleAutoSave() {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(450)
            persistCurrentNoteNow()
        }
    }

    fun flushAutoSave() {
        autoSaveJob?.cancel()
        val st = _editorState.value
        // Avoid creating empty untitled blank drafts when user opens "New Note" and hits back immediately
        if (st.noteId == null && st.title.isBlank() && st.document.text.isBlank()) return
        viewModelScope.launch {
            persistCurrentNoteNow()
        }
    }

    private suspend fun persistCurrentNoteNow(): NoteEntity {
        val st = _editorState.value
        val effectiveTitle = st.title.ifBlank {
            st.document.text.lineSequence().firstOrNull { it.isNotBlank() }?.take(48)?.trim().orEmpty()
        }
        val saved = repository.saveNote(
            noteId = st.noteId,
            title = if (st.title.isNotBlank()) st.title else effectiveTitle,
            folderName = st.folderName,
            document = st.document,
            isPinned = st.isPinned,
            createdAt = st.createdAt,
        )
        _editorState.update {
            it.copy(
                noteId = saved.id,
                createdAt = saved.createdAt,
                updatedAt = saved.updatedAt,
                saveStatus = "Saved",
            )
        }
        return saved
    }

    fun attachDocumentsToCurrentNote(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                val note = persistCurrentNoteNow()
                val added = repository.addAttachments(note.id, uris)
                added.size
            }.onSuccess { count ->
                _snackbarMessage.value = "Attached $count file(s) privately to note"
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Failed to attach file"
            }
        }
    }

    fun openAttachmentExternally(attachment: NoteAttachmentEntity) {
        val uri = repository.attachmentHelper.getFileProviderUri(attachment)
        if (!storageHelper.openWithExternalApp(uri, attachment.mimeType)) {
            _snackbarMessage.value = "No app installed to open ${attachment.displayName}"
        }
    }

    fun shareAttachment(attachment: NoteAttachmentEntity) {
        val uri = repository.attachmentHelper.getFileProviderUri(attachment)
        storageHelper.shareUri(uri, attachment.mimeType, "Share ${attachment.displayName}")
    }

    fun removeAttachment(attachment: NoteAttachmentEntity) {
        viewModelScope.launch {
            repository.removeAttachment(attachment)
            _snackbarMessage.value = "Removed attachment"
        }
    }

    fun duplicateCurrentNote() {
        viewModelScope.launch {
            val saved = persistCurrentNoteNow()
            val copy = repository.duplicateNote(saved)
            openExistingNote(copy)
            _snackbarMessage.value = "Duplicated note"
        }
    }

    fun duplicateNoteFromList(note: NoteEntity) {
        viewModelScope.launch {
            repository.duplicateNote(note)
            _snackbarMessage.value = "Duplicated \"${note.title.ifBlank { "Untitled Note" }}\""
        }
    }

    fun togglePinFromList(note: NoteEntity) {
        viewModelScope.launch { repository.togglePinNote(note) }
    }

    fun deleteNoteById(noteId: Long) {
        viewModelScope.launch {
            repository.deleteNote(noteId)
            _snackbarMessage.value = "Note deleted"
        }
    }

    fun shareCurrentNoteAsText() {
        val st = _editorState.value
        val title = st.title.ifBlank { "OMNIKIT Note" }
        val text = NoteExporter.buildPlainTextExport(title, st.folderName, st.document)
        storageHelper.shareText(text, title)
    }

    fun shareCurrentNoteAsPdf() {
        val st = _editorState.value
        viewModelScope.launch {
            runCatching {
                val pdfFile = NoteExporter.buildPdfFile(
                    context = context,
                    title = st.title.ifBlank { "Untitled Note" },
                    folder = st.folderName,
                    doc = st.document,
                    updatedAtMillis = st.updatedAt,
                )
                val uri = storageHelper.getShareUriForTempFile(pdfFile)
                storageHelper.shareUri(uri, "application/pdf", "Share Note PDF")
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Failed to prepare PDF"
            }
        }
    }

    fun exportCurrentNoteTxt(uri: Uri) {
        val st = _editorState.value
        viewModelScope.launch {
            runCatching {
                val bytes = NoteExporter.exportTxtToUri(context, uri, st.title, st.folderName, st.document)
                toolboxRepository.recordOperation(
                    toolId = "rich_notes",
                    toolTitle = "Export Note TXT",
                    categoryId = ToolCategoryId.NOTES,
                    summary = "Exported ${st.title.ifBlank { "Note" }} to TXT",
                    outputName = "${st.title.ifBlank { "note" }}.txt",
                    outputSizeBytes = bytes,
                )
            }.onSuccess {
                _snackbarMessage.value = "Exported TXT note"
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "TXT export failed"
            }
        }
    }

    fun exportCurrentNoteHtml(uri: Uri) {
        val st = _editorState.value
        viewModelScope.launch {
            runCatching {
                val bytes = NoteExporter.exportHtmlToUri(context, uri, st.title, st.folderName, st.document, st.updatedAt)
                toolboxRepository.recordOperation(
                    toolId = "rich_notes",
                    toolTitle = "Export Note HTML",
                    categoryId = ToolCategoryId.NOTES,
                    summary = "Exported ${st.title.ifBlank { "Note" }} to HTML",
                    outputName = "${st.title.ifBlank { "note" }}.html",
                    outputSizeBytes = bytes,
                )
            }.onSuccess {
                _snackbarMessage.value = "Exported HTML note"
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "HTML export failed"
            }
        }
    }

    fun exportCurrentNotePdf(uri: Uri) {
        val st = _editorState.value
        viewModelScope.launch {
            runCatching {
                val bytes = NoteExporter.exportPdfToUri(context, uri, st.title, st.folderName, st.document, st.updatedAt)
                toolboxRepository.recordOperation(
                    toolId = "rich_notes",
                    toolTitle = "Export Note PDF",
                    categoryId = ToolCategoryId.NOTES,
                    summary = "Exported ${st.title.ifBlank { "Note" }} to PDF",
                    outputName = "${st.title.ifBlank { "note" }}.pdf",
                    outputSizeBytes = bytes,
                )
            }.onSuccess {
                _snackbarMessage.value = "Exported PDF note"
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "PDF export failed"
            }
        }
    }

    // =========================================================================
    // TO-DO LISTS
    // =========================================================================

    fun createTodoList(name: String, onCreated: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val created = repository.createTodoList(name)
            onCreated(created.id)
        }
    }

    fun renameTodoList(list: TodoListEntity, newName: String) {
        viewModelScope.launch { repository.renameTodoList(list, newName) }
    }

    fun deleteTodoList(listId: Long) {
        viewModelScope.launch { repository.deleteTodoList(listId) }
    }

    fun addTodoTask(listId: Long, title: String, description: String, priority: Int, dueDateMillis: Long?) {
        if (title.isBlank()) return
        viewModelScope.launch {
            repository.addTodoTask(listId, title, description, priority, dueDateMillis)
        }
    }

    fun updateTodoTask(task: TodoTaskEntity) {
        viewModelScope.launch { repository.updateTodoTask(task) }
    }

    fun toggleTodoTaskCompleted(task: TodoTaskEntity) {
        viewModelScope.launch { repository.toggleTodoTaskCompleted(task) }
    }

    fun moveTodoTask(tasks: List<TodoTaskEntity>, index: Int, delta: Int) {
        val target = index + delta
        if (index !in tasks.indices || target !in tasks.indices) return
        viewModelScope.launch {
            repository.swapTodoTaskOrder(tasks[index], tasks[target])
        }
    }

    fun deleteTodoTask(taskId: Long) {
        viewModelScope.launch { repository.deleteTodoTask(taskId) }
    }

    // =========================================================================
    // SHOPPING LISTS
    // =========================================================================

    fun createShoppingList(name: String, onCreated: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val created = repository.createShoppingList(name)
            onCreated(created.id)
        }
    }

    fun renameShoppingList(list: ShoppingListEntity, newName: String) {
        viewModelScope.launch { repository.renameShoppingList(list, newName) }
    }

    fun deleteShoppingList(listId: Long) {
        viewModelScope.launch { repository.deleteShoppingList(listId) }
    }

    fun addShoppingItem(listId: Long, name: String, quantity: String, unit: String) {
        if (name.isBlank()) return
        viewModelScope.launch { repository.addShoppingItem(listId, name, quantity, unit) }
    }

    fun updateShoppingItem(item: ShoppingItemEntity) {
        viewModelScope.launch { repository.updateShoppingItem(item) }
    }

    fun toggleShoppingItemPurchased(item: ShoppingItemEntity) {
        viewModelScope.launch { repository.toggleShoppingItemPurchased(item) }
    }

    fun deleteShoppingItem(itemId: Long) {
        viewModelScope.launch { repository.deleteShoppingItem(itemId) }
    }

    fun clearPurchasedItems(listId: Long) {
        viewModelScope.launch { repository.clearPurchasedItems(listId) }
    }

    // =========================================================================
    // OFFLINE REMINDERS
    // =========================================================================

    fun saveReminder(existing: ReminderEntity?, title: String, description: String, triggerAtMillis: Long) {
        if (title.isBlank()) return
        viewModelScope.launch {
            repository.createOrUpdateReminder(
                existing = existing,
                title = title,
                description = description,
                triggerAtMillis = triggerAtMillis,
                isEnabled = true,
            )
            _snackbarMessage.value = "Reminder saved"
        }
    }

    fun toggleReminder(reminder: ReminderEntity) {
        viewModelScope.launch { repository.toggleReminderEnabled(reminder) }
    }

    fun dismissReminder(reminder: ReminderEntity) {
        viewModelScope.launch { repository.dismissReminder(reminder) }
    }

    fun deleteReminder(reminder: ReminderEntity) {
        viewModelScope.launch { repository.deleteReminder(reminder) }
    }

    class Factory(
        private val context: Context,
        private val repository: OrganizerRepository,
        private val storageHelper: StorageHelper,
        private val toolboxRepository: ToolboxRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            OrganizerViewModel(context.applicationContext, repository, storageHelper, toolboxRepository) as T
    }
}
