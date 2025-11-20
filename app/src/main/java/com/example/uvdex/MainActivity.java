package com.example.uvdex;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import com.example.uvdex.SmartReminders.NotificationsFragment;
import com.example.uvdex.SmartReminders.UVMonitoringService;
import com.example.uvdex.SmartReminders.UvCheckWorker;
import com.example.uvdex.databinding.ActivityMainBinding;

import com.google.firebase.FirebaseApp;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.concurrent.TimeUnit;


public class MainActivity extends AppCompatActivity {
    private FirebaseFirestore db;

    ActivityMainBinding binding;
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
        startUvMonitoringService();

        FirebaseApp.initializeApp(this);
       // scheduleUvCheckWorker();

        replaceFragment(new HomeFragment());
        binding.bottomNavigationView.setBackground(null);
        binding.bottomNavigationView.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.home) {
                replaceFragment(new HomeFragment());
            } else if (itemId == R.id.profile) {
                replaceFragment(new ProfileFragment());
            } else if (itemId == R.id.notification) {
                replaceFragment(new NotificationsFragment());
            } else if (itemId == R.id.statistics) {
                replaceFragment(new statisticsFragment());
            }
            return true;
        });


        // Initialize Firestore instance
        db = FirebaseFirestore.getInstance();
    }

    private void replaceFragment(Fragment fragment) {

        FragmentManager fragmentManager = getSupportFragmentManager();
        FragmentTransaction fragmentTransaction = fragmentManager.beginTransaction();
        fragmentTransaction.replace(R.id.frame_layout, fragment);
        fragmentTransaction.commit();
    }

    //TEMP FIX
    // Start the monitoring service when app starts
    private void startUvMonitoringService() {
        Intent serviceIntent = new Intent(this, UVMonitoringService.class);
        ContextCompat.startForegroundService(this, serviceIntent);
    }
//    private void scheduleUvCheckWorker() {
//        final String WORK_TAG = "UvCheckWorkerPeriodic";
//        //Create a periodic request to run roughly every 15 ms
//        PeriodicWorkRequest periodicWorkRequest = new PeriodicWorkRequest.Builder(UvCheckWorker.class, 15, TimeUnit.MILLISECONDS)
//                .addTag(WORK_TAG)
//                .build();
//        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
//                WORK_TAG,
//                ExistingPeriodicWorkPolicy.KEEP,
//                periodicWorkRequest
//        );
//        Log.d("MainActivity", "UvCheckWorker has been scheduled.");
//
//    }
//    //Temporary Fix
//    public static void runImmediateUvCheck(Context context) {
//        // Use a OneTimeWorkRequest for an immediate check.
//        OneTimeWorkRequest oneTimeWorkRequest =
//                new OneTimeWorkRequest.Builder(UvCheckWorker.class)
//                        .build();
//
//        WorkManager.getInstance(context).enqueue(oneTimeWorkRequest);
//        Log.d("MainActivity", "Immediate UvCheckWorker has been enqueued.");
//    }
}