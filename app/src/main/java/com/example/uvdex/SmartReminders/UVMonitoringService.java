package com.example.uvdex.SmartReminders;

import android.annotation.SuppressLint;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;

import com.example.uvdex.R;
import com.example.uvdex.UvRepository;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.Calendar;
import java.util.concurrent.TimeUnit;

// Coordinate all monitoring and scheduling of notifications
public class UVMonitoringService extends Service {
    private static final String TAG = "UVMonitoringService";
    private static final int NOTIFICATION_ID = 123;
    private static final String CHANNEL_ID = "uv_monitoring_channel";
    private static final String UV_SHARED_PREFS = "UVData";
    private static final String LATEST_UV_KEY = "latestUV";

    private UvRepository uvRepository;
    private FirebaseFirestore db;
    private FirebaseAuth mAuth;

    @Override
    public void onCreate() {
        super.onCreate();
        uvRepository = new UvRepository();
        db = FirebaseFirestore.getInstance();
        mAuth = FirebaseAuth.getInstance();
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Log.d(TAG, "Service starting with intent: " + (intent != null ? intent.getAction() : "null"));

        // Always call startForeground immediately
        startForeground(NOTIFICATION_ID, createNotification());

        // Check if we have required permissions before doing anything
        if (!hasRequiredPermissions()) {
            Log.w(TAG, "Missing required permissions, stopping service");
            stopSelf();
            return START_NOT_STICKY;
        }

        if (intent != null) {
            String action = intent.getAction();
            Log.d(TAG, "Intent action: " + action);

            if ("com.example.uvdex.ACTION_CHECK_ALARM".equals(action)) {
                String alarmId = intent.getStringExtra("alarmId");
                if (alarmId != null && !alarmId.isEmpty()) {
                    Log.d(TAG, "Processing alarm check for: " + alarmId);
                    validateAlarmUserPermission(alarmId);
                } else {
                    Log.w(TAG, "Invalid alarmId received: " + alarmId);
                }
            } else {
                // Initial service start
                Log.d(TAG, "Starting initial UV monitoring");
                startRealTimeUvMonitoring();
                runInitialAlarmCheck();
            }
        } else {
            // No intent provided, start normal monitoring
            Log.d(TAG, "No intent provided, starting normal monitoring");
            startRealTimeUvMonitoring();
            runInitialAlarmCheck();
        }

        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    // Check if the app has required permissions
    private boolean hasRequiredPermissions() {
        // Check exact alarm permission
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                AlarmManager alarmManager = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
                if (alarmManager != null && !alarmManager.canScheduleExactAlarms()) {
                    Log.w(TAG, "Missing SCHEDULE_EXACT_ALARM permission");
                    return false;
                }
            } catch (Exception e) {
                Log.e(TAG, "Error checking exact alarm permission: " + e.getMessage());
                return false;
            }
        }

        // Check notification permission for Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (getApplicationContext().checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                Log.w(TAG, "Missing POST_NOTIFICATIONS permission");
                return false;
            }
        }

        //all permissions are granted
        return true;
    }

    //Start continuous UV data monitoring from UVRepository
    private void startRealTimeUvMonitoring() {
        Log.d(TAG, "Starting real-time UV monitoring");
        uvRepository.start(new UvRepository.UvCallback() {
            public void onValue(Double uvi) {
                if (uvi != null) {
                    storeLatestUV(uvi);
                    dataReceivedAndCheckAlarms(uvi);
                }
            }
            @Override
            public void onError(@NonNull DatabaseError e) {
                Log.e(TAG, "UV monitoring error: " + e.getMessage());
            }
        });
    }

    //check all existing alarms when service starts
    private void runInitialAlarmCheck() {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) return;

        String userId = currentUser.getUid();

        db.collection("users").document(userId).collection("settings").get()
                .addOnSuccessListener(settingsQuery -> {
                    for (DocumentSnapshot alarmDoc : settingsQuery.getDocuments()) {
                        validateAlarmUserPermission(alarmDoc.getId());
                    }
                });
    }

    //Validate the alarmID, permissions, User before using it
    public void validateAlarmUserPermission(String alarmId) {
        if (alarmId == null) {
            Log.w(TAG, "Cannot schedule alarm check - alarmId is null");
            return;
        }

        if (alarmId.isEmpty()) {
            Log.w(TAG, "Cannot schedule alarm check - alarmId is empty");
            return;
        }

        // Double-check permissions
        if (!hasRequiredPermissions()) {
            Log.w(TAG, "Cannot schedule alarm check - missing permissions");
            return;
        }

        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) {
            Log.w(TAG, "Cannot schedule alarm check - user not logged in");
            return;
        }

        String userId = currentUser.getUid();

        db.collection("users").document(userId).collection("settings").document(alarmId).get()
                .addOnSuccessListener(alarmDoc -> {
                    if (!alarmDoc.exists()) {
                        Log.w(TAG, "Alarm document does not exist: " + alarmId);
                        cancelAlarmSchedule(alarmId);
                        return;
                    }

                    // Check if alarm is enabled
                    Boolean isEnabled = alarmDoc.getBoolean("enabled");
                    if (!Boolean.TRUE.equals(isEnabled)) {
                        Log.d(TAG, "Alarm is disabled: " + alarmId);
                        cancelAlarmSchedule(alarmId);
                        return;
                    }

                    // Fetch latest UV value
                    uvRepository.refreshData(new UvRepository.UvCallback() {
                        @Override
                        public void onValue(Double uvi) {
                            if (uvi != null) {
                                storeLatestUV(uvi);
                                boolean notificationSent = canSendNotification(alarmDoc, uvi);
                                scheduleNextAlarm(alarmDoc, System.currentTimeMillis());
                            }
                        }

                        //Even if UV fetch fails, schedule next alarm check
                        @Override
                        public void onError(@NonNull DatabaseError e) {
                            Log.e(TAG, "Scheduled UV fetch failed for " + alarmId + ": " + e.getMessage());
                            scheduleNextAlarm(alarmDoc, System.currentTimeMillis());
                        }
                    });
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Failed to fetch alarm document: " + alarmId, e);
                });
    }

    private void dataReceivedAndCheckAlarms(double uvi) {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) return;

        String userId = currentUser.getUid();

        db.collection("users").document(userId).collection("settings").get()
                .addOnSuccessListener(settingsQuery -> {
                    for (DocumentSnapshot alarmDoc : settingsQuery.getDocuments()) {
                        canSendNotification(alarmDoc, uvi);
                        scheduleNextAlarm(alarmDoc, System.currentTimeMillis());
                    }
                });
    }

    // Schedules the next alarm based on the last timestamp
    @SuppressLint("ScheduleExactAlarm")
    private void scheduleNextAlarm(DocumentSnapshot alarmDoc, long lastTriggerTime) {
        // First check if alarm is enabled
        boolean isEnabled = Boolean.TRUE.equals(alarmDoc.getBoolean("enabled"));
        if (!isEnabled) {
            Log.d(TAG, "Alarm disabled, skipping scheduling");
            return;
        }

        String alarmId = alarmDoc.getId();
        long freqValue = alarmDoc.contains("frequencyValue") ? alarmDoc.getLong("frequencyValue") : 1L;
        String freqUnit = alarmDoc.getString("frequencyUnit");

        long intervalMillis;
        if ("minutes".equals(freqUnit)) {
            intervalMillis = TimeUnit.MINUTES.toMillis(freqValue);
        } else {
            intervalMillis = TimeUnit.HOURS.toMillis(freqValue);
        }

        long triggerAtMillis = lastTriggerTime + intervalMillis;

        Intent intent = new Intent(this, AlarmReceiver.class);
        intent.setAction("com.example.uvdex.SMART_REMINDER_CHECK");
        intent.putExtra("alarmId", alarmId);

        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                this, alarmId.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        AlarmManager alarmManager = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
        if (alarmManager != null) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    // Check permission again before scheduling exact alarm
                    if (alarmManager.canScheduleExactAlarms()) {
                        alarmManager.setExactAndAllowWhileIdle(
                                AlarmManager.RTC_WAKEUP,
                                triggerAtMillis,
                                pendingIntent
                        );
                        Log.d(TAG, "Scheduled exact alarm for " + alarmId);
                    } else {
                        // Fallback to inexact
                        scheduleInexactAlarm(alarmManager, triggerAtMillis, pendingIntent);
                    }
                } else {
                    // Android 11 and below, no special permission needed
                    alarmManager.setExactAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            triggerAtMillis,
                            pendingIntent
                    );
                    Log.d(TAG, "Scheduled exact alarm for " + alarmId);
                }
            } catch (SecurityException e) {
                Log.e(TAG, "SecurityException scheduling alarm, using inexact: " + e.getMessage());
                scheduleInexactAlarm(alarmManager, triggerAtMillis, pendingIntent);
            } catch (Exception e) {
                Log.e(TAG, "Error scheduling alarm: " + e.getMessage());
            }
        }
    }

    private void scheduleInexactAlarm(AlarmManager alarmManager, long triggerAtMillis, PendingIntent pendingIntent) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent
                );
            } else {
                alarmManager.set(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent
                );
            }
            Log.d(TAG, "Scheduled inexact alarm as fallback");
        } catch (Exception e) {
            Log.e(TAG, "Failed to schedule inexact alarm: " + e.getMessage());
        }
    }

    private void cancelAlarmSchedule(String alarmId) {
        Intent intent = new Intent(this, AlarmReceiver.class);
        intent.setAction("com.example.uvdex.SMART_REMINDER_CHECK");
        intent.putExtra("alarmId", alarmId);

        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                this, alarmId.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        AlarmManager alarmManager = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
        if (alarmManager != null) {
            alarmManager.cancel(pendingIntent);
            Log.d(TAG, "Cancelled scheduled check for alarm " + alarmId);
        }
    }

    //Checks all condition for a single alarm
    private boolean canSendNotification(DocumentSnapshot alarmDoc, double currentUV) {
        Calendar cal = Calendar.getInstance();
        int currentTimeInMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE);

        boolean isEnabled = Boolean.TRUE.equals(alarmDoc.getBoolean("enabled"));
        if (!isEnabled) return false;

        // Extract Data
        long uvThreshold = alarmDoc.contains("uvThreshold") ? alarmDoc.getLong("uvThreshold") : 15L;
        long startTimeInMinutes = alarmDoc.contains("startTimeInMinutes") ? alarmDoc.getLong("startTimeInMinutes") : -1L;
        long endTimeInMinutes = alarmDoc.contains("endTimeInMinutes") ? alarmDoc.getLong("endTimeInMinutes") : -1L;
        String customMessage = alarmDoc.getString("customMessage");
        long frequencyValue = alarmDoc.contains("frequencyValue") ? alarmDoc.getLong("frequencyValue") : 1L;
        String frequencyUnit = alarmDoc.getString("frequencyUnit");
        long lastNotificationTimestamp = alarmDoc.contains("last_notification_timestamp") ? alarmDoc.getLong("last_notification_timestamp") : 0L;

        //Empty start/end hour
        if (startTimeInMinutes == -1 || endTimeInMinutes == -1) return false;

        // Check Time Range
        boolean isInRange = isValidStartEndHour(startTimeInMinutes, endTimeInMinutes, currentTimeInMinutes);
        if (!isInRange) return false;

        //Check UV Threshold
        if (currentUV < uvThreshold) return false;

        //Check Frequency (Time since last alert)
        long currentTime = System.currentTimeMillis();
        if (shouldBlockDueToFrequency(lastNotificationTimestamp, frequencyValue, frequencyUnit, currentTime)) {
            return false;
        }

        //Default custom message
        if (customMessage == null || customMessage.isEmpty()) {
            customMessage = "UV Index is " + currentUV + "!";
        }

        Log.d(TAG, "TRIGGERING ALARM: " + alarmDoc.getId());
        sendNotification(customMessage, alarmDoc.getId());

        //Update Timestamp
        alarmDoc.getReference().update("last_notification_timestamp", currentTime);
        return true;
    }

    private boolean isValidStartEndHour(long startTime, long endTime, int current) {
        if (startTime <= endTime) {
            return current >= startTime && current <= endTime;
        } else {
            return current >= startTime || current <= endTime;
        }
    }

    private boolean shouldBlockDueToFrequency(long lastTimestamp, long freqValue, String freqUnit, long currentTime) {
        if (lastTimestamp == 0) return false; // Never sent before

        long requiredIntervalMillis;
        if ("minutes".equals(freqUnit)) {
            requiredIntervalMillis = TimeUnit.MINUTES.toMillis(freqValue);
        } else {
            requiredIntervalMillis = TimeUnit.HOURS.toMillis(freqValue);
        }
        return (currentTime - lastTimestamp) < requiredIntervalMillis;
    }

    private void sendNotification(String message, String alarmId) {
        Intent intent = new Intent(this, AlarmReceiver.class);
        intent.putExtra("message", message);
        intent.putExtra("vibrate", true);
        intent.putExtra("alarmId", alarmId);
        sendBroadcast(intent);
    }

    private void storeLatestUV(double uvValue) {
        SharedPreferences prefs = getSharedPreferences(UV_SHARED_PREFS, Context.MODE_PRIVATE);
        prefs.edit().putFloat(LATEST_UV_KEY, (float) uvValue).apply();
    }

    private Notification createNotification() {
        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("UVDex Monitoring ON")
                .setContentText("Tracking UV levels for your alerts")
                .setSmallIcon(R.drawable.sun_icon)
                .setPriority(NotificationCompat.PRIORITY_LOW);
        return builder.build();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "UV Monitoring Service",
                    NotificationManager.IMPORTANCE_LOW
            );
            getSystemService(NotificationManager.class).createNotificationChannel(channel);
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (uvRepository != null) {
            uvRepository.stop();
        }
        Log.d(TAG, "UV Monitoring Service destroyed");
    }
}