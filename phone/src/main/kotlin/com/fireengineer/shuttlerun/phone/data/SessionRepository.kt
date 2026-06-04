package com.fireengineer.shuttlerun.phone.data

import android.content.Context
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.Calendar

/**
 * 폰 저장소의 세션 JSON 파일을 로드/파싱.
 * 경로: ExternalFilesDir/Documents/ShuttleRun/YYYY/MM/session.json
 */
class SessionRepository(private val context: Context) {

    private val db by lazy { PhoneDatabase.getInstance(context) }

    /** JSON→Room 마이그레이션 — 첫 실행 시 기존 JSON에서 메타데이터 추출 */
    suspend fun migrateJsonToRoom() {
        val prefs = context.getSharedPreferences("shuttle_phone", Context.MODE_PRIVATE)
        if (prefs.getBoolean("room_migration_done", false)) return

        val entities = getSessionFiles().mapNotNull { file ->
            try {
                val json = JSONObject(file.readText())
                jsonToEntity(json, file.absolutePath)
            } catch (e: Exception) { null }
        }
        if (entities.isNotEmpty()) {
            db.sessionDao().insertAll(entities)
        }
        prefs.edit().putBoolean("room_migration_done", true).apply()
    }

    /** 새 세션 저장 시 Room에도 insert */
    suspend fun insertToRoom(jsonString: String, filePath: String) {
        try {
            val json = JSONObject(jsonString)
            val entity = jsonToEntity(json, filePath) ?: return
            db.sessionDao().insert(entity)
        } catch (e: Exception) {
            android.util.Log.w("SessionRepository", "Room insert failed: ${e.message}")
        }
    }

    fun sessionDao() = db.sessionDao()

    // ─── v2.3.0 리포트용 집계 ───

    /** VO2max 시계열 (최근 N개 REAL 세션) */
    suspend fun getVo2maxSeries(limit: Int = 30): List<Pair<Long, Double>> =
        withContext(Dispatchers.IO) {
            db.sessionDao().getVo2maxSeries(limit).map { it.timestamp to it.vo2max }
        }

    /**
     * ACWR 계산 — Gabbett 공식.
     * Acute load = 최근 7일 TRIMP 합계.
     * Chronic load = 최근 28일 TRIMP 합계 / 4 (주당 평균).
     * 데이터 없음 → null. Chronic 0 → null (초기 데이터 부족).
     */
    suspend fun computeAcwr(): Float? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val day7 = now - 7L * 86_400_000L
        val day28 = now - 28L * 86_400_000L

        val points = db.sessionDao().getTrumpSince(day28)
        if (points.isEmpty()) return@withContext null

        val acute = points.filter { it.timestamp >= day7 }.sumOf { it.trimp_score }
        val chronic = points.sumOf { it.trimp_score } / 4.0
        if (chronic <= 0.0) return@withContext null

        (acute / chronic).toFloat()
    }

    /**
     * 주간 통계 — fromMs~toMs 기간.
     * 이번 주와 지난 주 비교를 위해 호출자가 범위를 직접 지정.
     */
    suspend fun getWeeklyStats(fromMs: Long, toMs: Long): WeeklyStats = withContext(Dispatchers.IO) {
        val dao = db.sessionDao()
        WeeklyStats(
            sessionCount = dao.getCountBetween(fromMs, toMs),
            totalDistanceM = dao.getTotalDistanceBetween(fromMs, toMs) ?: 0,
            maxReps = dao.getMaxRepsBetween(fromMs, toMs) ?: 0,
        )
    }

    /** 이번 주 월요일 00:00 epoch ms */
    fun currentWeekStartMs(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    /** 타입별 최근 단일 세션 → 상세 로드 */
    suspend fun loadLatestByType(sessionType: String): SessionDetail? = withContext(Dispatchers.IO) {
        val entity = db.sessionDao().getRecentByType(sessionType, 1).firstOrNull() ?: return@withContext null
        loadSession(entity.jsonFilePath)
    }

    /** 훈련 서브모드별 최근 세션 상세 */
    suspend fun loadLatestBySubMode(subMode: String): SessionDetail? = withContext(Dispatchers.IO) {
        val entity = db.sessionDao().getLatestBySubMode(subMode) ?: return@withContext null
        loadSession(entity.jsonFilePath)
    }

    private fun jsonToEntity(json: JSONObject, filePath: String): SessionEntity? {
        val result = json.optJSONObject("result") ?: return null
        val user = json.optJSONObject("user") ?: JSONObject()
        val config = json.optJSONObject("config") ?: JSONObject()
        val hr = json.optJSONObject("hr") ?: JSONObject()

        // v2: JSON의 "type" 또는 "trainingMode" 필드로 sessionType 결정
        val rawType = json.optString("type", "")
            .ifEmpty { json.optString("trainingMode", "") }
        val sessionType = resolveSessionType(rawType)

        return SessionEntity(
            sessionId = json.optString("session_id", filePath.hashCode().toString()),
            timestamp = try {
                java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.getDefault())
                    .parse(json.optString("timestamp"))?.time ?: 0L
            } catch (e: Exception) { 0L },
            maxLevel = result.optInt("max_level"),
            totalReps = result.optInt("total_reps"),
            finalScore = result.optDouble("final_score", 0.0),
            vo2max = result.optDouble("vo2max_beep", 0.0),
            hrAvg = hr.optInt("avg"),
            hrMax = hr.optInt("max"),
            totalTimeS = result.optInt("total_time_s"),
            totalDistanceM = result.optInt("total_distance_m"),
            gender = user.optString("gender", "MALE"),
            age = user.optInt("age", 30),
            shuttleDistanceM = config.optInt("shuttle_distance_m", 20),
            jsonFilePath = filePath,
            sessionType = sessionType,
        )
    }

    /**
     * JSON의 raw type 값을 표준 sessionType으로 변환.
     * - "REPEAT_ROUNDS"/"YOYO_IR1"/"EXTENDED_40M"/"SHUTTLE_LADDER" → "TRAINING"
     * - "interval"이 포함된 타입 → "INTERVAL"
     * - 그 외 또는 빈 값 → "REAL"
     */
    private fun resolveSessionType(rawType: String): String {
        val upper = rawType.uppercase()
        return when {
            upper in setOf("REPEAT_ROUNDS", "YOYO_IR1", "EXTENDED_40M", "SHUTTLE_LADDER") -> "TRAINING"
            upper.contains("INTERVAL") -> "INTERVAL"
            upper == "FREE" -> "FREE"
            else -> "REAL"
        }
    }

    /** 저장된 모든 세션 요약 (최신순). v2.0.4: IO Dispatcher로 이동 — 메인 스레드 ANR 방지 */
    suspend fun getAllSessions(): List<SessionSummary> = withContext(Dispatchers.IO) {
        getSessionFiles().mapNotNull { parseSessionSummary(it) }
    }

    /** Paginated session loading (avoids ANR on 100+ sessions). v2.0.4: IO Dispatcher */
    suspend fun getSessions(page: Int, pageSize: Int = 20): PaginatedResult = withContext(Dispatchers.IO) {
        val allFiles = getSessionFiles()
        val total = allFiles.size
        val start = page * pageSize
        val end = minOf(start + pageSize, total)
        if (start >= total) return@withContext PaginatedResult(emptyList(), total, page, true)

        val sessions = allFiles.subList(start, end).mapNotNull { file ->
            try { parseSessionSummary(file) } catch (e: Exception) { null }
        }
        PaginatedResult(sessions, total, page, end >= total)
    }

    /** 특정 세션의 전체 JSON 로드. v2.0.4: IO Dispatcher */
    suspend fun loadSession(filePath: String): SessionDetail? = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject(File(filePath).readText())
            parseSessionDetail(json)
        } catch (e: Exception) {
            null
        }
    }

    /** Export session to CSV format */
    fun exportToCsv(detail: SessionDetail): String {
        val sb = StringBuilder()
        sb.appendLine("CB Shuttle Run Helper - Session Report")
        sb.appendLine("Date,${detail.timestamp}")
        sb.appendLine("Gender,${detail.gender}")
        sb.appendLine("Age,${detail.age}")
        sb.appendLine("Distance,${detail.shuttleDistanceM}m")
        sb.appendLine()
        sb.appendLine("--- Results ---")
        sb.appendLine("Max Level,${detail.maxLevel}")
        sb.appendLine("Total Reps,${detail.totalReps}")
        sb.appendLine("Total Distance,${detail.totalDistanceM}m")
        sb.appendLine("Total Time,${detail.totalTimeS}s")
        sb.appendLine("Final Score,${detail.finalScore}")
        sb.appendLine("VO2max,${detail.vo2max}")
        sb.appendLine()
        sb.appendLine("--- Heart Rate ---")
        sb.appendLine("Average HR,${detail.hrAvg}")
        sb.appendLine("Max HR,${detail.hrMax}")
        sb.appendLine("HRV (RMSSD),${detail.hrvPostRmssd}")
        sb.appendLine()
        sb.appendLine("--- Gait Metrics (Estimated) ---")
        sb.appendLine("Avg GCT,${detail.avgGctMs}ms")
        sb.appendLine("Avg Stride Length,${detail.avgStrideLengthM}m")
        sb.appendLine("Asymmetry,${detail.asymmetryPct}%")
        sb.appendLine("Peak Impact,${detail.peakImpactG}g")
        sb.appendLine()
        sb.appendLine("--- Derived Metrics ---")
        sb.appendLine("EPOC,${detail.epocMl}ml")
        sb.appendLine("TRIMP,${detail.trimpScore}")
        sb.appendLine("Running Power,${detail.runningPowerW}W")
        sb.appendLine("Calories,${detail.caloriesKcal}kcal")
        sb.appendLine("Fatigue Index,${detail.fatigueIndex}")
        sb.appendLine()
        if (detail.hrSamples.isNotEmpty()) {
            sb.appendLine("--- HR Timeline ---")
            sb.appendLine("Second,BPM")
            detail.hrSamples.forEachIndexed { i, hr -> sb.appendLine("$i,$hr") }
        }
        if (detail.levelDetails.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("--- Level Details ---")
            sb.appendLine("Level,Avg HR,Cadence,GCT(ms),Stride(m),Impact(g),Power(W)")
            detail.levelDetails.forEach { ld ->
                sb.appendLine("${ld.level},${ld.avgHr},${ld.avgCadence},${ld.avgGctMs},${ld.avgStrideLengthM},${ld.avgImpactG},${ld.powerW}")
            }
        }
        return sb.toString()
    }

    private fun getSessionFiles(): List<File> {
        val baseDir = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS),
            "ShuttleRun"
        )
        if (!baseDir.exists()) return emptyList()
        return baseDir.walkTopDown()
            .filter { it.extension == "json" }
            .sortedByDescending { it.lastModified() }
            .toList()
    }

    private fun parseSessionSummary(file: File): SessionSummary? {
        return try {
            val json = JSONObject(file.readText())
            val result = json.optJSONObject("result") ?: return null
            val rawType = json.optString("type", "")
                .ifBlank { json.optString("trainingMode", "") }
            SessionSummary(
                filePath = file.absolutePath,
                timestamp = json.optString("timestamp", ""),
                maxLevel = result.optInt("max_level"),
                totalReps = result.optInt("total_reps"),
                finalScore = result.optDouble("final_score", 0.0),
                vo2max = result.optDouble("vo2max_beep", 0.0),
                hrMax = json.optJSONObject("hr")?.optInt("max") ?: 0,
                hrAvg = json.optJSONObject("hr")?.optInt("avg") ?: 0,
                totalTimeS = result.optInt("total_time_s"),
                totalDistanceM = result.optInt("total_distance_m"),
                sessionType = resolveSessionType(rawType),
            )
        } catch (e: Exception) {
            null
        }
    }

    private fun parseSessionDetail(json: JSONObject): SessionDetail {
        val result = json.optJSONObject("result") ?: JSONObject()
        val hr = json.optJSONObject("hr") ?: JSONObject()
        val gait = json.optJSONObject("gait") ?: JSONObject()
        val derived = json.optJSONObject("derived") ?: JSONObject()
        val user = json.optJSONObject("user") ?: JSONObject()
        val config = json.optJSONObject("config") ?: JSONObject()
        val recoveryTracking = json.optJSONObject("recovery_tracking") ?: JSONObject()
        val fatigue = json.optJSONObject("fatigue") ?: JSONObject()

        // HR 시계열
        val hrSamples = mutableListOf<Int>()
        val hrArray = hr.optJSONArray("samples")
        if (hrArray != null) {
            for (i in 0 until hrArray.length()) hrSamples.add(hrArray.optInt(i))
        }

        // HR Zone 분포
        val hrZones = mutableListOf<Double>()
        val zonesArray = derived.optJSONArray("hr_zone_distribution")
        if (zonesArray != null) {
            for (i in 0 until zonesArray.length()) hrZones.add(zonesArray.optDouble(i))
        }

        // 레벨별 상세
        val levelDetails = mutableListOf<LevelDetailDto>()
        val levelsArray = json.optJSONArray("level_details")
        if (levelsArray != null) {
            for (i in 0 until levelsArray.length()) {
                val ld = levelsArray.getJSONObject(i)
                levelDetails.add(LevelDetailDto(
                    level = ld.optInt("level"),
                    avgHr = ld.optInt("avg_hr"),
                    avgCadence = ld.optInt("avg_cadence"),
                    avgGctMs = ld.optDouble("avg_gct_ms"),
                    avgStrideLengthM = ld.optDouble("avg_stride_length_m"),
                    avgTurnEfficiencyMs = ld.optInt("avg_turn_efficiency_ms"),
                    runningEconomy = ld.optDouble("running_economy"),
                    avgImpactG = ld.optDouble("avg_impact_g"),
                    powerW = ld.optDouble("power_w"),
                ))
            }
        }

        // Recovery curve
        val recoveryCurve = mutableListOf<Int>()
        val curveArray = recoveryTracking.optJSONArray("curve")
        if (curveArray != null) {
            for (i in 0 until curveArray.length()) recoveryCurve.add(curveArray.optInt(i))
        }

        return SessionDetail(
            timestamp = json.optString("timestamp"),
            gender = user.optString("gender", "MALE"),
            age = user.optInt("age", 30),
            shuttleDistanceM = config.optInt("shuttle_distance_m", 20),
            maxLevel = result.optInt("max_level"),
            totalReps = result.optInt("total_reps"),
            totalDistanceM = result.optInt("total_distance_m"),
            totalTimeS = result.optInt("total_time_s"),
            finalScore = result.optDouble("final_score"),
            vo2max = result.optDouble("vo2max_beep"),
            hrSamples = hrSamples,
            hrAvg = hr.optInt("avg"),
            hrMax = hr.optInt("max"),
            recovery30s = hr.optInt("recovery_30s"),
            recovery60s = hr.optInt("recovery_60s"),
            hrvPostRmssd = hr.optDouble("hrv_post_rmssd"),
            // Gait
            avgGctMs = gait.optDouble("avg_gct_ms"),
            avgVerticalOscCm = gait.optDouble("avg_vertical_osc_cm"),
            avgStrideLengthM = gait.optDouble("avg_stride_length_m"),
            asymmetryPct = gait.optDouble("asymmetry_pct"),
            totalImpactLoad = gait.optDouble("total_impact_load"),
            avgTurnEfficiencyMs = gait.optInt("avg_turn_efficiency_ms"),
            gctFadePct = gait.optDouble("gct_fade_pct"),
            strideFadePct = gait.optDouble("stride_fade_pct"),
            peakImpactG = gait.optDouble("peak_impact_g"),
            // Derived
            epocMl = derived.optDouble("epoc_ml"),
            trimpScore = derived.optDouble("trimp"),
            runningPowerW = derived.optDouble("running_power_w"),
            fatigueIndex = derived.optDouble("fatigue_index"),
            cardiacDriftPct = derived.optDouble("cardiac_drift_pct"),
            caloriesKcal = derived.optDouble("calories_kcal"),
            hrZoneDistribution = hrZones,
            // Level details
            levelDetails = levelDetails,
            // Recovery tracking
            recoveryHrr1 = recoveryTracking.optInt("hrr1"),
            recoveryRating = recoveryTracking.optString("rating", ""),
            recoveryCurve = recoveryCurve,
            // Fatigue
            fatigueType = fatigue.optString("type", ""),
            fatigueDescription = fatigue.optString("description", ""),
            fatigueRecommendation = fatigue.optString("recommendation", ""),
            // Confidence
            gaitConfidenceNote = gait.optString("confidence_note", ""),
        )
    }
}

data class WeeklyStats(
    val sessionCount: Int,
    val totalDistanceM: Int,
    val maxReps: Int,
)

data class PaginatedResult(
    val sessions: List<SessionSummary>,
    val totalCount: Int,
    val currentPage: Int,
    val isLastPage: Boolean
)

data class SessionSummary(
    val filePath: String,
    val timestamp: String,
    val maxLevel: Int,
    val totalReps: Int,
    val finalScore: Double,
    val vo2max: Double,
    val hrMax: Int,
    val hrAvg: Int,
    val totalTimeS: Int,
    val totalDistanceM: Int,
    val sessionType: String = "REAL",
)

data class SessionDetail(
    val timestamp: String,
    val gender: String,
    val age: Int,
    val shuttleDistanceM: Int,
    val maxLevel: Int,
    val totalReps: Int,
    val totalDistanceM: Int,
    val totalTimeS: Int,
    val finalScore: Double,
    val vo2max: Double,
    val hrSamples: List<Int>,
    val hrAvg: Int,
    val hrMax: Int,
    val recovery30s: Int,
    val recovery60s: Int,
    val hrvPostRmssd: Double,
    val avgGctMs: Double,
    val avgVerticalOscCm: Double,
    val avgStrideLengthM: Double,
    val asymmetryPct: Double,
    val totalImpactLoad: Double,
    val avgTurnEfficiencyMs: Int,
    val gctFadePct: Double,
    val strideFadePct: Double,
    val peakImpactG: Double,
    val epocMl: Double,
    val trimpScore: Double,
    val runningPowerW: Double,
    val fatigueIndex: Double,
    val cardiacDriftPct: Double,
    val caloriesKcal: Double,
    val hrZoneDistribution: List<Double>,
    val levelDetails: List<LevelDetailDto>,
    // Recovery
    val recoveryHrr1: Int = 0,
    val recoveryRating: String = "",
    val recoveryCurve: List<Int> = emptyList(),
    // Fatigue
    val fatigueType: String = "",
    val fatigueDescription: String = "",
    val fatigueRecommendation: String = "",
    // Confidence
    val gaitConfidenceNote: String = "",
)

data class LevelDetailDto(
    val level: Int,
    val avgHr: Int,
    val avgCadence: Int,
    val avgGctMs: Double,
    val avgStrideLengthM: Double,
    val avgTurnEfficiencyMs: Int,
    val runningEconomy: Double,
    val avgImpactG: Double,
    val powerW: Double,
)
