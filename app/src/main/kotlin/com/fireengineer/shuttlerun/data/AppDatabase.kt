package com.fireengineer.shuttlerun.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [WorkoutRecord::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {

    abstract fun workoutDao(): WorkoutDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "shuttle_run.db"
                )
                    // WHY(audit 2026-06-03): version=1에 마이그레이션이 없어 WorkoutRecord 스키마
                    // 변경 시 기존 설치가 크래시했음. 워치 DB는 로컬 캐시(원본은 폰 동기본)이므로
                    // 파괴적 마이그레이션 허용 — 크래시 대신 재생성한다.
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
