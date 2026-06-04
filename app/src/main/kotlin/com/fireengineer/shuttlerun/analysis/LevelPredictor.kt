package com.fireengineer.shuttlerun.analysis

import com.fireengineer.shuttlerun.data.WorkoutRecord

/**
 * HR 기반 최대 레벨 예측.
 * 과거 3~5회 테스트 데이터에서 "어떤 HR에서 어떤 레벨까지 갔는지" 학습.
 * 현재 HR 추세와 비교해서 예상 최대 레벨 산출.
 */
object LevelPredictor {

    /**
     * 과거 기록으로부터 예측.
     * 간단한 선형 보간: 현재 HR이 과거 동일 시점 대비 높으면 → 예측 하향
     */
    fun predict(
        currentLevel: Int,
        currentHr: Int,
        pastRecords: List<WorkoutRecord>
    ): Double? {
        if (pastRecords.size < 3 || currentHr == 0) return null

        // 과거 기록에서 평균 최대 레벨
        val avgMaxLevel = pastRecords.map { it.maxLevel }.average()

        // 과거 기록의 평균 최대 심박수
        val avgMaxHr = pastRecords.filter { it.maxHeartRate > 0 }
            .map { it.maxHeartRate }.average()

        if (avgMaxHr <= 0) return null

        // 현재 HR이 평균 최대 HR의 몇 %인지
        val hrRatio = currentHr.toDouble() / avgMaxHr

        // 현재 레벨에서 HR 비율 기반으로 남은 여력 추정
        // hrRatio가 0.9 이상이면 거의 한계에 가까움
        val remainingCapacity = (1.0 - hrRatio).coerceIn(0.0, 0.5)
        val predictedExtra = remainingCapacity * avgMaxLevel * 0.5

        return (currentLevel + predictedExtra).coerceIn(
            currentLevel.toDouble(),
            13.0
        )
    }
}
