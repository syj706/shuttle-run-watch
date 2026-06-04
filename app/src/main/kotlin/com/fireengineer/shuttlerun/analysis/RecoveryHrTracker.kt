package com.fireengineer.shuttlerun.analysis

/**
 * 회복 심박수 추적.
 * 테스트 종료 후 1분간 심박수 하강률을 기록.
 * 1분 회복심박(HRR1) = 운동직후 심박 - 1분후 심박
 * HRR1 > 30: 양호, 20-30: 보통, < 20: 미흡
 */
class RecoveryHrTracker {

    private var peakHr: Int = 0
    private var hrAt60s: Int = 0
    private var isTracking = false
    private var startTimeMs: Long = 0
    private val hrSamples = mutableListOf<Pair<Long, Int>>() // (timestamp, hr)

    fun startTracking(currentHr: Int) {
        peakHr = currentHr
        isTracking = true
        startTimeMs = System.currentTimeMillis()
        hrSamples.clear()
        hrSamples.add(Pair(0L, currentHr))
    }

    /** 심박 샘플 추가 (1초마다 호출) */
    fun addSample(hr: Int) {
        if (!isTracking) return
        val elapsed = System.currentTimeMillis() - startTimeMs
        hrSamples.add(Pair(elapsed, hr))

        if (elapsed >= 60_000 && hrAt60s == 0) {
            hrAt60s = hr
            isTracking = false
        }
    }

    /** 1분 회복심박 (HRR1) */
    fun getRecoveryHr(): Int {
        return if (hrAt60s > 0) peakHr - hrAt60s else 0
    }

    /** 회복심박 등급 */
    fun getRating(): String {
        val hrr = getRecoveryHr()
        return when {
            hrr >= 40 -> "우수"
            hrr >= 30 -> "양호"
            hrr >= 20 -> "보통"
            hrr > 0 -> "미흡"
            else -> "측정중"
        }
    }

    fun getPeakHr(): Int = peakHr
    fun getHrAt60s(): Int = hrAt60s
    fun getSamples(): List<Pair<Long, Int>> = hrSamples.toList()
    fun isComplete(): Boolean = hrAt60s > 0
}
