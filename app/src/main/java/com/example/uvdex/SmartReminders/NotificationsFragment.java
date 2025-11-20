package com.example.uvdex.SmartReminders;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentResultListener;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import com.example.uvdex.R;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

// This class is the main screen for the notifications, displays all current notifications
public class NotificationsFragment extends Fragment {

    private LinearLayout alarmsContainer;
    private View emptyState;

    // ALlows user to enable notifications
    private final ActivityResultLauncher<String> requestPermissionLauncher =
            registerForActivityResult( new ActivityResultContracts.RequestPermission(), isGranted ->{
                    if (isGranted){
                        //show notifications
                        Toast.makeText(getContext(), "Notifications enabled", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(getContext(), "Notifications disabled. You will not receive smart reminders", Toast.LENGTH_SHORT).show();
                    }
            });

    @Override
    public void onResume() {
        super.onResume();
        startUvMonitoringService();
    }

    private void startUvMonitoringService() {
        if (getActivity() == null) return;

        Intent serviceIntent = new Intent(getActivity(), UVMonitoringService.class);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getActivity().startForegroundService(serviceIntent);
        } else {
            getActivity().startService(serviceIntent);
        }
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {

        View view = inflater.inflate(R.layout.fragment_notifications, container, false);
        // Initialize views
        alarmsContainer = view.findViewById(R.id.alarmsContainer);
        emptyState = view.findViewById(R.id.emptyState);
        FloatingActionButton fabAddAlarm = view.findViewById(R.id.fabAddAlarm);

        //Set up a listener to wait for a result from the dialog
        getParentFragmentManager().setFragmentResultListener("alarmSaved", this, new FragmentResultListener() {
                    @Override
                    public void onFragmentResult(@NonNull String requestKey, @NonNull Bundle result) {
                        if(result.getBoolean("isNewAlarm")){
                            //refresh the list
                            loadAndDisplaySmartAlert();
                        }
                    }
                });

        //Ask for permissions (runs on Android 13 +
        if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU){
            if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            }
        }

        //user clicks on the + button
        fabAddAlarm.setOnClickListener(v->{
            NotificationsDialog dialog =  NotificationsDialog.newInstance(null);
            dialog.show(getParentFragmentManager(),"AddAlarmDialog");
        });

        //Load any existing alerts when the screen first appears
        loadAndDisplaySmartAlert();

        return view;
    }

    // Tells the screen to refresh its list of alerts
    public void loadAndDisplaySmartAlert() {
        if (!isAdded()) return; // Check if fragment is attached to an activity

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        // Clear the existing alarms
        alarmsContainer.removeAllViews();
        if (user == null) {
            // Handle the case where the user is not logged in
            alarmsContainer.removeAllViews();
            return;
        }

        String userId = user.getUid();
        db.collection("users").document(userId).collection("settings")
                .get()
                .addOnCompleteListener(task -> {
                    if (!isAdded()) {
                        return; // return if user navigated away
                    }
                    if (task.isSuccessful()) {

                        if(task.getResult().isEmpty()){
                            //No alarms saved
                            emptyState.setVisibility(View.VISIBLE);
                            alarmsContainer.setVisibility(View.GONE);
                        } else {
                            //Alarm exists, show the container
                            emptyState.setVisibility(View.GONE);
                            alarmsContainer.setVisibility(View.VISIBLE);
                            for (DocumentSnapshot document : task.getResult()) {
                                View alertCard = getLayoutInflater().inflate(R.layout.item_alarm, alarmsContainer, false);

                                //Get the unique alert id
                                String alarmId = document.getId();

                                //Find views of alert iterm
                                TextView timeView = alertCard.findViewById(R.id.timeText);
                                TextView repeatView = alertCard.findViewById(R.id.repeatText);
                                Switch alarmSwitch = alertCard.findViewById(R.id.alarmSwitch);

                                //Add a listener of the entire card for modification of settings
                                alertCard.setOnClickListener(v ->{
                                    NotificationsDialog dialog = NotificationsDialog.newInstance(alarmId);
                                    dialog.show(getParentFragmentManager(),"EditAlarmDialog");
                                });

                                //Add a listener for the alarm switch
                                alarmSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
                                    Map<String, Object> updates = new HashMap<>();
                                    updates.put("enabled", isChecked);

                                    if(!isChecked){
                                        updates.put("last_notification_timestamp", 0L);
                                    }
                                    db.collection("users").document(userId).collection("settings").document(alarmId)
                                            .update(updates)
                                            .addOnSuccessListener( aVoid ->{
                                                Log.d("Firestore", "Alarm" + alarmId + "enabled status updated to " + isChecked);

                                            })
                                            .addOnFailureListener(e -> {
                                                //update fails
                                                Log.e("Firestore", "Failed to update alarm " + alarmId, e);
                                                buttonView.setChecked(!isChecked);
                                                if (getContext() != null) {
                                                    Toast.makeText(getContext(), "Failed to update setting.", Toast.LENGTH_SHORT).show();
                                                }
                                            });
                                });

                                //Fetch data from document
                                long startTimeInMinutes = document.contains("startTimeInMinutes") ? document.getLong("startTimeInMinutes") : 0L;
                                long endTimeInMinutes = document.contains("endTimeInMinutes") ? document.getLong("endTimeInMinutes") : 0L;
                                long uvThreshold = document.contains("uvThreshold") ? document.getLong("uvThreshold") : 0L;
                                boolean isEnabled = document.contains("enabled") ? document.getBoolean("enabled") : true;

                                long startHour = startTimeInMinutes / 60;
                                long startMinute = startTimeInMinutes % 60;
                                long endHour = endTimeInMinutes / 60;
                                long endMinute = endTimeInMinutes % 60;

                                //Display views
                                timeView.setText(String.format(Locale.getDefault(), "%02d:%02d - %02d:%02d", startHour, startMinute, endHour, endMinute));
                                repeatView.setText(String.format("On when UV Index: %d", uvThreshold));
                                alarmSwitch.setChecked(isEnabled);

                                alarmsContainer.addView(alertCard);
                            }
                        }
                    } else {
                        //Task failed
                        Log.e("Firestore", "Error getting document", task.getException());
                        emptyState.setVisibility(View.VISIBLE);
                        alarmsContainer.setVisibility(View.GONE);
                        Toast.makeText(getContext(), "Failed to load alert", Toast.LENGTH_SHORT).show();
                    }
                });
    }

//    private void deleteSmartAlert (String userId, String alarmId){
//        db.collection("users").document(userId).collection("settings").document(alarmId)
//                .delete()
//                .addOnSucessListener( aVoid ->{
//                    W
//                })
//    }
}
