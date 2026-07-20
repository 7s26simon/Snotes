package com.snotes.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.snotes.app.data.Note
import com.snotes.app.data.NoteRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class NotesViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = NoteRepository.get(app)

    val activeNotes: StateFlow<List<Note>> = repo.activeNotes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val trashedNotes: StateFlow<List<Note>> = repo.trashedNotes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun moveToTrash(id: Long) = viewModelScope.launch { repo.moveToTrash(id) }

    fun moveToTrash(ids: List<Long>) = viewModelScope.launch { repo.moveToTrash(ids) }

    fun restore(id: Long) = viewModelScope.launch { repo.restore(id) }

    fun deletePermanently(id: Long) = viewModelScope.launch { repo.deletePermanently(id) }

    fun emptyTrash() = viewModelScope.launch { repo.emptyTrash() }
}
