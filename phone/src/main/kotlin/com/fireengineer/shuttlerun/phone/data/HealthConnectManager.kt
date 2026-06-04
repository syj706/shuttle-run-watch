package com.fireengineer.shuttlerun.phone.data

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Health Connect integration for phone app.
 * Reads: sleep, body composition, resting HR, stress.
 * Data path: Galaxy Watch sensors -> Samsung Health -> Health Connect (phone)
 */
class HealthConnectManager(private val context: Context) {

    private var client: HealthConnectClient? = null

    fun isAvailable(): Boolean {
        return try {
            HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE
        } catch (e: Exception) {
            false
        }
    }

    fun initialize() {
        if (isAvailable()) {
            client = HealthConnectClient.getOrCreate(context)
        }
    }

    /** Last night's sleep data */
    suspend fun getLastSleep(): SleepData? {
        val hc = client ?: return null
        return try {
            val now = Instant.now()
            val yesterday = now.minus(24, ChronoUnit.HOURS)
            val response = withTimeoutOrNull(5_000L) {
                hc.readRecords(
                    ReadRecordsRequest(
                        SleepSessionRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(yesterday, now)
                    )
                )
            } ?: return null
            val session = response.records.lastOrNull() ?: return null
            val durationMin = ChronoUnit.MINUTES.between(session.startTime, session.endTime)
            val deepMin = session.stages
                .filter { it.stage == SleepSessionRecord.STAGE_TYPE_DEEP }
                .sumOf { ChronoUnit.MINUTES.between(it.startTime, it.endTime) }

            SleepData(
                sleepHours = durationMin / 60.0,
                deepSleepPct = if (durationMin > 0) deepMin * 100.0 / durationMin else 0.0,
                sleepScore = calculateSleepScore(durationMin / 60.0, deepMin * 100.0 / durationMin)
            )
        } catch (e: Exception) {
            Log.e(TAG, "Sleep read failed: ${e.message}")
            null
        }
    }

    /** Latest body weight */
    suspend fun getLatestWeight(): Double? {
        val hc = client ?: return null
        return try {
            val now = Instant.now()
            val weekAgo = now.minus(7, ChronoUnit.DAYS)
            val response = withTimeoutOrNull(5_000L) {
                hc.readRecords(ReadRecordsRequest(WeightRecord::class, timeRangeFilter = TimeRangeFilter.between(weekAgo, now)))
            } ?: return null
            response.records.lastOrNull()?.weight?.inKilograms
        } catch (e: Exception) {
            null
        }
    }

    /** Latest body fat percentage */
    suspend fun getLatestBodyFat(): Double? {
        val hc = client ?: return null
        return try {
            val now = Instant.now()
            val monthAgo = now.minus(30, ChronoUnit.DAYS)
            val response = withTimeoutOrNull(5_000L) {
                hc.readRecords(ReadRecordsRequest(BodyFatRecord::class, timeRangeFilter = TimeRangeFilter.between(monthAgo, now)))
            } ?: return null
            response.records.lastOrNull()?.percentage?.value
        } catch (e: Exception) {
            null
        }
    }

    /** Resting heart rate (last 7 days average) */
    suspend fun getRestingHr(): Int? {
        val hc = client ?: return null
        return try {
            val now = Instant.now()
            val weekAgo = now.minus(7, ChronoUnit.DAYS)
            val response = withTimeoutOrNull(5_000L) {
                hc.readRecords(ReadRecordsRequest(RestingHeartRateRecord::class, timeRangeFilter = TimeRangeFilter.between(weekAgo, now)))
            } ?: return null
            if (response.records.isNotEmpty()) {
                response.records.map { it.beatsPerMinute.toInt() }.average().toInt()
            } else null
        } catch (e: Exception) {
            null
        }
    }

    /** Compute condition/readiness score (0-100) */
    suspend fun getConditionScore(): ConditionData {
        val sleep = getLastSleep()
        val restingHr = getRestingHr()
        val weight = getLatestWeight()

        var score = 50 // baseline
        val factors = mutableListOf<String>()

        sleep?.let {
            when {
                it.sleepHours >= 7.5 -> { score += 20; factors.add("Good sleep (${String.format("%.1f", it.sleepHours)}h)") }
                it.sleepHours >= 6.5 -> { score += 10; factors.add("Moderate sleep") }
                else -> { score -= 10; factors.add("Low sleep (${String.format("%.1f", it.sleepHours)}h)") }
            }
            if (it.deepSleepPct >= 20) score += 10
        } ?: factors.add("No sleep data")

        restingHr?.let {
            when {
                it < 60 -> { score += 15; factors.add("Low resting HR ($it)") }
                it < 70 -> { score += 5; factors.add("Normal resting HR") }
                else -> { score -= 5; factors.add("Elevated resting HR ($it)") }
            }
        }

        return ConditionData(
            score = score.coerceIn(0, 100),
            sleepData = sleep,
            restingHr = restingHr ?: 0,
            bodyWeightKg = weight ?: 0.0,
            factors = factors,
            recommendation = when {
                score >= 80 -> "Excellent condition. Full intensity OK."
                score >= 60 -> "Good condition. Normal training."
                score >= 40 -> "Moderate. Consider lighter intensity."
                else -> "Poor condition. Rest recommended."
            }
        )
    }

    private fun calculateSleepScore(hours: Double, deepPct: Double): Int {
        var score = 0
        score += when {
            hours >= 8.0 -> 50
            hours >= 7.0 -> 40
            hours >= 6.0 -> 25
            else -> 10
        }
        score += when {
            deepPct >= 25 -> 50
            deepPct >= 20 -> 40
            deepPct >= 15 -> 25
            else -> 10
        }
        return score
    }

    companion object {
        private const val TAG = "HealthConnect"
    }
}

data class SleepData(
    val sleepHours: Double,
    val deepSleepPct: Double,
    val sleepScore: Int
)

data class ConditionData(
    val score: Int,
    val sleepData: SleepData?,
    val restingHr: Int,
    val bodyWeightKg: Double,
    val factors: List<String>,
    val recommendation: String
)
