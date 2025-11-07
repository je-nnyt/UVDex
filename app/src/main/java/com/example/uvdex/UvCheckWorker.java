package com.example.uvdex;


import android.content.Context;
import android.content.Intent;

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

        //Fetch settings from Firestore
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        DocumentReference settingsRef = db.collection("users").document(userId).collection("settings").document("smartReminder");;
        try {
            DocumentSnapshot settingsDoc = Tasks.await( settingsRef.get());
            if (!settingsDoc.exists()){
                //No settings saved
                return  Result.success();
            }

            //Extract settings from document
            long uvThreshold = settingsDoc.getLong("uvThreshold");
            long startHour = settingsDoc.getLong("startHour");
            long endHour = settingsDoc.getLong("endHour");
            String customMessage = settingsDoc.getString("customMessage");

            // Frequency for re-application is by default 2 hours
            long frequencyHours = settingsDoc.contains("frequencyHours") ? settingsDoc.getLong("frequencyHours") : 2;
            long lastNotificationTimestamp = settingsDoc.contains("last_notification_time_Stamp") ? settingsDoc.getLong("last_notification_time_Stamp") : 0;

            // incorporate I last applied, if user click on i applied, it should

            //Verify if enough time has passed since the last notification
            long currentTime = System.currentTimeMillis();
            long requiredIntervalMillis = TimeUnit.HOURS.toMillis(frequencyHours);

            if (currentTime - lastNotificationTimestamp < requiredIntervalMillis){
                //Not enough time has passed
                return Result.success();
            }

            //Check if current time is within the user's active hours
            int currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
            if (currentHour <= startHour || currentHour >= endHour) {
                //Not within active hours
                return Result.success();
            }

            //Obtain latest UV index from Firebase Realtime Database
            DatabaseReference userReadingsRef = FirebaseDatabase.getInstance()
                    .getReference()
                    .child(userId)
                    .child("samples");
            // Calculate the timestamp for 60 secs ago to fetch recent readings
            long sixMinutesAgo = System.currentTimeMillis() - TimeUnit.MINUTES.toMillis(60);

            //Get the most recent reading
            DataSnapshot snapshot = Tasks.await(userReadingsRef.orderByKey().limitToLast(1).get());

            if (!snapshot.exists()){
                return Result.success(); //no recent readings in the last minute
            }

            double totalUv =0;
            long readingCount =0;
            for (DataSnapshot sample : snapshot.getChildren()){
                if(sample.child("uv").exists()){
                    totalUv += sample.child("uv").getValue(Double.class);
                    readingCount++;
                }
            }

            if(readingCount == 0){
                return Result.success(); // no uv values stored in the samples
            }
            //calculate averageUv
            double averageUv = totalUv / readingCount;

            // Check if average UV index is >= threshold
            if(averageUv >= uvThreshold){
                sendNotification(customMessage);
                Tasks.await(settingsRef.update("last_notification_timestamp",currentTime));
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

}

