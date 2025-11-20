//TEST TO FIX NOTIF - TO REMOVE
package com.example.uvdex.SmartReminders;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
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
import com.google.firebase.firestore.QuerySnapshot;

import java.util.Calendar;
import java.util.concurrent.ExecutionException;

public class UVMonitoringService extends Service {
    private static final String TAG = "UVMonitoringService";
    private static final int NOTIFICATION_ID = 123;
    private static final String CHANNEL_ID = "uv_monitoring_channel";
    private static final String UV_SHARED_PREFS = "UVData";
    private static final String LATEST_UV_KEY = "latestUV";

    private UvRepository uvRepository;
    private FirebaseFirestore db;

    @Override
    public void onCreate() {
        super.onCreate();
        uvRepository = new UvRepository();
        db = FirebaseFirestore.getInstance();
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(NOTIFICATION_ID, createNotification());
        startRealTimeUvMonitoring();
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
                Log.d(TAG, " UV DATA RECEIVED IN SERVICE");
                Log.d(TAG, "UV Value: " + uvi);
                Log.d(TAG, "UV Value Type: " + (uvi != null ? uvi.getClass().getSimpleName() : "null"));
                Log.d(TAG, "UV Value Double: " + uvi);
                Log.d(TAG, "UV Value Float: " + (uvi != null ? uvi.floatValue() : "null"));

                if (uvi != null) {
                    storeLatestUV(uvi);
                    checkAllAlarms(uvi);
                } else {
                    Log.e(TAG, "NULL UV reading - cannot process");
                }
            }

            @Override
            public void onError(@NonNull DatabaseError e) {
                Log.e(TAG, "UV monitoring error: " + e.getMessage());
            }
        });
    }

    private void storeLatestUV(double uvValue) {
        try {
            Log.d(TAG, "Storing UV value in SharedPreferences: " + uvValue);
            SharedPreferences prefs = getSharedPreferences(UV_SHARED_PREFS, Context.MODE_PRIVATE);
            SharedPreferences.Editor editor = prefs.edit();
            editor.putFloat(LATEST_UV_KEY, (float) uvValue);
            boolean saved = editor.commit(); // Use commit() for immediate write

            if (saved) {
                Log.d(TAG, "UV value successfully stored: " + uvValue);

                // Verify it was stored
                float storedValue = prefs.getFloat(LATEST_UV_KEY, -999f);
                Log.d(TAG, "Verified stored UV value: " + storedValue);
            } else {
                Log.e(TAG, "Failed to store UV value");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error storing UV value: " + e.getMessage());
        }
    }
    private void checkAllAlarms(double currentUV) {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) return;

        String userId = currentUser.getUid();

        db.collection("users").document(userId).collection("settings")
                .get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    Calendar cal = Calendar.getInstance();
                    int currentHour = cal.get(Calendar.HOUR_OF_DAY);
                    int currentMinute = cal.get(Calendar.MINUTE);
                    int currentTimeInMinutes = currentHour * 60 + currentMinute;

                    // FIX: Replace 'var' with DocumentSnapshot
                    for (DocumentSnapshot alarmDoc : queryDocumentSnapshots.getDocuments()) {
                        try {
                            checkSingleAlarm(alarmDoc, currentTimeInMinutes, currentUV);
                        } catch (ExecutionException | InterruptedException e) {
                            Log.e(TAG, "Error checking alarm: " + e.getMessage());
                        }
                    }
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Error fetching alarms: " + e.getMessage());
                });
    }

    //
    private void checkSingleAlarm(DocumentSnapshot alarmDoc, int currentTimeInMinutes, double currentUV) throws ExecutionException, InterruptedException {
        // Reuse the same logic from UvCheckWorker
        boolean isEnabled = alarmDoc.contains("enabled") ? alarmDoc.getBoolean("enabled") : true;
        if (!isEnabled) return;

        long uvThreshold = alarmDoc.contains("uvThreshold") ? alarmDoc.getLong("uvThreshold") : 15L;
        long startTimeInMinutes = alarmDoc.contains("startTimeInMinutes") ? alarmDoc.getLong("startTimeInMinutes") : -1L;
        long endTimeInMinutes = alarmDoc.contains("endTimeInMinutes") ? alarmDoc.getLong("endTimeInMinutes") : -1L;

        if (startTimeInMinutes == -1 || endTimeInMinutes == -1) return;

        boolean isInRange = (startTimeInMinutes <= endTimeInMinutes) ?
                (currentTimeInMinutes >= startTimeInMinutes && currentTimeInMinutes <= endTimeInMinutes) :
                (currentTimeInMinutes >= startTimeInMinutes || currentTimeInMinutes <= endTimeInMinutes);

        if (!isInRange) return;
        if (currentUV < uvThreshold) return;

        // If conditions are met, trigger notification
        String customMessage = alarmDoc.getString("customMessage");
        if (customMessage == null) {
            customMessage = "UV Index is " + currentUV + " - above your threshold of " + uvThreshold;
        }

        Intent intent = new Intent(this, AlarmReceiver.class);
        intent.putExtra("message", customMessage);
        intent.putExtra("vibrate", true);
        intent.putExtra("alarmId", alarmDoc.getId());
        sendBroadcast(intent);

        Log.d(TAG, "Real-time UV alert triggered for alarm: " + alarmDoc.getId());
    }
    private Notification createNotification() {
        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("UV Monitoring Active")
                .setContentText("Monitoring UV levels for your alerts")
                .setSmallIcon(R.drawable.sun_icon)
                .setPriority(NotificationCompat.PRIORITY_LOW);
        return builder.build();
    }

    private void createNotificationChannel() {
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "UV Monitoring",
                NotificationManager.IMPORTANCE_LOW
        );
        channel.setDescription("Background UV monitoring service");
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(channel);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (uvRepository != null) {
            uvRepository.stop();
        }
    }

}