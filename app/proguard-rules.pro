# Messages Release ProGuard/R8 Rules

-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

-repackageclasses 'o'

# Room Database, Entities, and DAOs
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep class com.messages.app.data.database.** { *; }

# Domain enums persisted via name/valueOf
-keepclassmembers enum com.messages.app.domain.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Android manifest components
-keep public class com.messages.app.receiver.**
-keep public class com.messages.app.service.**
-keep public class com.example.MainActivity

# Strip debug logs in release builds for privacy and APK size
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int i(...);
    public static int d(...);
}
