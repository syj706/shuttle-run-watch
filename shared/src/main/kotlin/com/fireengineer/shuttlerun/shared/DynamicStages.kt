package com.fireengineer.shuttlerun.shared

/**
 * 거리에 따라 동적으로 비프 테스트 단계를 생성.
 *
 * 공식 Léger 프로토콜 (1988):
 * - Level 1: 8.0 km/h, Level 2: 9.0 km/h, 이후 +0.5 km/h씩 증가
 * - 셔틀 수: L1=7, L2-3=8, L4-5=9, L6-7=10, L8-10=11, L11-12=12, L13-15=13, ...
 * - 비프 간격 = 거리(m) / (속도(km/h) / 3.6)
 *
 * 출처: https://www.topendsports.com/testing/beep-table.htm
 *       https://en.wikipedia.org/wiki/Multi-stage_fitness_test
 *
 * 20m일 때 기존 ShuttleRunStages와 동일한 결과를 생성.
 * 다른 거리(10m, 15m, 25m, 30m 등)에서는 비프 간격만 조정, 속도/레벨 구조는 동일.
 */
object DynamicStages {

    /** Léger 프로토콜 속도 (km/h): Level 1 = 8.0, Level 2 = 9.0, 이후 +0.5 */
    private val SPEEDS = doubleArrayOf(
        8.0, 9.0, 9.5, 10.0, 10.5, 11.0, 11.5, 12.0, 12.5, 13.0,
        13.5, 14.0, 14.5, 15.0, 15.5, 16.0, 16.5, 17.0, 17.5, 18.0
    )

    /** Léger 프로토콜 셔틀 수 per level (21레벨까지) */
    private val REPS_PER_LEVEL = intArrayOf(
        7, 8, 8, 9, 9, 10, 10, 11, 11, 11,
        12, 12, 13, 13, 13, 14, 14, 15, 15, 16
    )

    /** 최대 레벨 수 */
    const val MAX_LEVELS = 20

    // WHY: getStateAtTime()이 100ms마다 호출 → generate() 매번 재생성 방지
    private val cache = mutableMapOf<Int, List<Stage>>()

    /**
     * 주어진 셔틀 거리로 동적 Stage 리스트 생성 (캐싱).
     *
     * @param distanceM 셔틀 거리 (m). 10~50 범위.
     * @return 동적으로 계산된 Stage 리스트
     */
    fun generate(distanceM: Int): List<Stage> = cache.getOrPut(distanceM) {
        val stages = mutableListOf<Stage>()
        var cumulativeReps = 0
        var cumulativeSeconds = 0

        // WHY: 공식 음원 실측 간격을 기준으로 거리 비례 스케일링.
        // 20m 실측 → 다른 거리는 (distance/20) 비율로 간격 조정.
        val actualIntervals = ShuttleRunStages.getActualIntervals()
        val scaleFactor = distanceM / 20.0

        for (i in 0 until MAX_LEVELS) {
            val level = i + 1
            val speedKmh = SPEEDS[i]
            val reps = REPS_PER_LEVEL[i]

            // 실측 간격이 있으면 스케일링, 없으면 수학적 계산 폴백
            val actualInterval = actualIntervals.find { it.first == level }?.second
            val secondsPerRep = if (actualInterval != null) {
                actualInterval * scaleFactor
            } else {
                // 폴백: 비프 간격 = 거리 / 속도(m/s)
                val speedMs = speedKmh / 3.6
                distanceM.toDouble() / speedMs
            }

            cumulativeReps += reps
            val durationSeconds = (secondsPerRep * reps).toInt()
            cumulativeSeconds += durationSeconds

            stages.add(Stage(
                level = level,
                reps = reps,
                secondsPerRep = secondsPerRep,
                speedKmh = speedKmh,
                cumulativeReps = cumulativeReps,
                durationSeconds = durationSeconds,
                cumulativeSeconds = cumulativeSeconds,
                distanceMeters = cumulativeReps * distanceM
            ))
        }

        stages
    }

    /** getStateAtTime의 동적 거리 버전 */
    fun getStateAtTime(elapsedSeconds: Double, distanceM: Int): PlaybackState {
        val stages = generate(distanceM)
        var accumulated = 0.0

        for (stage in stages) {
            val stageStart = accumulated
            val stageEnd = accumulated + stage.durationSeconds

            if (elapsedSeconds < stageEnd) {
                val timeInStage = elapsedSeconds - stageStart
                val repInStage = (timeInStage / stage.secondsPerRep).toInt() + 1
                val clampedRep = repInStage.coerceAtMost(stage.reps)
                val prevCumulative = if (stage.level == 1) 0 else stages[stage.level - 2].cumulativeReps
                val totalRepsNow = prevCumulative + clampedRep

                return PlaybackState(
                    level = stage.level,
                    repInStage = clampedRep,
                    totalRepsInStage = stage.reps,
                    totalReps = totalRepsNow,
                    speedKmh = stage.speedKmh,
                    secondsPerRep = stage.secondsPerRep,
                    timeInRep = timeInStage % stage.secondsPerRep,
                    isFinished = false
                )
            }
            accumulated = stageEnd
        }

        val lastStage = stages.last()
        return PlaybackState(
            level = lastStage.level,
            repInStage = lastStage.reps,
            totalRepsInStage = lastStage.reps,
            totalReps = lastStage.cumulativeReps,
            speedKmh = lastStage.speedKmh,
            secondsPerRep = lastStage.secondsPerRep,
            timeInRep = 0.0,
            isFinished = true
        )
    }
}
