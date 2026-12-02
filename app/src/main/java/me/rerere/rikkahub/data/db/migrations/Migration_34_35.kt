package me.rerere.rikkahub.data.db.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Adds the persisted reason for a workspace shell status.
 *
 * Kept manual because the historical Room 35 schema snapshot is absent from
 * the repository, preventing clean KSP builds from generating 34 -> 35.
 */
val Migration_34_35 = object : Migration(34, 35) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE workspaces ADD COLUMN shell_status_reason TEXT")
    }
}
