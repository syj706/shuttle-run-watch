package com.fireengineer.shuttlerun.shared

/**
 * 소방공무원 체력검정 점수 기준표 — 왕복오래달리기(회) 종목.
 *
 * 출처(공식 ●●●●●): 「소방공무원 체력관리 규칙」[별표] 체력검정 점수 기준표(제11조 관련)
 *   - 소방청 예규, 시행 2024-08-01 (행정규칙일련번호 2100000245114)
 *   - 국가법령정보센터 OPEN API로 원문 별표 PDF 직접 확인 (2026-06-03)
 *
 * 종목 구조: 6종목, 총 70점 만점.
 *   - 왕복오래달리기는 1~20점 종목(이 종목만 20점), 나머지 5종목은 1~10점.
 *
 * 연령대별 보정치(제11조): **6종목 합산 취득점수(총점)에 가산**한다.
 *   - 31세 이하: 0.8점 / 32~54세: 1세당 0.8점씩 추가 / 55세 이상: 20점
 *   - 평정점 = 취득점수 / 14 (취득점수가 70점 초과 시 평정점 5점 만점)
 *   ⚠ 보정치는 **총점 기준**이므로, 단일 종목(왕복) 점수에 더하면 안 된다.
 *     이 앱은 왕복 1종목만 측정하므로 종목 점수(1~20, raw)만 정본으로 노출한다.
 *     getAgeAdjustment는 6종목 전부 구현 시 총점에 쓰기 위한 참고용으로만 유지.
 *
 * ⚠ 2027(채용)·2028(체력관리 규칙 개정, 시행 2028-01-01, 남녀 동일 기준 추진)부터
 *   기준이 바뀔 예정. 그때 별표를 다시 받아 갱신할 것. (PROGRESS/AUDIT 참조)
 */
object ScoringTable {

    enum class Gender { MALE, FEMALE }

    // 점수 s(1~20)를 얻는 최소 회수. "reps >= minReps[s-1] 인 최대 s" 가 종목 점수.
    // minReps[0] = 0 → 12회 이하도 1점(이 규칙엔 0점 없음, 최저 1점).
    // 공식 별표(남): 1=12이하, 2=13~18, 3=19~24, 4=25~30, 5=31~35, 6=36~40, 7=41~45,
    //   8=46~49, 9=50~53, 10=54~57, 11=58~60, 12=61~63, 13=64~65, 14=66~67, 15=68~69,
    //   16=70~72, 17=73~75, 18=76~79, 19=80~84, 20=85이상
    private val maleMinReps = intArrayOf(
        0, 13, 19, 25, 31, 36, 41, 46, 50, 54, 58, 61, 64, 66, 68, 70, 73, 76, 80, 85
    )

    // 공식 별표(여): 1=6이하, 2=7~10, 3=11~13, 4=14~16, 5=17~19, 6=20~22, 7=23~25,
    //   8=26~28, 9=29~31, 10=32~33, 11=34~35, 12=36~37, 13=38~39, 14=40~41, 15=42~43,
    //   16=44~45, 17=46~48, 18=49~51, 19=52~55, 20=56이상
    private val femaleMinReps = intArrayOf(
        0, 7, 11, 14, 17, 20, 23, 26, 29, 32, 34, 36, 38, 40, 42, 44, 46, 49, 52, 56
    )

    /** 왕복 회수 → 종목 측정점수 (1~20). 별표 기준 정확 매핑. */
    fun getRawScore(totalReps: Int, gender: Gender): Int {
        val bounds = when (gender) {
            Gender.MALE -> maleMinReps
            Gender.FEMALE -> femaleMinReps
        }
        for (score in 20 downTo 1) {
            if (totalReps >= bounds[score - 1]) return score
        }
        return 1  // 이론상 도달 불가(minReps[0]=0) — 방어
    }

    /**
     * 연령대별 보정치 (제11조) — **6종목 총점에 가산하는 값**.
     * 단일 종목 점수에 더하지 말 것(규정 위반). 6종목 총점 기능 구현 시 사용.
     *
     * 연령 = 체력검정 실시일이 포함된 연도의 12월 31일 기준 만 나이.
     */
    fun getAgeAdjustment(age: Int): Double = when {
        age <= 31 -> 0.8
        age in 32..54 -> (age - 31) * 0.8
        else -> 20.0
    }

    /**
     * 왕복오래달리기 **종목 점수**(1~20, raw). 단일 종목 측정 앱이므로 연령보정은 더하지 않는다
     * (연령보정은 6종목 총점 기준). Double 반환은 기존 호출부 호환용.
     */
    fun getFinalScore(totalReps: Int, gender: Gender, @Suppress("UNUSED_PARAMETER") age: Int): Double =
        getRawScore(totalReps, gender).toDouble()

    /** 목표 종목 점수(1~20) 달성에 필요한 최소 회수 */
    fun getRequiredReps(targetScore: Int, gender: Gender): Int {
        val bounds = when (gender) {
            Gender.MALE -> maleMinReps
            Gender.FEMALE -> femaleMinReps
        }
        return if (targetScore in 1..20) bounds[targetScore - 1] else 0
    }
}
