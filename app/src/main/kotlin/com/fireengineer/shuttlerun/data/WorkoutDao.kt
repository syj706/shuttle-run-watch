package com.fireengineer.shuttlerun.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutDao {

    @Insert
    suspend fun insert(record: WorkoutRecord): Long

    @Query("SELECT * FROM workout_records ORDER BY timestamp DESC LIMIT :limit")
    fun getRecent(limit: Int = 20): Flow<List<WorkoutRecord>>

    @Query("SELECT * FROM workout_records ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatest(): WorkoutRecord?

    @Query("SELECT MAX(totalReps) FROM workout_records")
    suspend fun getPersonalBestReps(): Int?

    @Query("SELECT * FROM workout_records ORDER BY totalReps DESC LIMIT 1")
    suspend fun getPersonalBestRecord(): WorkoutRecord?

    @Query("SELECT COUNT(*) FROM workout_records")
    suspend fun getCount(): Int

    @Query("SELECT AVG(vo2max) FROM (SELECT vo2max FROM workout_records WHERE vo2max > 0 ORDER BY timestamp DESC LIMIT 5)")
    suspend fun getRecentAvgVo2max(): Double?

    @Query("""
        SELECT * FROM workout_records
        WHERE timestamp >= :sinceTimestamp
        ORDER BY timestamp DESC
    """)
    fun getRecordsSince(sinceTimestamp: Long): Flow<List<WorkoutRecord>>
}
