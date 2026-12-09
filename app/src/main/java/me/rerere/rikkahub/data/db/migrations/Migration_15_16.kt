package me.rerere.rikkahub.data.db.migrations

import android.util.Log
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.migrateToolNodes
import me.rerere.rikkahub.data.db.DatabaseMigrationTracker
import me.rerere.rikkahub.utils.JsonInstant

private const val TAG = "Migration_15_16"

private data class MigrationNodeRow(
    val id: String,
    val messagesJson: String,
    val messages: List<UIMessage>?,
    val selectIndex: Int,
)

val Migration_15_16 = object : Migration(15, 16) {
    override fun migrate(db: SupportSQLiteDatabase) {
        Log.i(TAG, "migrate: start migrate from 15 to 16 (eager tool message migration)")
        DatabaseMigrationTracker.onMigrationStart(15, 16)
        db.beginTransaction()
        try {
            // Get all distinct conversation IDs
            val convCursor = db.query("SELECT DISTINCT conversation_id FROM message_node")
            val conversationIds = mutableListOf<String>()
            while (convCursor.moveToNext()) {
                conversationIds.add(convCursor.getString(0))
            }
            convCursor.close()

            var updatedConversations = 0
            var preservedUnreadableNodes = 0

            for (conversationId in conversationIds) {
                // Load all nodes for this conversation ordered by node_index.
                // Keep the original JSON alongside the decoded value so unreadable rows
                // can be reinserted byte-for-byte if another node requires migration.
                val nodeCursor = db.query(
                    "SELECT id, messages, node_index, select_index FROM message_node WHERE conversation_id = ? ORDER BY node_index ASC",
                    arrayOf(conversationId)
                )

                val rows = mutableListOf<MigrationNodeRow>()
                while (nodeCursor.moveToNext()) {
                    val id = nodeCursor.getString(0)
                    val messagesJson = nodeCursor.getString(1)
                    val selectIndex = nodeCursor.getInt(3)
                    val messages = runCatching {
                        JsonInstant.decodeFromString<List<UIMessage>>(messagesJson)
                    }.onFailure {
                        Log.w(TAG, "migrate: failed to parse messages for node $id; preserving raw row", it)
                    }.getOrNull()
                    if (messages == null) preservedUnreadableNodes++
                    rows.add(
                        MigrationNodeRow(
                            id = id,
                            messagesJson = messagesJson,
                            messages = messages,
                            selectIndex = selectIndex,
                        )
                    )
                }
                nodeCursor.close()

                // A raw/unreadable node is a boundary: do not merge a TOOL node across it.
                // Migrate each contiguous readable segment independently.
                val migrated = mutableListOf<MigrationNodeRow>()
                val readableSegment = mutableListOf<MigrationNodeRow>()

                fun flushReadableSegment() {
                    if (readableSegment.isEmpty()) return
                    migrated += readableSegment.migrateToolNodes(
                        getMessages = { checkNotNull(it.messages) },
                        setMessages = { row, messages -> row.copy(messages = messages) },
                    )
                    readableSegment.clear()
                }

                rows.forEach { row ->
                    if (row.messages == null) {
                        flushReadableSegment()
                        migrated += row
                    } else {
                        readableSegment += row
                    }
                }
                flushReadableSegment()

                // Skip if nothing changed. This leaves original row indexes and JSON untouched.
                val changed = migrated.size != rows.size ||
                    migrated.zip(rows).any { (newRow, oldRow) ->
                        newRow.id != oldRow.id || newRow.messages != oldRow.messages
                    }
                if (!changed) continue

                // Reinsert all rows in order, including unreadable rows with their exact raw JSON.
                db.execSQL("DELETE FROM message_node WHERE conversation_id = ?", arrayOf(conversationId))
                migrated.forEachIndexed { index, row ->
                    val messagesJson = row.messages?.let { JsonInstant.encodeToString(it) } ?: row.messagesJson
                    db.execSQL(
                        "INSERT INTO message_node (id, conversation_id, node_index, messages, select_index) VALUES (?, ?, ?, ?, ?)",
                        arrayOf<Any?>(row.id, conversationId, index, messagesJson, row.selectIndex)
                    )
                }
                updatedConversations++
            }

            db.setTransactionSuccessful()
            Log.i(
                TAG,
                "migrate: migrate from 15 to 16 success " +
                    "($updatedConversations conversations updated, $preservedUnreadableNodes unreadable nodes preserved)"
            )
        } finally {
            db.endTransaction()
            DatabaseMigrationTracker.onMigrationEnd()
        }
    }
}
