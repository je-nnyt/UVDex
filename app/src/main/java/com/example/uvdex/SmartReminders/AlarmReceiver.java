package com.example.uvdex.SmartReminders;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;
import androidx.core.app.NotificationCompat;

import com.example.uvdex.R;

// Receive system broadcasts and route them
public class  AlarmReceiver extends BroadcastReceiver {

    private static final String TAG = "AlarmReceiver";
    private static final String CHANNEL_ID = "sunscreen_reminders_channel";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();

        //Handle the scheduled periodic check action from AlarmManager
        if ("com.example.uvdex.SMART_REMINDER_CHECK".equals(action)) {
            String alarmId = intent.getStringExtra("alarmId");
            Log.d(TAG, "Scheduled check triggered for: " + alarmId);

            Intent serviceIntent = new Intent(context, UVMonitoringService.class);
            serviceIntent.setAction("com.example.uvdex.ACTION_CHECK_ALARM");
            serviceIntent.putExtra("alarmId", alarmId);

            context.startService(serviceIntent);

        }

        // Handle the final user-facing notification signal from the Service
        else {
            String message = intent.getStringExtra("message");
            boolean vibrate = intent.getBooleanExtra("vibrate", true);
            String alarmId = intent.getStringExtra("alarmId");

            if (message == null) {
                Log.w(TAG, "Ignoring broadcast without message.");
                return;
            }

            createNotificationChannel(context);

            NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.sun_icon)
                    .setContentTitle("Sunscreen Reminder")
                    .setContentText(message)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true);

            if (vibrate) {
                builder.setVibrate(new long[]{0, 500, 200, 500});
            }

            NotificationManager notificationManager =
                    (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);

            int notificationId = alarmId != null ? alarmId.hashCode() : 1;
            notificationManager.notify(notificationId, builder.build());
        }
    }

    private void createNotificationChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            CharSequence name = "Sunscreen Reminders";
            String description = "Channel for sunscreen application reminders";
            int importance = NotificationManager.IMPORTANCE_HIGH;

            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, name, importance);
            channel.setDescription(description);

            NotificationManager notificationManager =
                    context.getSystemService(NotificationManager.class);
            notificationManager.createNotificationChannel(channel);
        }
    }
}