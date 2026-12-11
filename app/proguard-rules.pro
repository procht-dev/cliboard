# Keep Room generated database & DAO implementations
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Keep WorkManager Worker constructors
-keep public class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Keep FileProvider subclass
-keep public class com.cliboard.app.storage.EphemeralFileProvider { *; }
