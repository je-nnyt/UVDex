package com.example.uvdex;

import android.app.AlarmManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Toast;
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
import com.example.uvdex.SmartReminders.NotificationsFragment;
import com.example.uvdex.SmartReminders.UVMonitoringService;
import com.example.uvdex.databinding.ActivityMainBinding;

import com.google.firebase.FirebaseApp;
import com.google.firebase.firestore.FirebaseFirestore;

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

        //Initialize Firebase early
        FirebaseApp.initializeApp(this);

        //Initialize Firestore instance
        db = FirebaseFirestore.getInstance();

        startUvServiceWithPermissionCheck();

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
    }

    @Override
    protected void onResume() {
        super.onResume();
        startUvServiceWithPermissionCheck();
    }

    private void replaceFragment(Fragment fragment) {
        FragmentManager fragmentManager = getSupportFragmentManager();
        FragmentTransaction fragmentTransaction = fragmentManager.beginTransaction();
        fragmentTransaction.replace(R.id.frame_layout, fragment);
        fragmentTransaction.commit();
    }

    //Starts the UV Monitoring Service upon alarm permission granted
    public void startUvServiceWithPermissionCheck() {
        if (isExactAlarmPermissionGranted()) {
            Log.d("MainActivity", "Exact Alarm permission granted. Starting UV Monitoring Service.");
            // Permission is granted, proceed to start the long-running service
            Intent serviceIntent = new Intent(this, UVMonitoringService.class);
            ContextCompat.startForegroundService(this, serviceIntent);
        } else {
            Log.d("MainActivity", "Exact Alarm permission denied. Requesting permission.");
            // Permission is NOT granted, ask the user to grant it
            requestExactAlarmPermission();
        }
    }

   //Verifies if the user has granted the Exact Alarm permission.
    private boolean isExactAlarmPermissionGranted() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) { // API 31 (Android 12)
            AlarmManager alarmManager = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            //checks the special access permission for exact alarms
            return alarmManager.canScheduleExactAlarms();
        }
        return true;
    }

    //Launches the system settings screen for the user to grant Exact Alarm permission.
    private void requestExactAlarmPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) { // API 31 (Android 12)
            Intent intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
            // Specify the package to link to your app's setting page
            intent.setData(Uri.fromParts("package", getPackageName(), null));
            startActivity(intent);

            Toast.makeText(this, "Please enable 'Alarms & reminders' for UVDex", Toast.LENGTH_LONG).show();
        }
    }
}
