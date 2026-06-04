package com.fireengineer.shuttlerun.gamification

/**
 * 고스트 모드 — 자기 PR 대비 현재 페이스 비교.
 * "PR보다 2셔틀 앞서가는 중" / "PR 페이스에 1셔틀 뒤처짐"
 */
object GhostMode {

    data class GhostStatus(
        val diffReps: Int,         // +면 앞서감, -면 뒤처짐
        val message: String,
        val isAhead: Boolean
    )

    /** Per-level pace comparison between current run and ghost record */
    data class LevelComparison(
        val level: Int,
        val currentReps: Int,       // reps completed in this level (current run)
        val ghostReps: Int,         // reps completed in this level (ghost record)
        val currentAvgPaceS: Double, // avg seconds per rep (current)
        val ghostAvgPaceS: Double,   // avg seconds per rep (ghost)
        val paceDiffS: Double        // positive = slower than ghost
    )

    data class DetailedComparison(
        val levelComparisons: List<LevelComparison>,
        val overallStatus: GhostStatus
    )

    /**
     * Ghost record: per-level rep counts and pace.
     * Populate from past SessionData level details.
     */
    data class GhostRecord(
        val totalReps: Int,
        val durationSeconds: Int,
        val repsPerLevel: Map<Int, Int> = emptyMap(),       // level -> reps
        val pacePerLevel: Map<Int, Double> = emptyMap()     // level -> avg seconds/rep
    )

    /**
     * 현재 진행 상황과 PR 기록을 비교.
     * PR 기록이 없으면 null 반환.
     *
     * @param currentReps 현재까지 완료한 왕복 수
     * @param elapsedSeconds 현재 경과 시간
     * @param prTotalReps PR 총 왕복 수
     * @param prDurationSeconds PR 총 소요 시간
     */
    fun compare(
        currentReps: Int,
        elapsedSeconds: Double,
        prTotalReps: Int,
        prDurationSeconds: Int
    ): GhostStatus? {
        if (prTotalReps <= 0 || prDurationSeconds <= 0) return null

        // PR 기록의 같은 시간대 예상 왕복 수 (선형 보간)
        val prPace = prTotalReps.toDouble() / prDurationSeconds
        val expectedRepsAtTime = (prPace * elapsedSeconds).toInt()

        val diff = currentReps - expectedRepsAtTime

        val message = when {
            diff > 0 -> "PR보다 ${diff}셔틀 앞서감!"
            diff < 0 -> "PR 페이스에 ${-diff}셔틀 뒤처짐"
            else -> "PR 페이스와 동일"
        }

        return GhostStatus(
            diffReps = diff,
            message = message,
            isAhead = diff >= 0
        )
    }

    /**
     * Detailed per-level pace comparison against a ghost record.
     *
     * @param currentRepsPerLevel current run reps per level so far
     * @param currentPacePerLevel current run avg pace per level (seconds/rep)
     * @param ghostRecord the PR / ghost record to compare against
     * @param currentTotalReps total reps completed so far
     * @param elapsedSeconds total elapsed time
     */
    fun getDetailedComparison(
        currentRepsPerLevel: Map<Int, Int>,
        currentPacePerLevel: Map<Int, Double>,
        ghostRecord: GhostRecord,
        currentTotalReps: Int,
        elapsedSeconds: Double
    ): DetailedComparison {
        val allLevels = (currentRepsPerLevel.keys + ghostRecord.repsPerLevel.keys)
            .distinct().sorted()

        val levelComparisons = allLevels.map { level ->
            val curReps = currentRepsPerLevel[level] ?: 0
            val ghostReps = ghostRecord.repsPerLevel[level] ?: 0
            val curPace = currentPacePerLevel[level] ?: 0.0
            val ghostPace = ghostRecord.pacePerLevel[level] ?: 0.0

            LevelComparison(
                level = level,
                currentReps = curReps,
                ghostReps = ghostReps,
                currentAvgPaceS = curPace,
                ghostAvgPaceS = ghostPace,
                paceDiffS = if (ghostPace > 0) curPace - ghostPace else 0.0
            )
        }

        val overallStatus = compare(
            currentTotalReps, elapsedSeconds,
            ghostRecord.totalReps, ghostRecord.durationSeconds
        ) ?: GhostStatus(0, "No ghost data", true)

        return DetailedComparison(
            levelComparisons = levelComparisons,
            overallStatus = overallStatus
        )
    }
}
