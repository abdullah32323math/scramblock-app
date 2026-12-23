# Keep the services and receivers the system starts by name.
-keep class com.scramblock.app.guard.** { *; }
-keep class com.scramblock.app.admin.** { *; }

# Saved state stores enum names (sessions, settings, unlock steps), so keep enums intact.
-keepclassmembers enum com.scramblock.app.** { *; }

# Data classes are saved as JSON by hand; keep them readable in crash reports.
-keep class com.scramblock.app.data.** { *; }

# Readable stack traces.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
