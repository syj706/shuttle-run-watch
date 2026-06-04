package com.fireengineer.shuttlerun.util

/** 소수점 N자리 포맷 (중복 제거용 공용 유틸) */
fun formatScore(value: Double, digits: Int = 1): String = "%.${digits}f".format(value)

fun formatTime(seconds: Int): String {
    val min = seconds / 60
    val sec = seconds % 60
    return "${min}:${sec.toString().padStart(2, '0')}"
}

/** 나이 기반 최대심박수 추정 */
fun estimateMaxHr(age: Int): Int = (220 - age).coerceIn(140, 220)
