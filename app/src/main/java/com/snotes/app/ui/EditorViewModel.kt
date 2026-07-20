package com.snotes.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.snotes.app.data.NoteRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class EditorState(
    val id: Long = 0,
    val title: String = "",
    /** The note body as Markdown, used to seed the rich-text editor once on load. */
    val body: String = "",
    val loaded: Boolean = false
)

class EditorViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = NoteRepository.get(app)

    private val _state = MutableStateFlow(EditorState())
    val state: StateFlow<EditorState> = _state.asStateFlow()

    fun load(noteId: Long) {
        if (_state.value.loaded && _state.value.id == noteId) return
        if (noteId == 0L) {
            _state.value = EditorState(loaded = true)
            return
        }
        viewModelScope.launch {
            val note = repo.getById(noteId)
            _state.value = if (note != null) {
                EditorState(note.id, note.title, note.body, loaded = true)
            } else {
                EditorState(loaded = true)
            }
        }
    }

    fun onTitleChange(value: String) {
        _state.value = _state.value.copy(title = value)
    }

    /**
     * Persists the current title and the supplied body Markdown. Skips saving when the
     * note is entirely empty. Reports whether anything was written via [onResult].
     */
    fun save(bodyMarkdown: String, onResult: (saved: Boolean) -> Unit = {}) {
        val title = _state.value.title.trim()
        val body = bodyMarkdown.trim()
        if (title.isBlank() && body.isBlank()) {
            onResult(false)
            return
        }
        viewModelScope.launch {
            val newId = repo.upsert(_state.value.id, title, body)
            _state.value = _state.value.copy(id = newId)
            onResult(true)
        }
    }

    fun moveToTrash(onDone: () -> Unit) {
        val id = _state.value.id
        if (id == 0L) {
            onDone()
            return
        }
        viewModelScope.launch {
            repo.moveToTrash(id)
            onDone()
        }
    }
}
