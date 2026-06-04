package com.fireengineer.shuttlerun.phone.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE sessions ADD COLUMN session_type TEXT NOT NULL DEFAULT 'REAL'")
        db.execSQL("ALTER TABLE sessions ADD COLUMN interval_a_ms INTEGER")
        db.execSQL("ALTER TABLE sessions ADD COLUMN interval_b_ms INTEGER")
        db.execSQL("ALTER TABLE sessions ADD COLUMN interval_repeat_count INTEGER")
        db.execSQL("ALTER TABLE sessions ADD COLUMN interval_level_preset INTEGER")
    }
}
