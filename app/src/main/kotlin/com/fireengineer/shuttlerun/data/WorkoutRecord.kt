package com.fireengineer.shuttlerun.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "workout_records")
data class WorkoutRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val maxLevel: Int,
    val maxRepInLevel: Int,
    val totalReps: Int,
    val rawScore: Int,
    val finalScore: Double,
    val durationSeconds: Int,
    val distanceMeters: Int,
    val shuttleDistanceM: Int = 20,   // 왕복 거리 설정 (기본 20m)
    val startLevel: Int = 1,          // 빠른시작 시작 단계
    val avgHeartRate: Int = 0,
    val maxHeartRate: Int = 0,
    val recoveryHr60s: Int = 0,       // 1분 후 회복심박
    val vo2max: Double = 0.0,
    val gender: String = "MALE",
    val age: Int = 30,
    val xpEarned: Int = 0
)
