# Keep Room generated implementations.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep @androidx.room.Entity class *
-keepclassmembers class * { @androidx.room.* <methods>; }

# The listener service is instantiated by the system by name.
-keep class com.example.notifvoice.service.NotifVoiceListenerService { *; }
