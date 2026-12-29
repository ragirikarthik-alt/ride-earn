# Glance refreshes the widget through WorkManager, which creates these by reflection.
# Without the constructors the widget never leaves its loading state in release builds.
-keep class * extends androidx.work.InputMerger { <init>(); }
-keep class * extends androidx.work.ListenableWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }
