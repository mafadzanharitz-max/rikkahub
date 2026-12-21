package me.rerere.rikkahub.data.sync

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import me.rerere.rikkahub.data.db.AppDatabase
import me.rerere.rikkahub.data.db.AppDatabaseFactory
import me.rerere.rikkahub.data.db.entity.ConversationEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.Files

@RunWith(AndroidJUnit4::class)
class DatabaseBackupRoundTripTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun corruptStagedDatabaseIsRejectedWithoutChangingTheActiveDatabase(): Unit = runBlocking {
        val directory = Files.createTempDirectory(context.cacheDir.toPath(), "database-corrupt-stage-").toFile()
        val activeFile = File(directory, "active.db")
        val corruptStagedFile = File(directory, "staged.db").apply {
            writeText("not a SQLite database")
        }
        val active = AppDatabaseFactory.create(context, activeFile.absolutePath)
        try {
            active.conversationDao().insert(
                ConversationEntity(
                    id = "active-conversation",
                    assistantId = "active-assistant",
                    title = "Active database remains intact",
                    nodes = "[]",
                    createAt = 100L,
                    updateAt = 200L,
                    chatSuggestions = "[]",
                    isPinned = false,
                )
            )

            var rejected = false
            try {
                DatabaseBackup.normalize(context, corruptStagedFile)
            } catch (_: Exception) {
                rejected = true
            }
            assertTrue("Corrupt staged database must be rejected", rejected)
            assertEquals(
                "Active database remains intact",
                active.conversationDao().getConversationById("active-conversation")?.title,
            )
            val integrity = active.openHelper.readableDatabase.query("PRAGMA integrity_check").use { cursor ->
                assertTrue(cursor.moveToFirst())
                cursor.getString(0)
            }
            assertEquals("ok", integrity)
        } finally {
            active.close()
            directory.deleteRecursively()
        }
    }

    @Test
    fun roomSnapshotRestoresRowsAndFtsAsStandaloneDatabase(): Unit = runBlocking {
        val directory = Files.createTempDirectory(context.cacheDir.toPath(), "database-round-trip-").toFile()
        val sourceFile = File(directory, "source.db")
        val snapshot = File(directory, "snapshot.db")
        val source = AppDatabaseFactory.create(context, sourceFile.absolutePath)
        var restored: AppDatabase? = null
        try {
            source.conversationDao().insert(
                ConversationEntity(
                    id = "round-trip-conversation",
                    assistantId = "round-trip-assistant",
                    title = "Persisted legacy conversation",
                    nodes = "[]",
                    createAt = 100L,
                    updateAt = 200L,
                    chatSuggestions = "[]",
                    isPinned = false,
                )
            )
            source.openHelper.writableDatabase.execSQL(
                "INSERT INTO message_fts(text, node_id, message_id, conversation_id) VALUES (?, ?, ?, ?)",
                arrayOf("round trip needle", "node-1", "message-1", "round-trip-conversation"),
            )
            source.openHelper.writableDatabase.execSQL(
                "INSERT INTO message_fts_rowid(fts_rowid, conversation_id) VALUES (last_insert_rowid(), ?)",
                arrayOf("round-trip-conversation"),
            )

            DatabaseBackup.createSnapshot(source.openHelper.writableDatabase, snapshot)
            source.close()
            DatabaseBackup.normalize(context, snapshot)

            assertFalse(File(snapshot.path + "-wal").exists())
            assertFalse(File(snapshot.path + "-shm").exists())
            restored = AppDatabaseFactory.create(context, snapshot.absolutePath)

            assertEquals(
                "Persisted legacy conversation",
                restored.conversationDao().getConversationById("round-trip-conversation")?.title,
            )
            val ftsMatches = restored.openHelper.readableDatabase.query(
                "SELECT COUNT(*) FROM message_fts WHERE message_fts MATCH ?",
                arrayOf("needle"),
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                cursor.getInt(0)
            }
            assertEquals(1, ftsMatches)
            val integrity = restored.openHelper.readableDatabase.query("PRAGMA integrity_check").use { cursor ->
                assertTrue(cursor.moveToFirst())
                cursor.getString(0)
            }
            assertEquals("ok", integrity)
        } finally {
            restored?.close()
            if (source.isOpen) source.close()
            directory.deleteRecursively()
        }
    }
}
