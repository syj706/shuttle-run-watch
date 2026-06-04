# Room
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Health Services
-keep class androidx.health.services.** { *; }

# Wearable Data Layer
-dontwarn com.google.android.gms.wearable.**
-keep class com.google.android.gms.wearable.** { *; }

# Coroutines
-dontwarn kotlinx.coroutines.**
-keep class kotlinx.coroutines.** { *; }

# Shared data classes (JSON serialization)
-keep class com.fireengineer.shuttlerun.shared.** { *; }
