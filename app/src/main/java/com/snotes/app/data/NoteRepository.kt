package com.snotes.app.data

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.security.SecureRandom

class NoteRepository private constructor(private val db: NoteDatabase) {

    private val dao: NoteDao = db.noteDao()
    private val secureRandom = SecureRandom()

    val activeNotes: Flow<List<Note>> = dao.observeActive()
    val trashedNotes: Flow<List<Note>> = dao.observeTrashed()

    suspend fun getById(id: Long): Note? = dao.getById(id)

    /** Inserts a new note or updates an existing one, returning its id. */
    suspend fun upsert(id: Long, title: String, body: String): Long {
        val now = System.currentTimeMillis()
        return if (id == 0L) {
            dao.insert(Note(title = title, body = body, createdAt = now, updatedAt = now))
        } else {
            val existing = dao.getById(id) ?: return id
            dao.update(existing.copy(title = title, body = body, updatedAt = now))
            id
        }
    }

    suspend fun moveToTrash(id: Long) = dao.setDeletedAt(id, System.currentTimeMillis())

    /** Moves several notes to the trash in one step. */
    suspend fun moveToTrash(ids: List<Long>) {
        if (ids.isEmpty()) return
        dao.setDeletedAtForIds(ids, System.currentTimeMillis())
    }

    suspend fun restore(id: Long) = dao.setDeletedAt(id, null)

    /**
     * Permanently and irrecoverably deletes a note: its plaintext is overwritten with
     * random data (several passes), the row is removed, and the database file is
     * rebuilt so no residual ciphertext remains in freed pages.
     */
    suspend fun deletePermanently(id: Long) = withContext(Dispatchers.IO) {
        val note = dao.getById(id) ?: return@withContext
        overwriteThenForget(listOf(note))
    }

    /** Securely wipes and removes every note currently in the trash. */
    suspend fun emptyTrash() = withContext(Dispatchers.IO) {
        val trashed = dao.getTrashedOnce()
        if (trashed.isEmpty()) return@withContext
        overwriteThenForget(trashed)
    }

    private suspend fun overwriteThenForget(notes: List<Note>) {
        // 1. Overwrite each note's plaintext with random data of comparable size,
        //    committing multiple passes so the latest on-disk version holds no real data.
        repeat(OVERWRITE_PASSES) {
            for (note in notes) {
                dao.overwriteContent(
                    id = note.id,
                    title = randomText(note.title.length + 16),
                    body = randomText(note.body.length + 64)
                )
            }
        }
        // 2. Remove the rows.
        for (note in notes) dao.deletePermanently(note.id)
        // 3. Rebuild the file to purge any freed pages holding residual ciphertext.
        db.purgeFreePages()
    }

    private fun randomText(length: Int): String {
        val bytes = ByteArray(length)
        secureRandom.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.NO_WRAP).take(length)
    }

    companion object {
        private const val OVERWRITE_PASSES = 3

        @Volatile
        private var INSTANCE: NoteRepository? = null

        fun get(context: Context): NoteRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: NoteRepository(NoteDatabase.get(context)).also { INSTANCE = it }
            }
        }
    }
}
