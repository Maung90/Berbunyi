-keep class com.qrissoundbox.MainActivity { *; }
-keep class com.qrissoundbox.QrisNotificationService { *; }

# org.json and SharedPreferences are Android framework APIs, not app classes for R8 to remove.
