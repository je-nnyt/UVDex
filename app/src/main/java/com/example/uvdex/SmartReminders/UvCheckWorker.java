package com.example.uvdex.SmartReminders;


import static android.content.ContentValues.TAG;

import android.content.Context;
import android.content.Intent;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.example.uvdex.UvRepository;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.Calendar;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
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

            Calendar cal = Calendar.getInstance();
            int currentHour = cal.get(Calendar.HOUR_OF_DAY);
            int currentMinute = cal.get(Calendar.MINUTE);
            int currentTimeInMinutes = currentHour * 60 + currentMinute;

            Double latestUv = getLatestUvFromRepository();
            if (latestUv == null){
                Log.d(TAG, "No recent readings found from repository.");
                return Result.success();
            }
            Log.d(TAG, "Latest uv reading from uv rep" + latestUv);

            //Loop through each alarm
            for (DocumentSnapshot alarmDoc : settingsQuery.getDocuments())
                verifyValiditySendNotifs(alarmDoc, currentTimeInMinutes, latestUv);
            return Result.success();

        } catch (ExecutionException | InterruptedException e){
            return  Result.failure();
        }
    }

    private void verifyValiditySendNotifs(DocumentSnapshot alarmDoc, int currentTimeInMinutes, double avgUv) throws ExecutionException, InterruptedException {
        //Check specific alarm is enabled
        boolean isEnabled = alarmDoc.contains("enabled") ? alarmDoc.getBoolean("enabled") : true;
        if (!isEnabled) {
            return;
        }

        // Extract settings from the current alarm document
        long uvThreshold = alarmDoc.contains("uvThreshold") ? alarmDoc.getLong("uvThreshold") : 15L; // High default to prevent false triggers
        long startTimeInMinutes = alarmDoc.contains("startTimeInMinutes") ? alarmDoc.getLong("startTimeInMinutes") : -1L;
        long endTimeInMinutes = alarmDoc.contains("endTimeInMinutes") ? alarmDoc.getLong("endTimeInMinutes") : -1L;
        String customMessage = alarmDoc.getString("customMessage");
        long frequencyHours = alarmDoc.contains("frequencyHours") ? alarmDoc.getLong("frequencyHours") : 2L;
        long lastNotificationTimestamp = alarmDoc.contains("last_notification_timestamp") ? alarmDoc.getLong("last_notification_timestamp") : 0L;

        //Log for debug
        Log.d(TAG, "Alarm " + alarmDoc.getId() + " - UV Threshold from DB: " + uvThreshold);

        // Check if time stored in db
        if (startTimeInMinutes ==-1 || endTimeInMinutes == -1){
            return;
        }

        //Check if the current time is within the alarm's active hours
        boolean isInRange;
        isInRange = ifStartEndHour(startTimeInMinutes, endTimeInMinutes, currentTimeInMinutes);

        if(!isInRange) {
            return;
        }

        //Check if the average UV index is above this alarm's threshold
        if (getLatestUvFromRepository() < uvThreshold) {
            return;
        }

        //Check if enough time has passed since the last notification for this alarm
        long currentTime = System.currentTimeMillis();

        //Only check if no notification has been sent before
        if (shouldBlockDueToFrequency(lastNotificationTimestamp, frequencyHours, currentTime)) return;

        // If all checks pass, send the notification and update the timestamp
        Log.d(TAG, "All conditions met for alarm: " + alarmDoc.getId() + ". Sending notification.");
        sendNotification(customMessage);

        // Update the timestamp for the specific document that triggered the notification
        Tasks.await(alarmDoc.getReference().update("last_notification_timestamp", currentTime));
    }

    private static boolean shouldBlockDueToFrequency(long lastNotificationTimestamp, long frequencyHours, long currentTime) {
        // notifications was never sent before
        if (lastNotificationTimestamp == 0){
            return false;
        }
        //notifications was sent before
            long requiredIntervalMillis = TimeUnit.HOURS.toMillis(frequencyHours);

            //check if enough time has passed
            if (currentTime - lastNotificationTimestamp < requiredIntervalMillis) {
                Log.d(TAG, "Frequency check failed - too soon since last notification");
                return true; // too soon to send notifs
            }

        return false; //enough time has passed
    }

    private static boolean ifStartEndHour(long startTimeInMinutes, long endTimeInMinutes, int currentTimeInMinutes) {
        if (startTimeInMinutes <= endTimeInMinutes){ //9- 19
            //same-day range
            return currentTimeInMinutes >= startTimeInMinutes && currentTimeInMinutes <= endTimeInMinutes;

        } else {
            //overnight range // 00 - 3pm
            return currentTimeInMinutes >= startTimeInMinutes || currentTimeInMinutes <= endTimeInMinutes;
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

    //Fetch latest uv from UvRepository
    private Double getLatestUvFromRepository() throws ExecutionException, InterruptedException {
        CompletableFuture<Double> future = new CompletableFuture<>();
        UvRepository repository = new UvRepository();

        //Start the repository and provide a one-time callback
        repository.start(new UvRepository.UvCallback() {
            @Override
            public void onValue(Double uvi) {
                repository.stop(); // Stop listening
                future.complete(uvi); // Complete with the result
            }
            @Override
            public void onError(@NonNull DatabaseError e) {
                repository.stop(); //Stop listening
                Log.e(TAG, "UvRepository failed inside UvCheckWorker: " + e.getMessage());
                future.completeExceptionally(e.toException()); //Failed, complete with an error
            }
        });
        //Blocks the thread and waits for future.complete() to be called
        return future.get();
    }


//    private double getAverageUvIndex(String userId) throws ExecutionException, InterruptedException {
//        //Comment out for now to test
//        try {
//            DatabaseReference userReadingsRef = FirebaseDatabase.getInstance()
//                    .getReference("readings")
//                    .child(userId)
//                    .child("samples");
//            long oneMinuteAgo = System.currentTimeMillis() -TimeUnit.SECONDS.toMillis(60);
//            DataSnapshot snapshot = Tasks.await(userReadingsRef.orderByChild("ts").startAt(oneMinuteAgo).get());
//
//            if(!snapshot.exists()){
//                return -1; // no recent readings
//            }
//
//            double totalUv =0;
//            long readingCount = 0;
//            for (DataSnapshot sample: snapshot.getChildren()){
//                Double uvValue = sample.child("uv").getValue(Double.class);
//                Long timestamp = sample.child("ts").getValue(Long.class);
//
//                if(uvValue != null && timestamp != null){
//                    totalUv += uvValue;
//                    readingCount++;
//                }
//                if(sample.child("uv").exists() && sample.child("tp").exists()){
//                    totalUv += sample.child("uv").getValue(Double.class);
//                    readingCount ++;
//                }
//            }
//            if (readingCount == 0){
//                return -1; // no Uv values in recent samples
//            }
//            return  totalUv/readingCount;
//        } catch (ExecutionException e) {
//            Log.e(TAG, "Error: " + e.getMessage());
//            return -1;
//        }
//     }

}

