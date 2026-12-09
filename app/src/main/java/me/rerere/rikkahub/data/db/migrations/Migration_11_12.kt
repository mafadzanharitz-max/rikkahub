package me.rerere.rikkahub.data.db.migrations

import android.util.Log
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.content
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import me.rerere.rikkahub.data.db.DatabaseMigrationTracker
import me.rerere.rikkahub.utils.JsonInstant
import kotlin.uuid.Uuid

private const val TAG = "Migration_11_12"
private const val LEGACY_NODES_READ_CHUNK_SIZE = 16 * 1024

val Migration_11_12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        Log.i(TAG, "migrate: start migrate from 11 to 12 (extracting message nodes to separate table)")
        DatabaseMigrationTracker.onMigrationStart(11, 12)
        db.beginTransaction()
        try {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS message_node (
                    id TEXT NOT NULL PRIMARY KEY,
                    conversation_id TEXT NOT NULL,
                    node_index INTEGER NOT NULL,
                    messages TEXT NOT NULL,
                    select_index INTEGER NOT NULL,
                    FOREIGN KEY (conversation_id) REFERENCES ConversationEntity(id) ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS index_message_node_conversation_id ON message_node(conversation_id)")

            val cursor = db.query("SELECT id FROM conversationentity")
            var migratedCount = 0
            var nodeCount = 0
            try {
                while (cursor.moveToNext()) {
                    val conversationId = cursor.getString(0)
                    val nodesJson = readLegacyNodesJson(db, conversationId)
                    val nodesArray = try {
                        JsonInstant.parseToJsonElement(nodesJson) as? JsonArray
                            ?: throw IllegalStateException("Legacy nodes payload is not a JSON array")
                    } catch (e: Exception) {
                        throw IllegalStateException(
                            "Cannot safely migrate legacy nodes for conversation $conversationId; migration aborted to protect data",
                            e
                        )
                    }

                    nodesArray.forEachIndexed { index, nodeElement ->
                        val nodeObject = nodeElement as? JsonObject
                            ?: throw IllegalStateException(
                                "Legacy node $index in conversation $conversationId is not a JSON object"
                            )
                        val messagesElement = nodeObject["messages"] as? JsonArray
                            ?: throw IllegalStateException(
                                "Legacy node $index in conversation $conversationId has no valid messages array"
                            )
                        val nodeId = try {
                            nodeObject["id"]?.jsonPrimitive?.content
                                ?.let { Uuid.parse(it).toString() }
                                ?: Uuid.random().toString()
                        } catch (e: Exception) {
                            throw IllegalStateException(
                                "Legacy node $index in conversation $conversationId has an invalid ID",
                                e
                            )
                        }
                        val selectIndex = try {
                            nodeObject["selectIndex"]?.jsonPrimitive?.int ?: 0
                        } catch (e: Exception) {
                            throw IllegalStateException(
                                "Legacy node $index in conversation $conversationId has an invalid selectIndex",
                                e
                            )
                        }
                        if (messagesElement.isEmpty()) {
                            check(selectIndex == 0) {
                                "Legacy node $index in conversation $conversationId has an invalid selectIndex"
                            }
                        } else {
                            check(selectIndex in messagesElement.indices) {
                                "Legacy node $index in conversation $conversationId has an out-of-range selectIndex"
                            }
                        }

                        // Parse raw JSON rather than UIMessage so historical UIMessagePart type names remain migratable.
                        val migratedMessages = migrateMessagesElement(messagesElement)
                        val messagesJson = JsonInstant.encodeToString(migratedMessages)
                        db.execSQL(
                            "INSERT INTO message_node (id, conversation_id, node_index, messages, select_index) VALUES (?, ?, ?, ?, ?)",
                            arrayOf(nodeId, conversationId, index, messagesJson, selectIndex)
                        )
                        nodeCount++
                    }

                    // Clear the source only after every node has been copied successfully.
                    // Any malformed payload or SQL failure rolls back the entire migration.
                    db.execSQL(
                        "UPDATE conversationentity SET nodes = '[]' WHERE id = ?",
                        arrayOf(conversationId)
                    )
                    migratedCount++
                }
            } finally {
                cursor.close()
            }

            db.setTransactionSuccessful()
            Log.i(
                TAG,
                "migrate: migrate from 11 to 12 success ($migratedCount conversations, $nodeCount nodes)"
            )
        } finally {
            db.endTransaction()
            DatabaseMigrationTracker.onMigrationEnd()
        }
    }
}

/**
 * Read legacy JSON in bounded SQLite substr() windows. A single cursor cell can exceed
 * Android's CursorWindow limit even when the application can process the payload.
 * SQLite substr() uses character offsets, so advance by the requested character count.
 */
private fun readLegacyNodesJson(db: SupportSQLiteDatabase, conversationId: String): String {
    val lengthCursor = db.query(
        "SELECT length(nodes) FROM conversationentity WHERE id = ?",
        arrayOf(conversationId)
    )
    val length = try {
        check(lengthCursor.moveToFirst() && !lengthCursor.isNull(0)) {
            "Legacy nodes payload is missing for conversation $conversationId"
        }
        lengthCursor.getLong(0)
    } finally {
        lengthCursor.close()
    }
    check(length in 0..Int.MAX_VALUE.toLong()) {
        "Legacy nodes payload is too large to migrate for conversation $conversationId"
    }

    val result = StringBuilder()
    var start = 1L
    while (start <= length) {
        val chunkLength = minOf(LEGACY_NODES_READ_CHUNK_SIZE.toLong(), length - start + 1).toInt()
        val chunkCursor = db.query(
            "SELECT substr(nodes, ?, ?) FROM conversationentity WHERE id = ?",
            arrayOf(start.toInt(), chunkLength, conversationId)
        )
        val chunk = try {
            check(chunkCursor.moveToFirst()) {
                "Cannot read legacy nodes payload for conversation $conversationId"
            }
            chunkCursor.getString(0)
                ?: throw IllegalStateException("Legacy nodes payload is null for conversation $conversationId")
        } finally {
            chunkCursor.close()
        }
        check(chunk.isNotEmpty()) {
            "Could not read the next legacy nodes chunk for conversation $conversationId"
        }
        result.append(chunk)
        start += chunkLength
    }
    return result.toString()
}
