package com.fireengineer.shuttlerun.phone.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // WHY: Room이 Entity의 @ColumnInfo(defaultValue="NULL")와 SQLite 스키마를 비교.
        // ALTER TABLE 시 DEFAULT 절 명시 안 하면 Room이 'undefined'로 읽어 스키마 불일치 크래시.
        db.execSQL("ALTER TABLE sessions ADD COLUMN acwr7d REAL DEFAULT NULL")
        db.execSQL("ALTER TABLE sessions ADD COLUMN cbfi INTEGER DEFAULT NULL")
        db.execSQL("ALTER TABLE sessions ADD COLUMN trimp_score REAL NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE sessions ADD COLUMN training_sub_mode TEXT DEFAULT NULL")
    }
}
