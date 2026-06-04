plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.ksp) apply false
}

// 공통 버전 관리 — app/phone 모듈에서 참조
// WHY: 폰/워치 versionCode 분리 (Play Console은 글로벌 유니크 요구)
//   phone = 짝수, watch = 홀수 → 충돌 방지
ext {
    set("phoneVersionCode", 64)
    set("watchVersionCode", 65)
    set("appVersionName", "2.3.0")
}
