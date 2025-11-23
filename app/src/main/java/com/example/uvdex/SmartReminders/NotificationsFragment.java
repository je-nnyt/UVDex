package com.example.uvdex.SmartReminders;

import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentResultListener;

import com.example.uvdex.R;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

// Display and manage the single alarm UI
public class NotificationsFragment extends Fragment {

    private LinearLayout alarmsContainer;
    private View emptyState;
    private FloatingActionButton fabAddAlarm;


    @Override
    public void onResume() {
        super.onResume();
        try {
            startUvMonitoringService();
        } catch (Exception e) {
            Toast.makeText(getContext(),"Failed to start monitoring service", Toast.LENGTH_SHORT).show();
            
        }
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
        fabAddAlarm = view.findViewById(R.id.fabAddAlarm);

        //Set up a listener to wait for a result from the dialog
        getParentFragmentManager().setFragmentResultListener("alarmAction", this, new FragmentResultListener() {
            @Override
            public void onFragmentResult(@NonNull String requestKey, @NonNull Bundle result) {
                if (result.getBoolean("refreshList")) {
                    //refresh the list
                    loadExistingSmartAlert();
                }
            }
        });

        //user clicks on the + button
        fabAddAlarm.setOnClickListener(v -> {
            NotificationsDialog dialog = NotificationsDialog.newInstance(null);
            dialog.show(getParentFragmentManager(), "AddAlarmDialog");
        });

        //Load any existing alerts when the screen first appears
        loadExistingSmartAlert();

        return view;
    }

    //Fetches the single alarm from firestore and displays the alarm card or empty state
    public void loadExistingSmartAlert() {
        if (!isAdded()) return; // Check if fragment is attached to an activity

        try {
            FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
            FirebaseFirestore db = FirebaseFirestore.getInstance();
            String userId = user.getUid();

            // Clear the existing alarms
            alarmsContainer.removeAllViews();
            if (user == null) {
                // Handle the case where the user is not logged in
                alarmsContainer.removeAllViews();
                return;
            }

            db.collection("users").document(userId).collection("settings")
                    .get()
                    .addOnCompleteListener(task -> {
                        if (!isAdded()) {
                            return; // return if user navigated away
                        }
                        if (task.isSuccessful()) {

                            if (task.getResult().isEmpty()) {
                                //No alarms saved
                                emptyState.setVisibility(View.VISIBLE);
                                alarmsContainer.setVisibility(View.GONE);
                                fabAddAlarm.setVisibility(View.VISIBLE);
                            } else {
                                //Alarm exists, show the container
                                emptyState.setVisibility(View.GONE);
                                alarmsContainer.setVisibility(View.VISIBLE);
                                fabAddAlarm.setVisibility(View.GONE);
                                for (DocumentSnapshot document : task.getResult()) {
                                    View alertCard = getLayoutInflater().inflate(R.layout.item_alarm, alarmsContainer, false);

                                    //Get the unique alert id
                                    String alarmId = document.getId();

                                    //Find views of alert iterm
                                    TextView timeView = alertCard.findViewById(R.id.timeText);
                                    TextView repeatView = alertCard.findViewById(R.id.frequencyText);
                                    TextView uvThresholdView = alertCard.findViewById(R.id.uvThresholdText);
                                    Switch alarmSwitch = alertCard.findViewById(R.id.alarmSwitch);

                                    //Add a listener of the entire card for modification of settings
                                    editListener(alertCard, alarmId);

                                    //Add a listener for the alarm switch
                                    switchListener(alarmSwitch, db, userId, alarmId);

                                    //Fetch data from document
                                    long uvThreshold = 0;
                                    long frequencyValue = 0;
                                    String frequencyUnit = null;
                                    boolean isEnabled = false;
                                    long startHour = 0;
                                    long startMinute = 0;
                                    long endHour = 0;
                                    long endMinute = 0;

                                    try {
                                        long startTimeInMinutes = document.contains("startTimeInMinutes") ? document.getLong("startTimeInMinutes") : 0L;
                                        long endTimeInMinutes = document.contains("endTimeInMinutes") ? document.getLong("endTimeInMinutes") : 0L;
                                        uvThreshold = document.contains("uvThreshold") ? document.getLong("uvThreshold") : 0L;
                                        frequencyValue = document.contains("frequencyValue") ? document.getLong("frequencyValue") : 0L;
                                        frequencyUnit = document.contains("frequencyUnit") ? document.getString("frequencyUnit") : "";
                                        isEnabled = document.contains("enabled") ? document.getBoolean("enabled") : true;

                                        startHour = startTimeInMinutes / 60;
                                        startMinute = startTimeInMinutes % 60;
                                        endHour = endTimeInMinutes / 60;
                                        endMinute = endTimeInMinutes % 60;
                                    } catch (Exception e) {
                                        throw new RuntimeException(e);
                                    }

                                    //Display views
                                    timeView.setText(String.format(Locale.getDefault(), "%02d:%02d - %02d:%02d", startHour, startMinute, endHour, endMinute));
                                    repeatView.setText(String.format("Reminds you every: " + frequencyValue +  " " + frequencyUnit));
                                    uvThresholdView.setText(String.format("UV Index Threshold: %d", uvThreshold));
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
        } catch (NullPointerException e) {
            Toast.makeText(getContext(),"authentication error, sign-in again", Toast.LENGTH_SHORT).show();
        } catch (Exception e){
            Toast.makeText(getContext(),"error loading smart reminder", Toast.LENGTH_SHORT).show();
        }
    }

    private void editListener(View alertCard, String alarmId) {
        alertCard.setOnClickListener(v -> {
            NotificationsDialog dialog = NotificationsDialog.newInstance(alarmId);
            dialog.show(getParentFragmentManager(), "EditAlarmDialog");

        });
    }

    private void switchListener(Switch alarmSwitch, FirebaseFirestore db, String userId, String alarmId) {
        alarmSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            Map<String, Object> updates = new HashMap<>();
            updates.put("enabled", isChecked);

            if (!isChecked) {
                updates.put("last_notification_timestamp", 0L);
            }
            db.collection("users").document(userId).collection("settings").document(alarmId)
                    .update(updates)
                    .addOnSuccessListener(aVoid -> {
                        Log.d("Firestore", "Alarm" + alarmId + "enabled status updated to " + isChecked);
                        startUvMonitoringService();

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
    }

}
