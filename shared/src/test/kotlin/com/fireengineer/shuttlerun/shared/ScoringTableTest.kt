package com.fireengineer.shuttlerun.shared

import org.junit.Assert.*
import org.junit.Test

/**
 * 공식 출처: 「소방공무원 체력관리 규칙」[별표] 체력검정 점수 기준표(제11조 관련),
 * 소방청 예규, 시행 2024-08-01. 국가법령정보센터 원문 PDF로 검증 (2026-06-03).
 *
 * 왕복오래달리기(회) 종목은 1~20점. 0점 없음(12이하/6이하도 1점).
 * 연령보정은 6종목 총점 기준이므로 종목 점수(getFinalScore)에는 가산하지 않음.
 */
class ScoringTableTest {

    // === 남자 채점 경계값 (공식 별표) ===
    // 1=12↓ 2=13~18 3=19~24 ... 10=54~57 11=58~60 ... 19=80~84 20=85↑
    @Test fun maleScore_0reps_returns1() = assertEquals(1, ScoringTable.getRawScore(0, ScoringTable.Gender.MALE))
    @Test fun maleScore_12reps_returns1() = assertEquals(1, ScoringTable.getRawScore(12, ScoringTable.Gender.MALE))
    @Test fun maleScore_13reps_returns2() = assertEquals(2, ScoringTable.getRawScore(13, ScoringTable.Gender.MALE))
    @Test fun maleScore_18reps_returns2() = assertEquals(2, ScoringTable.getRawScore(18, ScoringTable.Gender.MALE))
    @Test fun maleScore_19reps_returns3() = assertEquals(3, ScoringTable.getRawScore(19, ScoringTable.Gender.MALE))
    @Test fun maleScore_54reps_returns10() = assertEquals(10, ScoringTable.getRawScore(54, ScoringTable.Gender.MALE))
    @Test fun maleScore_57reps_returns10() = assertEquals(10, ScoringTable.getRawScore(57, ScoringTable.Gender.MALE))
    @Test fun maleScore_58reps_returns11() = assertEquals(11, ScoringTable.getRawScore(58, ScoringTable.Gender.MALE))
    @Test fun maleScore_84reps_returns19() = assertEquals(19, ScoringTable.getRawScore(84, ScoringTable.Gender.MALE))
    @Test fun maleScore_85reps_returns20() = assertEquals(20, ScoringTable.getRawScore(85, ScoringTable.Gender.MALE))
    @Test fun maleScore_120reps_returns20() = assertEquals(20, ScoringTable.getRawScore(120, ScoringTable.Gender.MALE))

    // === 여자 채점 경계값 (공식 별표) ===
    // 1=6↓ 2=7~10 ... 10=32~33 ... 19=52~55 20=56↑
    @Test fun femaleScore_0reps_returns1() = assertEquals(1, ScoringTable.getRawScore(0, ScoringTable.Gender.FEMALE))
    @Test fun femaleScore_6reps_returns1() = assertEquals(1, ScoringTable.getRawScore(6, ScoringTable.Gender.FEMALE))
    @Test fun femaleScore_7reps_returns2() = assertEquals(2, ScoringTable.getRawScore(7, ScoringTable.Gender.FEMALE))
    @Test fun femaleScore_32reps_returns10() = assertEquals(10, ScoringTable.getRawScore(32, ScoringTable.Gender.FEMALE))
    @Test fun femaleScore_55reps_returns19() = assertEquals(19, ScoringTable.getRawScore(55, ScoringTable.Gender.FEMALE))
    @Test fun femaleScore_56reps_returns20() = assertEquals(20, ScoringTable.getRawScore(56, ScoringTable.Gender.FEMALE))

    // === 연령 보정 (총점 기준, 제11조) — 함수 자체는 유지 ===
    @Test fun ageAdj_25_returns0p8() = assertEquals(0.8, ScoringTable.getAgeAdjustment(25), 0.01)
    @Test fun ageAdj_31_returns0p8() = assertEquals(0.8, ScoringTable.getAgeAdjustment(31), 0.01)
    @Test fun ageAdj_32_returns0p8() = assertEquals(0.8, ScoringTable.getAgeAdjustment(32), 0.01)
    @Test fun ageAdj_40_returns7p2() = assertEquals(7.2, ScoringTable.getAgeAdjustment(40), 0.01)
    @Test fun ageAdj_54_returns18p4() = assertEquals(18.4, ScoringTable.getAgeAdjustment(54), 0.01)
    @Test fun ageAdj_55_returns20() = assertEquals(20.0, ScoringTable.getAgeAdjustment(55), 0.01)
    @Test fun ageAdj_65_returns20() = assertEquals(20.0, ScoringTable.getAgeAdjustment(65), 0.01)

    // === 종목 점수 = raw (연령보정 미가산, 단일 종목 앱) ===
    @Test fun finalScore_equalsRaw_regardlessOfAge() {
        // 85회 남자 = 20점. 나이와 무관 (연령보정은 총점 기준이라 종목엔 안 더함).
        assertEquals(20.0, ScoringTable.getFinalScore(85, ScoringTable.Gender.MALE, 40), 0.01)
        assertEquals(20.0, ScoringTable.getFinalScore(85, ScoringTable.Gender.MALE, 30), 0.01)
        assertEquals(10.0, ScoringTable.getFinalScore(54, ScoringTable.Gender.MALE, 50), 0.01)
    }

    // === 목표 회수 역산 (공식 min 회수) ===
    @Test fun requiredReps_male_score10() = assertEquals(54, ScoringTable.getRequiredReps(10, ScoringTable.Gender.MALE))
    @Test fun requiredReps_male_score20() = assertEquals(85, ScoringTable.getRequiredReps(20, ScoringTable.Gender.MALE))
    @Test fun requiredReps_female_score10() = assertEquals(32, ScoringTable.getRequiredReps(10, ScoringTable.Gender.FEMALE))
    @Test fun requiredReps_invalidScore() = assertEquals(0, ScoringTable.getRequiredReps(0, ScoringTable.Gender.MALE))
}
