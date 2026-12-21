package me.rerere.rikkahub.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "knowledge_sources",
    indices = [
        Index(value = ["scope_key", "source_uri"], unique = true),
        Index(value = ["workspace_id"]),
        Index(value = ["status"]),
    ],
)
data class KnowledgeSourceEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "source_uri")
    val sourceUri: String,
    @ColumnInfo(name = "workspace_id")
    val workspaceId: String? = null,
    @ColumnInfo(name = "scope_key", defaultValue = "''")
    val scopeKey: String = workspaceId.orEmpty(),
    @ColumnInfo(name = "display_name")
    val displayName: String,
    @ColumnInfo(name = "mime_type")
    val mimeType: String,
    @ColumnInfo(name = "size_bytes")
    val sizeBytes: Long,
    @ColumnInfo(name = "content_sha256")
    val contentSha256: String,
    @ColumnInfo(name = "status")
    val status: String = "PENDING",
    @ColumnInfo(name = "indexed_at")
    val indexedAt: Long? = null,
    @ColumnInfo(name = "error_message")
    val errorMessage: String? = null,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
)
