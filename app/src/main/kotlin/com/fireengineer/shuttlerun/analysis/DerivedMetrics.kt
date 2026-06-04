package com.fireengineer.shuttlerun.analysis

import com.fireengineer.shuttlerun.shared.DerivedMetricsData
import com.fireengineer.shuttlerun.shared.GaitMetrics
import com.fireengineer.shuttlerun.shared.LevelDetail
import com.fireengineer.shuttlerun.shared.ShuttleRunStages
import com.fireengineer.shuttlerun.util.estimateMaxHr
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max

/**
 * HR + IMU + 환경 데이터에서 복합 파생 지표를 계산.
 *
 * 알고리즘 출처 — 검증된 공식과 자체 휴리스틱을 구분한다(정직성, audit 2026-06-03):
 *
 * [검증된 published 공식]
 * - TRIMP: Banister (1991) — HR 기반 트레이닝 임펄스 (b=1.92 남/1.67 여)
 * - 칼로리: Keytel et al. (2005) — HR·나이·성별 기반 에너지 소비 공식
 * - 러닝 cost 상수 0.98 J/(kg·m): di Prampero (2005)
 * - 심박드리프트 기준(>5%): Uphill Athlete 가이드
 *
 * [자체 휴리스틱 — 개념만 차용, 이 구현의 정확도는 미검증. 참고용]
 * - EPOC: Firstbeat의 EPOC '개념'을 본뜬 자체 누적 모델.
 *         Firstbeat 독점 알고리즘이 아니며, 그쪽의 r=0.89 정확도는 본 구현에 적용되지 않는다.
 * - 러닝파워: di Prampero cost 상수 위에 자체 턴-에너지 가산을 얹은 추정 (Garmin/COROS 방식과 무관).
 * - 피로지수: GCT↑ + 케이던스↓ + HR↑ 정규화 복합 (자체 설계).
 *
 * WHY(audit 2026-06-03): 기존 주석이 EPOC/러닝파워를 Firstbeat/Garmin '방식'으로 표기해
 * 검증된 알고리즘처럼 보였으나 실제로는 자체 휴리스틱. 추정으로 재라벨.
 */
object DerivedMetrics {

    /**
     * 세션 종료 후 모든 파생 지표를 일괄 계산.
     *
     * @param hrSamples 1초 간격 HR (BPM) 리스트
     * @param gaitMetrics GaitAnalyzer 결과
     * @param levelDetails 레벨별 상세 데이터
     * @param bodyWeightKg 체중 (kg, 0이면 70 기본값)
     * @param age 나이
     * @param isMale 성별
     * @param maxLevel 최종 도달 레벨
     * @param totalTimeSec 총 운동 시간
     * @param altitudeM 운동 고도 (m)
     */
    fun compute(
        hrSamples: List<Int>,
        gaitMetrics: GaitMetrics,
        levelDetails: List<LevelDetail>,
        bodyWeightKg: Double = 70.0,
        age: Int = 30,
        isMale: Boolean = true,
        maxLevel: Int = 1,
        totalTimeSec: Int = 0,
        altitudeM: Double = 0.0,
        restHr: Int = 60
    ): DerivedMetricsData {
        val maxHr = estimateMaxHr(age)
        val weight = if (bodyWeightKg > 0) bodyWeightKg else 70.0

        return DerivedMetricsData(
            epocMl = computeEPOC(hrSamples, maxHr),
            trimpScore = computeTRIMP(hrSamples, maxHr, isMale, restHr),
            runningPowerW = computeAvgPower(levelDetails, weight),
            peakPowerW = computePeakPower(levelDetails, weight),
            // WHY(audit 2026-06-03): fatigueIndex = 신경근 피로 복합지수(GCT+케이던스+HR).
            // 기존엔 동일 값을 neuromuscularFatigueScore에도 중복 저장해 리포트에 같은 숫자가
            // "복합 피로지수"·"신경근 피로" 두 게이지로 보였음 → 중복 필드 제거, 단일 지표로 통합.
            fatigueIndex = computeNeuromuscularFatigue(gaitMetrics, hrSamples),
            cardiacDriftPct = computeCardiacDrift(hrSamples),
            runningEconomyFirst = computeRunningEconomyHalf(levelDetails, first = true),
            runningEconomyLast = computeRunningEconomyHalf(levelDetails, first = false),
            predictedMaxLevel = 0.0,  // 실시간 예측은 별도 (LevelPredictor)
            caloriesKcal = computeCalories(hrSamples, weight, age, isMale),
            hrZoneDistribution = computeHrZones(hrSamples, maxHr).toMutableList(),
            altitudeCorrectionFactor = computeAltitudeCorrection(altitudeM)
        )
    }

    // === EPOC (Excess Post-Exercise Oxygen Consumption) ===
    // 자체 누적 휴리스틱 (Firstbeat EPOC '개념'만 차용, 실제 Firstbeat 알고리즘 아님 — 미검증).
    // %VO2max 기반 단계적 축적: <30%면 미미, >50%면 연속 축적, 기울기는 강도에 비례.
    private fun computeEPOC(hrSamples: List<Int>, maxHr: Int): Double {
        if (hrSamples.size < 10 || maxHr <= 0) return 0.0

        var epoc = 0.0
        val dt = 1.0 / 60.0  // 1초 = 1/60분

        for (hr in hrSamples) {
            val hrRatio = hr.toDouble() / maxHr
            // %VO2max ≈ (HR% - 0.37) / 0.64 (간이 Swain 공식)
            val vo2Pct = ((hrRatio - 0.37) / 0.64).coerceIn(0.0, 1.0)

            // EPOC 축적률: 저강도(<30%)면 거의 0, 고강도면 급증
            val accumulationRate = when {
                vo2Pct < 0.30 -> 0.1 * vo2Pct
                vo2Pct < 0.50 -> 0.5 * vo2Pct
                vo2Pct < 0.75 -> 2.0 * vo2Pct
                else -> 5.0 * vo2Pct  // 고강도
            }

            // 감쇠: 0.995/sec → 12분 동안 저강도는 97% 감쇠, 고강도는 축적 우세 (감사 #11)
            epoc = epoc * 0.995 + accumulationRate * dt
        }

        return epoc.coerceIn(0.0, 200.0)  // ml O2/kg
    }

    // === TRIMP (Training Impulse) ===
    // Banister (1991): TRIMP = Σ(duration × HRratio × e^(b × HRratio))
    // b = 1.92 (남), 1.67 (여)
    private fun computeTRIMP(hrSamples: List<Int>, maxHr: Int, isMale: Boolean, restHr: Int = 60): Double {
        if (hrSamples.isEmpty() || maxHr <= 0) return 0.0
        val b = if (isMale) 1.92 else 1.67

        var trimp = 0.0
        for (hr in hrSamples) {
            val hrReserve = (hr.toDouble() - restHr) / (maxHr - restHr)
            val hrR = hrReserve.coerceIn(0.0, 1.0)
            trimp += (1.0 / 60.0) * hrR * exp(b * hrR)  // 1초 = 1/60분
        }

        return trimp.coerceIn(0.0, 500.0)
    }

    // === 러닝 파워 (W) — 자체 추정 휴리스틱 ===
    // 직선 구간: P = 체중 × 속도(m/s) × cost_of_running. cost 상수 0.98 J/(kg·m)는 di Prampero (2005, flat).
    // 턴 에너지: 감속→재가속 = mv² 손실/회복을 자체 가산 (검증된 파워미터 방식 아님 — 추정).
    private fun computeAvgPower(levelDetails: List<LevelDetail>, weightKg: Double): Double {
        if (levelDetails.isEmpty()) return 0.0

        var totalPowerSeconds = 0.0
        var totalSeconds = 0

        for (ld in levelDetails) {
            val stage = ShuttleRunStages.stages.getOrNull(ld.level - 1) ?: continue
            val speedMs = stage.speedKmh / 3.6
            val reps = stage.reps
            val repSec = stage.secondsPerRep

            // 직선 구간 파워
            val steadyPower = weightKg * speedMs * COST_OF_RUNNING_FLAT

            // 턴 에너지 비용: 0.5mv² 감속 + 0.5mv² 재가속 = mv²
            val turnEnergy = weightKg * speedMs * speedMs  // J per turn
            val turnPowerAddition = turnEnergy / repSec  // W 추가

            val totalPower = steadyPower + turnPowerAddition

            totalPowerSeconds += totalPower * (reps * repSec)
            totalSeconds += (reps * repSec).toInt()
        }

        return if (totalSeconds > 0) totalPowerSeconds / totalSeconds else 0.0
    }

    private fun computePeakPower(levelDetails: List<LevelDetail>, weightKg: Double): Double {
        if (levelDetails.isEmpty()) return 0.0
        val lastLevel = levelDetails.last()
        val stage = ShuttleRunStages.stages.getOrNull(lastLevel.level - 1) ?: return 0.0
        val speedMs = stage.speedKmh / 3.6
        val repSec = stage.secondsPerRep

        val steadyPower = weightKg * speedMs * COST_OF_RUNNING_FLAT
        val turnPower = weightKg * speedMs * speedMs / repSec
        return steadyPower + turnPower
    }

    // === 심박 드리프트 (Cardiac Drift) ===
    // 전반부 평균 HR vs 후반부 평균 HR, 같은 레벨 기준
    // >5% = 유산소역치 초과 (Uphill Athlete 기준)
    private fun computeCardiacDrift(hrSamples: List<Int>): Double {
        if (hrSamples.size < 20) return 0.0
        val mid = hrSamples.size / 2
        val firstHalf = hrSamples.subList(0, mid).filter { it > 0 }
        val secondHalf = hrSamples.subList(mid, hrSamples.size).filter { it > 0 }

        if (firstHalf.isEmpty() || secondHalf.isEmpty()) return 0.0

        val firstAvg = firstHalf.average()
        val secondAvg = secondHalf.average()

        return if (firstAvg > 0) ((secondAvg - firstAvg) / firstAvg * 100.0) else 0.0
    }

    // === 러닝이코노미 전반/후반 ===
    private fun computeRunningEconomyHalf(
        levelDetails: List<LevelDetail>,
        first: Boolean
    ): Double {
        if (levelDetails.size < 2) return 0.0
        val mid = levelDetails.size / 2
        val half = if (first) levelDetails.subList(0, mid) else levelDetails.subList(mid, levelDetails.size)
        val validEntries = half.filter { it.runningEconomy > 0 }
        return if (validEntries.isNotEmpty()) validEntries.map { it.runningEconomy }.average() else 0.0
    }

    // === 칼로리 (kcal) ===
    // Keytel et al. (2005): VO2 ≈ f(HR, age, sex) → 칼로리
    // 남: kcal/min = (-55.0969 + 0.6309×HR + 0.1988×kg + 0.2017×age) / 4.184
    // 여: kcal/min = (-20.4022 + 0.4472×HR - 0.1263×kg + 0.074×age) / 4.184
    private fun computeCalories(
        hrSamples: List<Int>,
        weightKg: Double,
        age: Int,
        isMale: Boolean
    ): Double {
        if (hrSamples.isEmpty()) return 0.0

        var totalCal = 0.0
        for (hr in hrSamples) {
            if (hr < 50) continue  // 비정상 값 무시
            val kcalPerMin = if (isMale) {
                (-55.0969 + 0.6309 * hr + 0.1988 * weightKg + 0.2017 * age) / 4.184
            } else {
                (-20.4022 + 0.4472 * hr - 0.1263 * weightKg + 0.074 * age) / 4.184
            }
            totalCal += max(0.0, kcalPerMin) / 60.0  // 1초 = 1/60분
        }

        return totalCal
    }

    // === HR Zone 분포 ===
    // Zone 1: <60% | Zone 2: 60-70% | Zone 3: 70-80% | Zone 4: 80-90% | Zone 5: >90%
    private fun computeHrZones(hrSamples: List<Int>, maxHr: Int): List<Double> {
        if (hrSamples.isEmpty() || maxHr <= 0) return listOf(0.0, 0.0, 0.0, 0.0, 0.0)

        val counts = IntArray(5)
        for (hr in hrSamples) {
            val pct = hr.toDouble() / maxHr * 100
            when {
                pct < 60 -> counts[0]++
                pct < 70 -> counts[1]++
                pct < 80 -> counts[2]++
                pct < 90 -> counts[3]++
                else -> counts[4]++
            }
        }

        val total = hrSamples.size.toDouble()
        return counts.map { (it / total * 100.0) }
    }

    // === 신경근 피로 점수 (= 복합 피로지수) ===
    // GCT 페이드(↑) + 케이던스 페이드(↓) + HR 드리프트(↑) 정규화 가중합. 각 0~33점, 합산 0~100. 자체 설계.
    private fun computeNeuromuscularFatigue(
        gaitMetrics: GaitMetrics,
        hrSamples: List<Int>
    ): Double {
        // GCT 기여: 페이드 20%+ 이면 33점 만점
        val gctScore = (gaitMetrics.gctFadePct / 20.0 * 33.0).coerceIn(0.0, 33.0)

        // 케이던스 기여: 페이드 15%+ 이면 33점
        val cadenceScore = (gaitMetrics.cadenceFadePct / 15.0 * 33.0).coerceIn(0.0, 33.0)

        // HR 기여: 드리프트 10%+ 이면 34점
        val drift = abs(computeCardiacDrift(hrSamples))
        val hrScore = (drift / 10.0 * 34.0).coerceIn(0.0, 34.0)

        return gctScore + cadenceScore + hrScore
    }

    // === 고도 보정 ===
    // 해발 1000m당 VO2max ~6.3% 감소 (Wehrlin & Hallén, 2006)
    // 보정 계수: 해수면 대비 동일 노력 시 추가 부하
    private fun computeAltitudeCorrection(altitudeM: Double): Double {
        if (altitudeM < 300) return 1.0  // 300m 미만은 보정 불필요
        return 1.0 + (altitudeM / 1000.0 * 0.063)
    }

    // === 상수 ===
    private const val COST_OF_RUNNING_FLAT = 0.98  // J/(kg·m), di Prampero (2005)
}
