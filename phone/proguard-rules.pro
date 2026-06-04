# Compose
-dontwarn androidx.compose.**
-keep class androidx.compose.** { *; }

# Vico Charts
-dontwarn com.patrykandpatrick.vico.**
-keep class com.patrykandpatrick.vico.** { *; }

# SharedData (JSON 파싱에 사용)
-keep class com.fireengineer.shuttlerun.shared.** { *; }
-keep class com.fireengineer.shuttlerun.phone.data.** { *; }

# Wearable
-dontwarn com.google.android.gms.wearable.**
-keep class com.google.android.gms.wearable.** { *; }

# Room — 리플렉션 기반 Database/Entity/Dao 난독화 방지 (v2.2.8)
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao class *
-keepclassmembers class * {
    @androidx.room.* <methods>;
}
-dontwarn androidx.room.**
