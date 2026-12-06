package me.rerere.rikkahub.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "knowledge_chunks",
    foreignKeys = [
        ForeignKey(
            entity = KnowledgeSourceEntity::class,
            parentColumns = ["id"],
            childColumns = ["source_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["source_id"]),
        Index(value = ["source_id", "ordinal"], unique = true),
        Index(value = ["embedding_model_key"]),
    ],
)
data class KnowledgeChunkEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "source_id")
    val sourceId: String,
    @ColumnInfo(name = "ordinal")
    val ordinal: Int,
    @ColumnInfo(name = "content")
    val content: String,
    @ColumnInfo(name = "char_start")
    val charStart: Int,
    @ColumnInfo(name = "char_end")
    val charEnd: Int,
    @ColumnInfo(name = "page_number")
    val pageNumber: Int? = null,
    @ColumnInfo(name = "token_estimate")
    val tokenEstimate: Int,
    @ColumnInfo(name = "embedding")
    val embedding: ByteArray? = null,
    @ColumnInfo(name = "embedding_model_key")
    val embeddingModelKey: String? = null,
    @ColumnInfo(name = "embedding_dimension")
    val embeddingDimension: Int? = null,
)
