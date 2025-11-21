package com.example.uvdex.SmartReminders;

import android.app.AlarmManager; // <-- NEW
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent; // <-- NEW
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

public class UVMonitoringService extends Service {
    private static final String TAG = "UVMonitoringService";
    private static final int NOTIFICATION_ID = 123;
    private static final String CHANNEL_ID = "uv_monitoring_channel";
    private static final String UV_SHARED_PREFS = "UVData";
    private static final String LATEST_UV_KEY = "latestUV";

    private UvRepository uvRepository;
    private FirebaseFirestore db;
    private FirebaseAuth mAuth;

    // Handler variables removed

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
        // 1. Always call startForeground immediately for ongoing monitoring
        startForeground(NOTIFICATION_ID, createNotification());

        if (intent != null && "com.example.uvdex.ACTION_CHECK_ALARM".equals(intent.getAction())) {
            String alarmId = intent.getStringExtra("alarmId");
            scheduleAlarmFetchAndCheck(alarmId, true);

            if(alarmId != null || alarmId.isEmpty()){
                stopSelfResult(startId);
                return START_NOT_STICKY;
            }


        } else {
            // Initial service startup (e.g., from LogInActivity or reboot)
            startRealTimeUvMonitoring(); // Keep real-time listener active
            runInitialAlarmCheck(); // Check all saved alarms to schedule the first one
        }

        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void startRealTimeUvMonitoring() {
        Log.d(TAG, "Starting real-time UV monitoring");
        uvRepository.start(new UvRepository.UvCallback() {
            public void onValue(Double uvi) {
                if (uvi != null) {
                    storeLatestUV(uvi);
                    // Check alarms immediately when real-time data comes in
                    dataReceivedAndCheckAlarms(uvi);
                }
            }
            @Override
            public void onError(@NonNull DatabaseError e) {
                Log.e(TAG, "UV monitoring error: " + e.getMessage());
            }
        });
    }

    // Runs a check for all existing alarms during initial startup.
    private void runInitialAlarmCheck() {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) return;

        String userId = currentUser.getUid();

        db.collection("users").document(userId).collection("settings").get()
                .addOnSuccessListener(settingsQuery -> {
                    for (DocumentSnapshot alarmDoc : settingsQuery.getDocuments()) {
                        // isScheduledCheck=false, meaning it's the initial check logic
                        scheduleAlarmFetchAndCheck(alarmDoc.getId(), false);
                    }
                });
    }

    /**
     * Schedules the next UV fetch and check for a single alarm ID.
     */
    public void scheduleAlarmFetchAndCheck(String alarmId, boolean isScheduledCheck) {

        if (alarmId == null || alarmId.isEmpty()) {
            return;
        }
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) return;

        String userId = currentUser.getUid();

        db.collection("users").document(userId).collection("settings").document(alarmId).get()
                .addOnSuccessListener(alarmDoc -> {
                    if (!alarmDoc.exists() || !Boolean.TRUE.equals(alarmDoc.getBoolean("enabled"))) {
                        cancelAlarmSchedule(alarmId);
                        return;
                    }

                    // --- 1. Fetch fresh data from the repository (single-shot read) ---
                    uvRepository.refreshData(new UvRepository.UvCallback() {
                        @Override
                        public void onValue(Double uvi) {
                            if (uvi != null) {
                                storeLatestUV(uvi);

                                // --- 2. Process logic using fresh data ---
                                boolean notificationSent = checkSingleAlarm(alarmDoc, uvi);

                                // --- 3. Schedule the next trigger point ---
                                scheduleNextAlarm(alarmDoc, System.currentTimeMillis());
                            }
                        }
                        @Override
                        public void onError(@NonNull DatabaseError e) {
                            Log.e(TAG, "Scheduled UV fetch failed for " + alarmId + ": " + e.getMessage());
                            scheduleNextAlarm(alarmDoc, System.currentTimeMillis());
                        }
                    });
                });
    }

    // Used when data arrives via the continuous real-time listener.
    private void dataReceivedAndCheckAlarms(double uvi) {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) return;

        String userId = currentUser.getUid();

        db.collection("users").document(userId).collection("settings").get()
                .addOnSuccessListener(settingsQuery -> {
                    for (DocumentSnapshot alarmDoc : settingsQuery.getDocuments()) {
                        // Check conditions and send notification if required.
                        checkSingleAlarm(alarmDoc, uvi);
                        // Also ensure the next periodic check is scheduled immediately after any successful check.
                        scheduleNextAlarm(alarmDoc, System.currentTimeMillis());
                    }
                });
    }


    /**
     * Schedules the next AlarmManager event based on the alarm's frequency.
     */
    private void scheduleNextAlarm(DocumentSnapshot alarmDoc, long lastTriggerTime) {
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
            alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
            );
            Log.d(TAG, "Scheduled next check for alarm " + alarmId + " at: " + new java.util.Date(triggerAtMillis));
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

    /**
     * Checks all conditions for a single alarm and sends the notification.
     * @return true if notification was sent, false otherwise.
     */
    private boolean checkSingleAlarm(DocumentSnapshot alarmDoc, double currentUV) {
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

        if (startTimeInMinutes == -1 || endTimeInMinutes == -1) return false;

        // Check Time Range
        boolean isInRange = ifStartEndHour(startTimeInMinutes, endTimeInMinutes, currentTimeInMinutes);
        if (!isInRange) return false;

        //Check UV Threshold
        if (currentUV < uvThreshold) return false;

        //Check Frequency (Time since last alert)
        long currentTime = System.currentTimeMillis();
        if (shouldBlockDueToFrequency(lastNotificationTimestamp, frequencyValue, frequencyUnit, currentTime)) {
            return false;
        }

        //Send Notification
        if (customMessage == null || customMessage.isEmpty()) {
            customMessage = "UV Index is " + currentUV + "!";
        }

        Log.d(TAG, "TRIGGERING ALARM: " + alarmDoc.getId());
        sendNotification(customMessage, alarmDoc.getId());

        //Update Timestamp
        alarmDoc.getReference().update("last_notification_timestamp", currentTime);
        return true;
    }

    private boolean ifStartEndHour(long startTime, long endTime, int current) {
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
        // AlarmManager is independent and requires explicit cancellation via cancelAlarmSchedule(id) when an alarm is deleted/disabled.
    }
}