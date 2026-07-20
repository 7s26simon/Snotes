package com.snotes.app

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.snotes.app.data.NoteDatabase
import com.snotes.app.data.NoteRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import android.content.Context

/**
 * Exercises the full note lifecycle against the REAL SQLCipher-encrypted database
 * on-device: create -> read -> trash -> restore -> permanent delete. Passing proves
 * the encrypted data layer (Keystore-wrapped passphrase + SQLCipher + Room) works
 * end to end, since the DB can only be opened with the correctly unwrapped key.
 */
@RunWith(AndroidJUnit4::class)
class NoteDataFlowTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var repo: NoteRepository

    @Before
    fun setUp() = runBlocking {
        repo = NoteRepository.get(context)
        // Start from a clean slate.
        repo.activeNotes.first().forEach { repo.deletePermanently(it.id) }
        repo.emptyTrash()
    }

    @Test
    fun createTrashRestoreDelete() = runBlocking {
        // Create
        repo.upsert(0, "My Title", "Encrypted body content")
        var active = repo.activeNotes.first()
        assertEquals(1, active.size)
        val note = active.first()
        assertEquals("My Title", note.title)
        assertEquals("Encrypted body content", note.body)

        // Move to trash
        repo.moveToTrash(note.id)
        assertTrue(repo.activeNotes.first().isEmpty())
        assertEquals(1, repo.trashedNotes.first().size)

        // Restore
        repo.restore(note.id)
        assertEquals(1, repo.activeNotes.first().size)
        assertTrue(repo.trashedNotes.first().isEmpty())

        // Edit persists
        repo.upsert(note.id, "Updated", "New body")
        val updated = repo.getById(note.id)
        assertEquals("Updated", updated?.title)

        // Permanent delete
        repo.moveToTrash(note.id)
        repo.deletePermanently(note.id)
        assertNull(repo.getById(note.id))
        assertTrue(repo.trashedNotes.first().isEmpty())
    }

    @Test
    fun secureDeleteLeavesNoFreePages() = runBlocking {
        // Create a note holding sensitive content, then permanently (securely) delete it.
        repo.upsert(0, "marker-title", "sensitive-secret-body-content")
        val id = repo.activeNotes.first().first().id
        repo.moveToTrash(id)
        repo.deletePermanently(id)

        // After the random-overwrite + VACUUM, the database must contain zero free
        // pages — so no freed page holds the deleted note's residual (encrypted) data.
        val db = NoteDatabase.get(context).openHelper.writableDatabase
        db.query("PRAGMA freelist_count").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Vacuumed DB should have no free pages", 0, c.getInt(0))
        }
        assertNull(repo.getById(id))
    }

    @Test
    fun databaseFileIsEncryptedAtRest() {
        // Touch the DB so it exists on disk.
        NoteDatabase.get(context).openHelper.writableDatabase
        val dbFile = context.getDatabasePath("snotes.db")
        assertTrue("DB file should exist", dbFile.exists())

        val header = ByteArray(16)
        dbFile.inputStream().use { it.read(header) }
        val headerText = String(header, Charsets.US_ASCII)
        // A plaintext SQLite DB begins with "SQLite format 3". An encrypted
        // SQLCipher DB must NOT, since even the header is encrypted.
        assertTrue(
            "Database header must not be plaintext SQLite",
            !headerText.startsWith("SQLite format 3")
        )
    }
}
