package com.fireengineer.shuttlerun.phone.data

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * 리포트 화면 데이터 오케스트레이터 (v2.3.0).
 *
 * WHY: ReportScreen이 이전에는 단일 `latestSession: SessionDetail?`만 받았음.
 * 구간/훈련/자유/추이 탭 추가로 여러 타입의 비동기 데이터가 필요해져 ViewModel 도입.
 * AndroidViewModel — ApplicationContext로 Repository 생성 (Activity 생명주기 의존 없음).
 */
class ReportViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SessionRepository(application.applicationContext)

    // ─── 실전 탭 ───
    private val _latestRealSession = MutableStateFlow<SessionDetail?>(null)
    val latestRealSession: StateFlow<SessionDetail?> = _latestRealSession.asStateFlow()

    // ─── 구간 탭 ───
    private val _latestIntervalSession = MutableStateFlow<SessionDetail?>(null)
    val latestIntervalSession: StateFlow<SessionDetail?> = _latestIntervalSession.asStateFlow()

    // ─── 훈련 탭 ───
    private val _latestTrainingSession = MutableStateFlow<SessionDetail?>(null)
    val latestTrainingSession: StateFlow<SessionDetail?> = _latestTrainingSession.asStateFlow()

    private val _latestTrainingSubMode = MutableStateFlow<String?>(null)
    val latestTrainingSubMode: StateFlow<String?> = _latestTrainingSubMode.asStateFlow()

    // ─── 자유 탭 ───
    private val _latestFreeSession = MutableStateFlow<SessionDetail?>(null)
    val latestFreeSession: StateFlow<SessionDetail?> = _latestFreeSession.asStateFlow()

    // ─── 추이 탭 ───
    private val _vo2maxSeries = MutableStateFlow<List<Pair<Long, Double>>>(emptyList())
    val vo2maxSeries: StateFlow<List<Pair<Long, Double>>> = _vo2maxSeries.asStateFlow()

    private val _acwr = MutableStateFlow<Float?>(null)
    val acwr: StateFlow<Float?> = _acwr.asStateFlow()

    private val _thisWeek = MutableStateFlow<WeeklyStats?>(null)
    val thisWeek: StateFlow<WeeklyStats?> = _thisWeek.asStateFlow()

    private val _lastWeek = MutableStateFlow<WeeklyStats?>(null)
    val lastWeek: StateFlow<WeeklyStats?> = _lastWeek.asStateFlow()

    private val _insights = MutableStateFlow<List<ReportInsight>>(emptyList())
    val insights: StateFlow<List<ReportInsight>> = _insights.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                // 병렬 로딩 — 각 항목 독립 예외 처리 (한 항목 실패가 전체 크래시로 이어지지 않도록)
                runCatching { _latestRealSession.value = repository.loadLatestByType("REAL") }
                    .onFailure { Log.w(TAG, "loadLatestRealSession failed: ${it.message}") }

                runCatching { _latestIntervalSession.value = repository.loadLatestByType("INTERVAL") }
                    .onFailure { Log.w(TAG, "loadLatestIntervalSession failed: ${it.message}") }

                runCatching {
                    val entity = repository.sessionDao().getRecentByType("TRAINING", 1).firstOrNull()
                    _latestTrainingSubMode.value = entity?.trainingSubMode
                    _latestTrainingSession.value = entity?.let { repository.loadSession(it.jsonFilePath) }
                }.onFailure { Log.w(TAG, "loadLatestTrainingSession failed: ${it.message}") }

                runCatching { _latestFreeSession.value = repository.loadLatestByType("FREE") }
                    .onFailure { Log.w(TAG, "loadLatestFreeSession failed: ${it.message}") }

                runCatching { _vo2maxSeries.value = repository.getVo2maxSeries(30) }
                    .onFailure { Log.w(TAG, "getVo2maxSeries failed: ${it.message}") }

                runCatching { _acwr.value = repository.computeAcwr() }
                    .onFailure { Log.w(TAG, "computeAcwr failed: ${it.message}") }

                runCatching {
                    val weekStart = repository.currentWeekStartMs()
                    val lastWeekStart = weekStart - 7L * 86_400_000L
                    val now = System.currentTimeMillis()
                    _thisWeek.value = repository.getWeeklyStats(weekStart, now)
                    _lastWeek.value = repository.getWeeklyStats(lastWeekStart, weekStart)
                }.onFailure { Log.w(TAG, "getWeeklyStats failed: ${it.message}") }

                runCatching { _insights.value = buildInsights() }
                    .onFailure { Log.w(TAG, "buildInsights failed: ${it.message}") }

            } catch (e: Exception) {
                Log.e(TAG, "load() failed: ${e.message}", e)
            } finally {
                _isLoading.value = false
            }
        }
    }

    companion object {
        private const val TAG = "ReportViewModel"
    }

    private suspend fun buildInsights(): List<ReportInsight> {
        val result = mutableListOf<ReportInsight>()
        val acwrVal = repository.computeAcwr()

        // 인사이트 1: ACWR 과다 (경고 최소, 행동 가능한 안내)
        if (acwrVal != null && acwrVal > 1.5f) {
            result += ReportInsight(
                type = InsightType.LOAD_WARNING,
                message = "급성 부하 과다 (ACWR ${String.format("%.2f", acwrVal)}). 오늘은 가벼운 회복 러닝으로 부하를 낮추세요.",
                accentColor = InsightColor.WARNING
            )
        }

        // 인사이트 2: VO2max 상승 추이
        val vo2 = repository.getVo2maxSeries(7)
        if (vo2.size >= 2) {
            val oldest = vo2.last().second
            val newest = vo2.first().second
            val delta = newest - oldest
            if (delta > 0.5) {
                result += ReportInsight(
                    type = InsightType.VO2MAX_IMPROVE,
                    message = "최근 VO₂max +${"%.1f".format(delta)} ml/kg/min 향상. 이 흐름 유지하세요!",
                    accentColor = InsightColor.SUCCESS
                )
            }
        }

        // 인사이트 3: 후반 페이스 드롭 (실전 세션 기준)
        val realSession = _latestRealSession.value
        if (realSession != null && realSession.levelDetails.size >= 4) {
            val half = realSession.levelDetails.size / 2
            val firstHalfHr = realSession.levelDetails.take(half).map { it.avgHr }.average()
            val secondHalfHr = realSession.levelDetails.drop(half).map { it.avgHr }.average()
            val drift = if (firstHalfHr > 0) ((secondHalfHr - firstHalfHr) / firstHalfHr * 100) else 0.0
            if (drift > 10) {
                result += ReportInsight(
                    type = InsightType.PACE_DROP,
                    message = "후반 HR 상승 ${"%.0f".format(drift)}% — Z4 인터벌 훈련으로 심폐 지구력을 높이세요.",
                    accentColor = InsightColor.INFO
                )
            }
        }

        return result
    }
}

data class ReportInsight(
    val type: InsightType,
    val message: String,
    val accentColor: InsightColor
)

enum class InsightType { LOAD_WARNING, VO2MAX_IMPROVE, PACE_DROP }
enum class InsightColor { SUCCESS, WARNING, INFO }
