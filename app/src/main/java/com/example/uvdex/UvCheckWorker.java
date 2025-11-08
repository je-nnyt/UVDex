package com.example.uvdex;


import static android.content.ContentValues.TAG;

import android.content.Context;
import android.content.Intent;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Firebase;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.Calendar;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

// This calls checks the UV index and time to determine whether a notification should be sent
public class UvCheckWorker extends Worker {
    public UvCheckWorker (@NonNull Context context, @NonNull WorkerParameters params){
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork(){
        // Obtain currently logged-in user
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if(currentUser == null){
            return Result.success();
        }
        String userId = currentUser.getUid();

        try {
            FirebaseFirestore db = FirebaseFirestore.getInstance();
            QuerySnapshot settingsQuery = Tasks.await(
                    db.collection("users").document(userId).collection("settings").get()
            );

            if (settingsQuery.isEmpty()){
                //No settings saved
                Log.d(TAG,"No alarm settings found for user.");
                return  Result.success();
            }

            int currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
            double avgUv = getAverageUvIndex(userId);

            if(avgUv < 0 ){
                Log.d(TAG, "No recent UV readings found.");
                return Result.success();
            }

            // Loop through each alarm
            for (DocumentSnapshot alarmDoc : settingsQuery.getDocuments()) {
                // Check specific alarm is enabled
                boolean isEnabled = alarmDoc.contains("enabled") ? alarmDoc.getBoolean("enabled") : true;
                if (!isEnabled) {
                    continue; // Skip this alarm if it's disabled
                }

                // Extract settings from the current alarm document
                long uvThreshold = alarmDoc.getLong("uvThreshold");
                long startHour = alarmDoc.getLong("startHour");
                long endHour = alarmDoc.getLong("endHour");
                String customMessage = alarmDoc.getString("customMessage");
                long frequencyHours = alarmDoc.contains("frequencyHours") ? alarmDoc.getLong("frequencyHours") : 2;
                long lastNotificationTimestamp = alarmDoc.contains("last_notification_timestamp") ? alarmDoc.getLong("last_notification_timestamp") : 0;

                // Check if the current time is within this alarm's active hours
                if (currentHour < startHour || currentHour >= endHour) {
                    continue; // Not within this alarm's active hours, check next alarm
                }

                //Check if the average UV index is above this alarm's threshold
                if (avgUv < uvThreshold) {
                    continue; // UV is not high enough for this alarm, check next alarm
                }

                //Check if enough time has passed since the last notification for this alarm
                long currentTime = System.currentTimeMillis();

                //Only check the time interval if no notification has been sent before
                if(lastNotificationTimestamp != 0) {
                    long requiredIntervalMillis = TimeUnit.HOURS.toMillis(frequencyHours);
                    if (currentTime - lastNotificationTimestamp < requiredIntervalMillis) {
                        continue; // Not enough time has passed for this alarm, check next alarm
                    }
                }

                // If all checks pass, send the notification and update the timestamp
                Log.d(TAG, "All conditions met for alarm: " + alarmDoc.getId() + ". Sending notification.");
                sendNotification(customMessage);

                // Update the timestamp for the specific document that triggered the notification
                Tasks.await(alarmDoc.getReference().update("last_notification_timestamp", currentTime));
            }
            return Result.success();

        } catch (ExecutionException | InterruptedException e){
            return  Result.failure();
        }
    }
    private void sendNotification(String message){
        Intent intent = new Intent(getApplicationContext(), AlarmReceiver.class);
        intent.putExtra("message", message);
        intent.putExtra("title", "High UV Warning");
        intent.putExtra("vibrate", true);
        intent.putExtra("alarmId","uv-alert-" + UUID.randomUUID().toString());
        getApplicationContext().sendBroadcast(intent);

    }

    private double getAverageUvIndex(String userId) throws ExecutionException, InterruptedException {
        //Comment out for now to test
//        DatabaseReference userReadingsRef = FirebaseDatabase.getInstance()
//                .getReference("readings")
//                .child(userId)
//                .child("samples");
//        long oneMinuteAgo = System.currentTimeMillis() -TimeUnit.SECONDS.toMillis(60);
//        DataSnapshot snapshot = Tasks.await(userReadingsRef.orderByChild("timestamp").startAt(oneMinuteAgo).get());
//
//        if(!snapshot.exists()){
//            return -1; // no recent readings
//        }
//
//        double totalUv =0;
//        long readingCount = 0;
//        for (DataSnapshot sample: snapshot.getChildren()){
//            if(sample.child("uv").exists()){
//                totalUv += sample.child("uv").getValue(Double.class);
//                readingCount ++;
//            }
//        }
//        if (readingCount == 0){
//            return -1; // not Uv values in recent samples
//        }
//        return  totalUv/readingCount;
        return 10.5;
     }

}

