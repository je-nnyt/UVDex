package com.example.uvdex;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.*;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class NotificationsFragment extends Fragment {

    private FloatingActionButton fabAddAlarm;
    private LinearLayout alarmsContainer, emptyState;
    private List<Alarm> alarms = new ArrayList<>();

    // Firebase
    private FirebaseFirestore db;
    private FirebaseAuth auth;
    private ListenerRegistration alarmsListener;

    // Firestore constants
    private static final String COLLECTION_ALARMS = "sunscreenAlarms";
    private static final String FIELD_USER_ID = "userId";
    private static final String FIELD_HOUR = "hour";
    private static final String FIELD_MINUTE = "minute";
    private static final String FIELD_AMPM = "ampm";
    private static final String FIELD_REPEAT = "repeat";
    private static final String FIELD_VIBRATE = "vibrate";
    private static final String FIELD_MESSAGE = "message";
    private static final String FIELD_ENABLED = "enabled";
    private static final String FIELD_CREATED_AT = "createdAt";

    public NotificationsFragment() {
        // Required empty public constructor
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_notifications, container, false);

        // Initialize Firebase
        db = FirebaseFirestore.getInstance();
        auth = FirebaseAuth.getInstance();

        initializeViews(view);
        setupClickListeners();

        return view;
    }

    @Override
    public void onStart() {
        super.onStart();
        startListeningToAlarms();
    }

    @Override
    public void onStop() {
        super.onStop();
        if (alarmsListener != null) {
            alarmsListener.remove();
        }
    }

    private void initializeViews(View view) {
        fabAddAlarm = view.findViewById(R.id.fabAddAlarm);
        alarmsContainer = view.findViewById(R.id.alarmsContainer);
        emptyState = view.findViewById(R.id.emptyState);
    }

    private void setupClickListeners() {
        fabAddAlarm.setOnClickListener(v -> showAddAlarmDialog());
    }

    private void startListeningToAlarms() {
        String userId = getCurrentUserId();
        if (userId == null) return;

        alarmsListener = db.collection(COLLECTION_ALARMS)
                .whereEqualTo(FIELD_USER_ID, userId)
                .orderBy(FIELD_CREATED_AT, Query.Direction.DESCENDING)
                .addSnapshotListener((value, error) -> {
                    if (error != null) {
                        Toast.makeText(requireContext(), "Error loading alarms", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    alarms.clear();
                    if (value != null) {
                        for (QueryDocumentSnapshot doc : value) {
                            Alarm alarm = doc.toObject(Alarm.class);
                            alarm.setId(doc.getId());
                            alarms.add(alarm);
                        }
                    }
                    updateUI();
                });
    }

    private void showAddAlarmDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext());
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_add_alarm, null);
        builder.setView(dialogView);

        // Initialize dialog components
        NumberPicker hourPicker = dialogView.findViewById(R.id.hourPicker);
        NumberPicker minutePicker = dialogView.findViewById(R.id.minutePicker);
        Spinner ampmSpinner = dialogView.findViewById(R.id.ampmSpinner);
        Spinner repeatSpinner = dialogView.findViewById(R.id.repeatSpinner);
        Switch vibrateSwitch = dialogView.findViewById(R.id.vibrateSwitch);
        EditText messageEditText = dialogView.findViewById(R.id.messageEditText);
        Button btnCancel = dialogView.findViewById(R.id.btnCancel);
        Button btnSave = dialogView.findViewById(R.id.btnSave);

        // Setup number pickers
        hourPicker.setMinValue(1);
        hourPicker.setMaxValue(12);
        hourPicker.setValue(9); // Default to 9 AM

        minutePicker.setMinValue(0);
        minutePicker.setMaxValue(59);
        minutePicker.setValue(0);
        minutePicker.setFormatter(value -> String.format("%02d", value));

        // Setup spinners
        ArrayAdapter<String> ampmAdapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_item, new String[]{"AM", "PM"});
        ampmAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        ampmSpinner.setAdapter(ampmAdapter);

        ArrayAdapter<String> repeatAdapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_item,
                new String[]{"Once", "Daily", "Weekdays", "Weekends"});
        repeatAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        repeatSpinner.setAdapter(repeatAdapter);

        AlertDialog dialog = builder.create();

        btnCancel.setOnClickListener(v -> dialog.dismiss());
        btnSave.setOnClickListener(v -> {
            int hour = hourPicker.getValue();
            int minute = minutePicker.getValue();
            String ampm = ampmSpinner.getSelectedItem().toString();
            String repeat = repeatSpinner.getSelectedItem().toString();
            boolean vibrate = vibrateSwitch.isChecked();
            String message = messageEditText.getText().toString().trim();

            if (message.isEmpty()) {
                message = "Time to apply sunscreen!";
            }

            saveAlarmToFirestore(hour, minute, ampm, repeat, vibrate, message);
            dialog.dismiss();
        });

        dialog.show();
    }

    private void saveAlarmToFirestore(int hour, int minute, String ampm, String repeat,
                                      boolean vibrate, String message) {
        String userId = getCurrentUserId();
        if (userId == null) {
            Toast.makeText(requireContext(), "Please sign in to save alarms", Toast.LENGTH_SHORT).show();
            return;
        }

        Map<String, Object> alarmData = new HashMap<>();
        alarmData.put(FIELD_USER_ID, userId);
        alarmData.put(FIELD_HOUR, hour);
        alarmData.put(FIELD_MINUTE, minute);
        alarmData.put(FIELD_AMPM, ampm);
        alarmData.put(FIELD_REPEAT, repeat);
        alarmData.put(FIELD_VIBRATE, vibrate);
        alarmData.put(FIELD_MESSAGE, message);
        alarmData.put(FIELD_ENABLED, true);
        alarmData.put(FIELD_CREATED_AT, FieldValue.serverTimestamp());

        db.collection(COLLECTION_ALARMS)
                .add(alarmData)
                .addOnSuccessListener(documentReference -> {
                    Toast.makeText(requireContext(), "Alarm saved!", Toast.LENGTH_SHORT).show();
                    // Alarm will be scheduled when it's loaded from Firestore
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(requireContext(), "Failed to save alarm", Toast.LENGTH_SHORT).show();
                });
    }

    private void updateAlarmInFirestore(Alarm alarm) {
        Map<String, Object> updates = new HashMap<>();
        updates.put(FIELD_ENABLED, alarm.isEnabled());
        updates.put(FIELD_HOUR, alarm.getHour());
        updates.put(FIELD_MINUTE, alarm.getMinute());
        updates.put(FIELD_AMPM, alarm.getAmpm());
        updates.put(FIELD_REPEAT, alarm.getRepeat());
        updates.put(FIELD_VIBRATE, alarm.isVibrate());
        updates.put(FIELD_MESSAGE, alarm.getMessage());

        db.collection(COLLECTION_ALARMS).document(alarm.getId())
                .update(updates)
                .addOnFailureListener(e -> {
                    Toast.makeText(requireContext(), "Failed to update alarm", Toast.LENGTH_SHORT).show();
                });
    }

    private void deleteAlarmFromFirestore(String alarmId) {
        db.collection(COLLECTION_ALARMS).document(alarmId)
                .delete()
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(requireContext(), "Alarm deleted", Toast.LENGTH_SHORT).show();
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(requireContext(), "Failed to delete alarm", Toast.LENGTH_SHORT).show();
                });
    }

    private void updateUI() {
        if (alarms.isEmpty()) {
            emptyState.setVisibility(View.VISIBLE);
            alarmsContainer.setVisibility(View.GONE);
        } else {
            emptyState.setVisibility(View.GONE);
            alarmsContainer.setVisibility(View.VISIBLE);
            displayAlarms();
        }
    }

    private void displayAlarms() {
        alarmsContainer.removeAllViews();

        for (Alarm alarm : alarms) {
            View alarmView = LayoutInflater.from(requireContext())
                    .inflate(R.layout.item_alarm, alarmsContainer, false);

            TextView timeText = alarmView.findViewById(R.id.timeText);
            TextView repeatText = alarmView.findViewById(R.id.repeatText);
            Switch alarmSwitch = alarmView.findViewById(R.id.alarmSwitch);
            ImageButton deleteBtn = alarmView.findViewById(R.id.deleteBtn);

            String time = String.format("%d:%02d %s", alarm.getHour(), alarm.getMinute(), alarm.getAmpm());
            timeText.setText(time);
            repeatText.setText(alarm.getRepeat());

            alarmSwitch.setChecked(alarm.isEnabled());

            // Toggle alarm enabled/disabled
            alarmSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
                alarm.setEnabled(isChecked);
                updateAlarmInFirestore(alarm);
                if (isChecked) {
                    scheduleAlarm(alarm);
                } else {
                    cancelAlarm(alarm);
                }
            });

            deleteBtn.setOnClickListener(v -> {
                deleteAlarmFromFirestore(alarm.getId());
                cancelAlarm(alarm);
            });

            // Schedule alarm if enabled
            if (alarm.isEnabled()) {
                scheduleAlarm(alarm);
            }

            alarmsContainer.addView(alarmView);
        }
    }

    private void scheduleAlarm(Alarm alarm) {
        AlarmManager alarmManager = (AlarmManager) requireContext().getSystemService(Context.ALARM_SERVICE);
        Intent intent = new Intent(requireContext(), AlarmReceiver.class);
        intent.putExtra("alarmId", alarm.getId());
        intent.putExtra("message", alarm.getMessage());
        intent.putExtra("vibrate", alarm.isVibrate());

        // Use alarm ID as request code to ensure unique PendingIntent
        PendingIntent pendingIntent = PendingIntent.getBroadcast(requireContext(),
                alarm.getId().hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.HOUR, alarm.getHour());
        calendar.set(Calendar.MINUTE, alarm.getMinute());
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.AM_PM, alarm.getAmpm().equals("AM") ? Calendar.AM : Calendar.PM);

        // If the time is in the past, set it for tomorrow
        if (calendar.getTimeInMillis() <= System.currentTimeMillis()) {
            calendar.add(Calendar.DAY_OF_YEAR, 1);
        }

        alarmManager.setExact(AlarmManager.RTC_WAKEUP, calendar.getTimeInMillis(), pendingIntent);
    }

    private void cancelAlarm(Alarm alarm) {
        AlarmManager alarmManager = (AlarmManager) requireContext().getSystemService(Context.ALARM_SERVICE);
        Intent intent = new Intent(requireContext(), AlarmReceiver.class);

        PendingIntent pendingIntent = PendingIntent.getBroadcast(requireContext(),
                alarm.getId().hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        alarmManager.cancel(pendingIntent);
    }

    private String getCurrentUserId() {
        if (auth.getCurrentUser() != null) {
            return auth.getCurrentUser().getUid();
        }
        return null;
    }

    // Alarm model class
    public static class Alarm {
        private String id;
        private String userId;
        private int hour;
        private int minute;
        private String ampm;
        private String repeat;
        private boolean vibrate;
        private String message;
        private boolean enabled;
        private Object createdAt;

        public Alarm() {}

        public Alarm(String userId, int hour, int minute, String ampm, String repeat,
                     boolean vibrate, String message, boolean enabled) {
            this.userId = userId;
            this.hour = hour;
            this.minute = minute;
            this.ampm = ampm;
            this.repeat = repeat;
            this.vibrate = vibrate;
            this.message = message;
            this.enabled = enabled;
        }

        // Getters and Setters
        public String getId() { return id; }
        public void setId(String id) { this.id = id; }

        public String getUserId() { return userId; }
        public void setUserId(String userId) { this.userId = userId; }

        public int getHour() { return hour; }
        public void setHour(int hour) { this.hour = hour; }

        public int getMinute() { return minute; }
        public void setMinute(int minute) { this.minute = minute; }

        public String getAmpm() { return ampm; }
        public void setAmpm(String ampm) { this.ampm = ampm; }

        public String getRepeat() { return repeat; }
        public void setRepeat(String repeat) { this.repeat = repeat; }

        public boolean isVibrate() { return vibrate; }
        public void setVibrate(boolean vibrate) { this.vibrate = vibrate; }

        public String getMessage() { return message; }
        public void setMessage(String message) { this.message = message; }

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }

        public Object getCreatedAt() { return createdAt; }
        public void setCreatedAt(Object createdAt) { this.createdAt = createdAt; }
    }
}