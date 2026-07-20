package com.snotes.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.snotes.app.security.DatabaseKeyManager
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(entities = [Note::class], version = 1, exportSchema = false)
abstract class NoteDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao

    /**
     * Physically rebuilds the database file so that freed pages (which still hold the
     * ciphertext of any just-deleted rows) are discarded, then truncates the
     * write-ahead log. VACUUM writes a fresh, fully re-encrypted database with no free
     * pages; the checkpoint clears residual data from the WAL. Run off the main thread.
     */
    fun purgeFreePages() {
        val db = openHelper.writableDatabase
        // VACUUM cannot run inside a transaction.
        db.execSQL("VACUUM")
        db.query("PRAGMA wal_checkpoint(TRUNCATE)").close()
    }

    companion object {
        @Volatile
        private var INSTANCE: NoteDatabase? = null

        fun get(context: Context): NoteDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: build(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun build(context: Context): NoteDatabase {
            // Load the SQLCipher native library before opening the database.
            System.loadLibrary("sqlcipher")

            val passphrase = DatabaseKeyManager(context).getOrCreatePassphrase()
            // SupportOpenHelperFactory takes ownership of the passphrase bytes and
            // zeroes them after the database is opened.
            val factory = SupportOpenHelperFactory(passphrase)

            return Room.databaseBuilder(context, NoteDatabase::class.java, "snotes.db")
                .openHelperFactory(factory)
                .addCallback(object : Callback() {
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        // Overwrite deleted content with zeros in-place, in addition to
                        // the explicit random-overwrite + VACUUM done on delete.
                        db.query("PRAGMA secure_delete = ON").close()
                    }
                })
                .build()
        }
    }
}
