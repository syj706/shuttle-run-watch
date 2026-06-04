package com.fireengineer.shuttlerun.phone.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 세션 메타데이터 — Room DB에 저장.
 * 상세 데이터(HR 시계열, 레벨별 등)는 JSON 파일에 보존.
 * 하이브리드 패턴: Room(빠른 쿼리) + JSON(상세 데이터).
 */
@Entity(tableName = "sessions", indices = [Index("timestamp")])
data class SessionEntity(
    @PrimaryKey val sessionId: String,
    val timestamp: Long,
    val maxLevel: Int,
    val totalReps: Int,
    val finalScore: Double,
    val vo2max: Double,
    val hrAvg: Int,
    val hrMax: Int,
    val totalTimeS: Int,
    val totalDistanceM: Int,
    val gender: String,
    val age: Int,
    val shuttleDistanceM: Int,
    val jsonFilePath: String,

    // v2 추가 — sessionType: "REAL" | "INTERVAL" | "TRAINING" | "FREE"
    @ColumnInfo(name = "session_type", defaultValue = "REAL")
    val sessionType: String = "REAL",

    // INTERVAL 세션 전용
    @ColumnInfo(name = "interval_a_ms") val intervalAMs: Int? = null,
    @ColumnInfo(name = "interval_b_ms") val intervalBMs: Int? = null,
    @ColumnInfo(name = "interval_repeat_count") val intervalRepeatCount: Int? = null,
    @ColumnInfo(name = "interval_level_preset") val intervalLevelPreset: Int? = null,

    // v2.3.0 — 부하 분석 캐시 (finalize 시 저장, 재쿼리 방지)
    // WHY: defaultValue 명시 없음 — Migration3to4가 DEFAULT NULL 없이 컬럼 추가 → Room이 'undefined'로 읽음.
    // Entity와 실제 DB 스키마를 일치시켜 IllegalStateException 방지.
    @ColumnInfo(name = "acwr7d") val acwr7d: Float? = null,
    @ColumnInfo(name = "cbfi") val cbfi: Int? = null,
    @ColumnInfo(name = "trimp_score", defaultValue = "0") val trimpScore: Double = 0.0,
    @ColumnInfo(name = "training_sub_mode") val trainingSubMode: String? = null,
)
