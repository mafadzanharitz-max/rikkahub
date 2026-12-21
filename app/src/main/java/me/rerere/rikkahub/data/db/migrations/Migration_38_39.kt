package me.rerere.rikkahub.data.db.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Adds durable, versioned workflow definitions and append-only execution records. */
val Migration_38_39 = object : Migration(38, 39) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `workflow_definition` (" +
                "`workflow_id` TEXT NOT NULL, `version` INTEGER NOT NULL, " +
                "`name` TEXT NOT NULL, `description` TEXT NOT NULL, " +
                "`definition_json` TEXT NOT NULL, `created_at` INTEGER NOT NULL, " +
                "PRIMARY KEY(`workflow_id`, `version`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `workflow_run` (" +
                "`id` TEXT NOT NULL, `workflow_id` TEXT NOT NULL, " +
                "`definition_version` INTEGER NOT NULL, `goal` TEXT NOT NULL, " +
                "`status` TEXT NOT NULL, `created_at` INTEGER NOT NULL, " +
                "`updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`workflow_id`, `definition_version`) " +
                "REFERENCES `workflow_definition`(`workflow_id`, `version`) " +
                "ON UPDATE NO ACTION ON DELETE RESTRICT)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_workflow_run_workflow_id_definition_version` ON `workflow_run` (`workflow_id`, `definition_version`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_workflow_run_status` ON `workflow_run` (`status`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `workflow_step_execution` (" +
                "`id` TEXT NOT NULL, `run_id` TEXT NOT NULL, `step_key` TEXT NOT NULL, " +
                "`step_index` INTEGER NOT NULL, `status` TEXT NOT NULL, " +
                "`input_json` TEXT, `output_json` TEXT, `error` TEXT, " +
                "`created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`), FOREIGN KEY(`run_id`) REFERENCES `workflow_run`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE RESTRICT)"
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_workflow_step_execution_run_id_step_key` ON `workflow_step_execution` (`run_id`, `step_key`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_workflow_step_execution_run_id_status` ON `workflow_step_execution` (`run_id`, `status`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_workflow_step_execution_run_id_id` ON `workflow_step_execution` (`run_id`, `id`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `workflow_step_attempt` (" +
                "`id` TEXT NOT NULL, `step_execution_id` TEXT NOT NULL, " +
                "`attempt_number` INTEGER NOT NULL, `status` TEXT NOT NULL, " +
                "`input_json` TEXT, `output_json` TEXT, `error` TEXT, " +
                "`outcome_unknown` INTEGER NOT NULL DEFAULT 0, " +
                "`started_at` INTEGER NOT NULL, `finished_at` INTEGER, " +
                "PRIMARY KEY(`id`), FOREIGN KEY(`step_execution_id`) " +
                "REFERENCES `workflow_step_execution`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE RESTRICT)"
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_workflow_step_attempt_step_execution_id_attempt_number` ON `workflow_step_attempt` (`step_execution_id`, `attempt_number`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_workflow_step_attempt_step_execution_id_id` ON `workflow_step_attempt` (`step_execution_id`, `id`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `workflow_approval` (" +
                "`id` TEXT NOT NULL, `run_id` TEXT NOT NULL, " +
                "`step_execution_id` TEXT NOT NULL, `attempt_id` TEXT NOT NULL, " +
                "`parameter_digest` TEXT NOT NULL, `status` TEXT NOT NULL, " +
                "`requested_at` INTEGER NOT NULL, `decided_at` INTEGER, " +
                "`decided_by` TEXT, `decision_payload` TEXT, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`run_id`) REFERENCES `workflow_run`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE RESTRICT, " +
                "FOREIGN KEY(`run_id`, `step_execution_id`) " +
                "REFERENCES `workflow_step_execution`(`run_id`, `id`) " +
                "ON UPDATE NO ACTION ON DELETE RESTRICT, " +
                "FOREIGN KEY(`step_execution_id`, `attempt_id`) " +
                "REFERENCES `workflow_step_attempt`(`step_execution_id`, `id`) " +
                "ON UPDATE NO ACTION ON DELETE RESTRICT)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_workflow_approval_run_id_status` ON `workflow_approval` (`run_id`, `status`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_workflow_approval_run_id_step_execution_id` ON `workflow_approval` (`run_id`, `step_execution_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_workflow_approval_step_execution_id_attempt_id` ON `workflow_approval` (`step_execution_id`, `attempt_id`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `workflow_event` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `run_id` TEXT NOT NULL, " +
                "`step_execution_id` TEXT, `attempt_id` TEXT, `event_type` TEXT NOT NULL, " +
                "`from_status` TEXT, `to_status` TEXT, `payload_json` TEXT, " +
                "`created_at` INTEGER NOT NULL, " +
                "FOREIGN KEY(`run_id`) REFERENCES `workflow_run`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE RESTRICT, " +
                "FOREIGN KEY(`run_id`, `step_execution_id`) " +
                "REFERENCES `workflow_step_execution`(`run_id`, `id`) " +
                "ON UPDATE NO ACTION ON DELETE RESTRICT, " +
                "FOREIGN KEY(`step_execution_id`, `attempt_id`) " +
                "REFERENCES `workflow_step_attempt`(`step_execution_id`, `id`) " +
                "ON UPDATE NO ACTION ON DELETE RESTRICT)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_workflow_event_run_id_created_at` ON `workflow_event` (`run_id`, `created_at`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_workflow_event_run_id_step_execution_id` ON `workflow_event` (`run_id`, `step_execution_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_workflow_event_step_execution_id_attempt_id` ON `workflow_event` (`step_execution_id`, `attempt_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_workflow_event_step_execution_id` ON `workflow_event` (`step_execution_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_workflow_event_attempt_id` ON `workflow_event` (`attempt_id`)")
    }
}
