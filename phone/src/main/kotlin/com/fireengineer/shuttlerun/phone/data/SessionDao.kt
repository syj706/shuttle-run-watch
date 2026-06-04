package com.fireengineer.shuttlerun.phone.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {

    @Query("SELECT * FROM sessions ORDER BY timestamp DESC")
    fun getAll(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions ORDER BY timestamp DESC LIMIT :limit")
    fun getRecent(limit: Int = 20): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE timestamp > :sinceMs ORDER BY timestamp ASC")
    suspend fun getTrendData(sinceMs: Long): List<SessionEntity>

    @Query("SELECT * FROM sessions ORDER BY totalReps DESC LIMIT 1")
    suspend fun getPersonalBest(): SessionEntity?

    @Query("SELECT COUNT(*) FROM sessions")
    suspend fun getCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: SessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(sessions: List<SessionEntity>)

    // v2 추가 — 타입별 조회
    @Query("SELECT * FROM sessions WHERE session_type = :type ORDER BY timestamp DESC")
    fun getSessionsByType(type: String): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE session_type = :type ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentByType(type: String, limit: Int): List<SessionEntity>

    @Query("SELECT COUNT(*) FROM sessions WHERE session_type = :type")
    suspend fun getCountByType(type: String): Int

    @Query("SELECT * FROM sessions WHERE session_type = :type AND timestamp > :sinceMs ORDER BY timestamp ASC")
    suspend fun getTrendByType(type: String, sinceMs: Long): List<SessionEntity>

    // ─── v2.3.0 리포트 집계 ───

    /** 최근 N일 세션 (전체 타입) — ACWR·주간요약 계산용 */
    @Query("SELECT * FROM sessions WHERE timestamp > :sinceMs ORDER BY timestamp ASC")
    suspend fun getSince(sinceMs: Long): List<SessionEntity>

    /** VO2max 시계열 (REAL 세션만, 최신순 제한) */
    @Query("SELECT timestamp, vo2max FROM sessions WHERE session_type = 'REAL' AND vo2max > 0 ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getVo2maxSeries(limit: Int = 30): List<Vo2maxPoint>

    /** 주간 최고 왕복수 (기간 내 REAL 세션) */
    @Query("SELECT MAX(totalReps) FROM sessions WHERE session_type = 'REAL' AND timestamp BETWEEN :fromMs AND :toMs")
    suspend fun getMaxRepsBetween(fromMs: Long, toMs: Long): Int?

    /** 기간 내 세션 수 */
    @Query("SELECT COUNT(*) FROM sessions WHERE timestamp BETWEEN :fromMs AND :toMs")
    suspend fun getCountBetween(fromMs: Long, toMs: Long): Int

    /** 기간 내 총 거리 (m) */
    @Query("SELECT SUM(totalDistanceM) FROM sessions WHERE timestamp BETWEEN :fromMs AND :toMs")
    suspend fun getTotalDistanceBetween(fromMs: Long, toMs: Long): Int?

    /** 훈련 서브모드별 최근 세션 */
    @Query("SELECT * FROM sessions WHERE session_type = 'TRAINING' AND training_sub_mode = :subMode ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatestBySubMode(subMode: String): SessionEntity?

    /** 부하(TRIMP) 시계열 — ACWR 계산용 */
    @Query("SELECT timestamp, trimp_score FROM sessions WHERE timestamp > :sinceMs ORDER BY timestamp ASC")
    suspend fun getTrumpSince(sinceMs: Long): List<TrimpPoint>
}

/** DAO projection — VO2max 시계열 포인트 */
data class Vo2maxPoint(val timestamp: Long, val vo2max: Double)

/** DAO projection — TRIMP 포인트 */
data class TrimpPoint(val timestamp: Long, val trimp_score: Double)
