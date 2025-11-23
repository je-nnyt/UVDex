package com.example.uvdex;

import android.Manifest;
import android.app.AlarmManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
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
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

public class MainActivity extends AppCompatActivity {
    private FirebaseFirestore db;
    ActivityMainBinding binding;
    private SharedPreferences sharedPreferences;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        sharedPreferences = getSharedPreferences("app_prefs", Context.MODE_PRIVATE);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        //Initialize Firebase early
        FirebaseApp.initializeApp(this);

        //Initialize Firestore instance
        db = FirebaseFirestore.getInstance();

        // Check if user has an existing alarm and auto-start service ONLY if permissions granted
        checkAndStartServiceForExistingAlarm();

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

    /**
     * Check if user has an existing enabled alarm and start service ONLY if permissions granted
     */
    private void checkAndStartServiceForExistingAlarm() {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) return;

        String userId = currentUser.getUid();

        db.collection("users").document(userId).collection("settings")
                .limit(1)
                .get()
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful() && !task.getResult().isEmpty()) {
                        DocumentSnapshot alarmDoc = task.getResult().getDocuments().get(0);
                        boolean isEnabled = Boolean.TRUE.equals(alarmDoc.getBoolean("enabled"));

                        // ONLY start service if we have BOTH permissions and alarm is enabled
                        if (isEnabled && hasRequiredPermissions()) {
                            Log.d("MainActivity", "Auto-starting service for existing alarm with permissions");
                            startUvMonitoringService();
                        } else {
                            Log.d("MainActivity", "Not auto-starting service - missing permissions or alarm disabled");
                        }
                    }
                });
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Restart service if needed when app comes to foreground
        checkAndStartServiceForExistingAlarm();
    }

    private void replaceFragment(Fragment fragment) {
        FragmentManager fragmentManager = getSupportFragmentManager();
        FragmentTransaction fragmentTransaction = fragmentManager.beginTransaction();
        fragmentTransaction.replace(R.id.frame_layout, fragment);
        fragmentTransaction.commit();
    }

    // Check if we have all required permissions
    private boolean hasRequiredPermissions() {
        return isExactAlarmPermissionGranted() && hasNotificationPermission();
    }

    private boolean isExactAlarmPermissionGranted() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                AlarmManager alarmManager = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
                return alarmManager != null && alarmManager.canScheduleExactAlarms();
            } catch (Exception e) {
                Log.e("MainActivity", "Error checking alarm permission: " + e.getMessage());
                return false;
            }
        }
        return true;
    }

    private boolean hasNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    // Starts the UV Monitoring Service
    public void startUvMonitoringService() {
        Log.d("MainActivity", "Starting UV Monitoring Service.");
        Intent serviceIntent = new Intent(this, UVMonitoringService.class);
        ContextCompat.startForegroundService(this, serviceIntent);
    }
}