package com.example.uvdex.SmartReminders;

import android.app.TimePickerDialog;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;

import androidx.fragment.app.DialogFragment;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import com.example.uvdex.R;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.*;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import javax.annotation.Nullable;

// Handles the dialog to add alarm
public class NotificationsDialog extends DialogFragment {

    public static final int NUMBER_OF_MINUTES_IN_1_HOUR = 60;
    private Spinner spinnerFrequency, spinnerUvThreshold;
    private Button btnStartTime, btnEndTime, btnSaveReminder, btnCancel;

    private EditText editTextMessage;
    private int startHour = -1, startMinute =-1;
    private int endHour = -1, endMinute =-1 ;

    // Firebase
    private FirebaseFirestore db;
    private FirebaseAuth auth;

    private String alarmIdToEdit = null;


    public NotificationsDialog() {
        // Required empty public constructor
    }

    //Creates a dialog and pass the alarmId to it
    public static NotificationsDialog newInstance(String alarmId){
        NotificationsDialog dialog = new NotificationsDialog();
        Bundle args = new Bundle();
        args.putString("alarm_id", alarmId);
        dialog.setArguments(args);
        return dialog;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState){
        super.onCreate(savedInstanceState);
        //Retrieve the alarmId when dialog is created
        if (getArguments() != null){
            alarmIdToEdit=getArguments().getString("alarm_id");
        }
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View view = inflater.inflate(com.example.uvdex.R.layout.dialog_add_alarm, container, false);

        // Initialize Firebase
        db = FirebaseFirestore.getInstance();
        auth = FirebaseAuth.getInstance();

        findViewsForEachElement(view);

        setFieldsValue();

        // Add a listener for the disable button --- (TO FIX
//        if (btnDisableReminder != null) {
//            btnDisableReminder.setOnClickListener(v -> disableSmartReminder());
//        }

        setupSpinners();

        //Load data only if in edit mode
        if(alarmIdToEdit != null){
            loadExistingAlarmSettings(alarmIdToEdit);
        } else {
            //Set default text in dialog for new alarm to add
            clearUiFields();
        }
        return view;
    }

    private void setFieldsValue() {
        btnStartTime.setText("Start Time");
        btnEndTime.setText("End Time");
        btnStartTime.setOnClickListener(v -> showTimePickerDialog(true));
        btnEndTime.setOnClickListener(v -> showTimePickerDialog(false));
        btnSaveReminder.setOnClickListener(v -> saveSmartReminder());
        btnCancel.setOnClickListener( v-> dismiss());
    }

    private void findViewsForEachElement(View view) {
        btnCancel = view.findViewById(R.id.btnCancel);
        spinnerFrequency = view.findViewById(R.id.spinnerFrequency);
        spinnerUvThreshold = view.findViewById(R.id.spinnerUvThreshold);
        btnStartTime = view.findViewById(R.id.btnStartTime);
        btnEndTime = view.findViewById(R.id.btnEndTime);
        editTextMessage = view.findViewById(R.id.editTxt_Message);
        btnSaveReminder = view.findViewById(R.id.btnSaveReminder);
    }

    private void setupSpinners(){
        if (getContext() == null) {
            return;
        }
        //frequency dropdown
        String[] frequencies = {"Every 1 hour", "Every 2 hours", "Every 3 hours", "Every 4 hours"};
        ArrayAdapter<String> frequencyAdapter = new ArrayAdapter<>(getContext(), android.R.layout.simple_spinner_item, frequencies);
        frequencyAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerFrequency.setAdapter(frequencyAdapter);

        //uv threshold dropdown
        Integer[] uvLevels = {0,3,4,5,6,7,8,9,10,11};
        ArrayAdapter<Integer> uvThresholdAdapter = new ArrayAdapter<>(getContext(), android.R.layout.simple_spinner_item, uvLevels);
        uvThresholdAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerUvThreshold.setAdapter(uvThresholdAdapter);
    }

    private void showTimePickerDialog(boolean isStartTime) {
        if(getContext() == null) return;
        int currentHour = isStartTime ? (startHour != -1 ? startHour : 9) : (endHour != -1 ? endHour : 5); // By default 9-5pm
        int currentMinute = isStartTime ? (startMinute != -1 ? startMinute : 0) : (endMinute != -1 ? endMinute : 0);

        TimePickerDialog timePickerDialog = new TimePickerDialog(getContext(),(view, hourOfDay, minuteOfHour) -> {
            String time = String.format(Locale.getDefault(), "%02d:%02d", hourOfDay, minuteOfHour);
            if (isStartTime){
                //Start time button clicked
                btnStartTime.setText(String.format("Start: %s", time));
                startHour = hourOfDay;
                startMinute = minuteOfHour;
            } else {
                //End time button clicked
                btnEndTime.setText(String.format("End: %s", time));
                endHour=hourOfDay;
                endMinute=minuteOfHour;
            }
        }, currentHour, currentMinute, true);
        timePickerDialog.show();
    }
    private void saveSmartReminder(){
        if(getContext() == null ) return;

        //Fetch values from UI
        int frequencyHours = spinnerFrequency.getSelectedItemPosition()+1;
        int uvThreshold = (int) spinnerUvThreshold.getSelectedItem();
        String customMessage = editTextMessage.getText().toString();

        if(startHour == -1 || endHour == -1){
            Toast.makeText(getContext(), "Please select start and end times", Toast.LENGTH_SHORT).show();
            return;
        }

        //convert time to total minutes
        int startTimeInMinutes = startHour * NUMBER_OF_MINUTES_IN_1_HOUR + startMinute;
        int endTimeInMinutes = endHour * NUMBER_OF_MINUTES_IN_1_HOUR + endMinute;

        if (isValidStartEndTime(endTimeInMinutes, startTimeInMinutes)) return;

        // Get current user
        FirebaseUser currentUser = auth.getCurrentUser();
        if(currentUser == null) {
            Toast.makeText(getContext(), "User not logged in", Toast.LENGTH_SHORT).show();
            return;
        }
        String userId = currentUser.getUid();

        //Save settings to a Firestore document
        Map<String, Object> reminderSettings = new HashMap<>();
        reminderSettings.put("uvThreshold", uvThreshold);
        reminderSettings.put("startTimeInMinutes", startTimeInMinutes);
        reminderSettings.put("endTimeInMinutes", endTimeInMinutes);
        reminderSettings.put("frequencyHours", frequencyHours);
        reminderSettings.put("customMessage", customMessage);
        reminderSettings.put("last_notification_timestamp", 0L);
        reminderSettings.put("enabled", true);
        storeFrequencyForCountdown(userId, frequencyHours);
        if (alarmIdToEdit != null ){
            editReminder(userId, reminderSettings);
        } else {
            createReminder(userId, reminderSettings);
        }
    }
    private void storeFrequencyForCountdown(String userId, int frequencyHours) {
        Map<String, Object> frequencyData = new HashMap<>();
        frequencyData.put("sunscreenFrequencyHours", frequencyHours);
        frequencyData.put("lastUpdated", System.currentTimeMillis());

        Log.d("FrequencyDebug", "=== SAVING FREQUENCY TO FIRESTORE ===");
        Log.d("FrequencyDebug", "User ID: " + userId);
        Log.d("FrequencyDebug", "Frequency: " + frequencyHours + " hours");

        db.collection("users").document(userId).collection("user_preferences")
                .document("sunscreen_settings")
                .set(frequencyData)
                .addOnSuccessListener(aVoid -> {
                    Log.d("FrequencyDebug", "SUCCESS: Frequency saved for countdown: " + frequencyHours + " hours");
                })
                .addOnFailureListener(e -> {
                    Log.e("FrequencyDebug", "FAILED to save frequency: " + e.getMessage());
                });
    }
    private void createReminder(String userId, Map<String, Object> reminderSettings) {

        //DebuG
        Log.d("FirestoreDebug", "=== Creating New Alarm ===");
        Log.d("FirestoreDebug", "UV Threshold: " + reminderSettings.get("uvThreshold"));
        Log.d("FirestoreDebug", "Start Time: " + reminderSettings.get("startTimeInMinutes"));
        Log.d("FirestoreDebug", "Last Notification Timestamp: " + reminderSettings.get("last_notification_timestamp"));
        Log.d("FirestoreDebug", "Timestamp Type: " + (reminderSettings.get("last_notification_timestamp") != null ?  reminderSettings.get("last_notification_timestamp").getClass().getSimpleName() : "null"));

                db.collection("users").document(userId).collection("settings")
                .add(reminderSettings)
                .addOnSuccessListener(documentReference -> {
                    Log.d("Firestore", "New document saved wit ID: " + documentReference);
                    //Schedule background worker
                    scheduleWorker();
                    scheduleImmediateWorker();

                    triggerImmediateUvCheck();

                    //Send a sucessful message
                    if (getContext() != null) {
                        Toast.makeText(getContext(), "Smart Alert Saved", Toast.LENGTH_SHORT).show();
                    }

                    if (isAdded() && getParentFragmentManager() != null) {
                        Bundle result = new Bundle();
                        result.putBoolean("isNewAlarm", true);
                        getParentFragmentManager().setFragmentResult("alarmSaved", result);
                    }

                    dismiss();
                })
                .addOnFailureListener(e -> {
                    Log.w("FirestoreError", "Error writing document", e); // 'e' is the exception
                    if (getContext() != null)
                        Toast.makeText(getContext(), "Error saving settings", Toast.LENGTH_SHORT).show();
                });

    }

    private void editReminder(String userId, Map<String, Object> reminderSettings) {
        int frequencyHours = (int) reminderSettings.get("frequencyHours");

        // Save the frequency for countdown
        storeFrequencyForCountdown(userId, frequencyHours);

        db.collection("users").document(userId).collection("settings").document(alarmIdToEdit)
                .set(reminderSettings)
                .addOnSuccessListener(documentReference -> {
                    Log.d("Firestore", "Document with ID " + alarmIdToEdit + " successfully updated: ");
                    //Schedule background worker
                    scheduleWorker();
                    scheduleImmediateWorker();

                    //Send a successful message
                    if (getContext() != null) {
                        Toast.makeText(getContext(), "Smart Alert Saved", Toast.LENGTH_SHORT).show();
                    }

                    if (isAdded() && getParentFragmentManager() != null) {
                        Bundle result = new Bundle();
                        result.putBoolean("isNewAlarm", true);
                        getParentFragmentManager().setFragmentResult("alarmSaved", result);
                    }

                    dismiss();

                })
                .addOnFailureListener(e -> {
                    Log.w("FirestoreError", "Error writing document", e); // 'e' is the exception
                    if (getContext() != null)
                        Toast.makeText(getContext(), "Error saving settings", Toast.LENGTH_SHORT).show();
                });
    }

    private boolean isValidStartEndTime(int endTimeInMinutes, int startTimeInMinutes) {
        if (endTimeInMinutes < startTimeInMinutes && endTimeInMinutes != 0){
            Toast.makeText(getContext(),"The start time must be before the end time", Toast.LENGTH_SHORT).show();
            return true;
        }

        if(startTimeInMinutes == endTimeInMinutes){
            Toast.makeText(getContext(), "The start and end times must be different", Toast.LENGTH_SHORT).show();
            return true;
        }
        return false;
    }

    private void scheduleWorker(){
        if(getContext() == null) return;
        PeriodicWorkRequest uvCheckWorkRequest = new PeriodicWorkRequest.Builder(UvCheckWorker.class, 15, TimeUnit.MINUTES).build();
        WorkManager.getInstance(requireContext()).enqueueUniquePeriodicWork(
                "UvCheckWorker",
                ExistingPeriodicWorkPolicy.KEEP, uvCheckWorkRequest
        );
    }

    private void scheduleImmediateWorker() {
        if (getContext() == null) return;
        OneTimeWorkRequest oneTimeWorkRequest = new OneTimeWorkRequest.Builder(UvCheckWorker.class).build();
        WorkManager.getInstance(requireContext()).enqueue(oneTimeWorkRequest);
    }

    //To test what happens if you enable after disable
    private void disableSmartReminder() {
        if(getContext() == null) return;
        FirebaseUser currentUser = auth.getCurrentUser();
        if (currentUser == null) return;
        String userId = currentUser.getUid();

        //Delete the settings from Firestore
        db.collection("users").document(userId).collection("settings").document("smartReminder")
                .delete()
                .addOnSuccessListener(aVoid -> {
                    //Cancel the background worker
                    WorkManager.getInstance(requireContext()).cancelUniqueWork("UvCheckWorker");
                    Toast.makeText(getContext(), "Smart Alert Disabled.", Toast.LENGTH_SHORT).show();
                    //Clear the UI fields to give user feedback
                    clearUiFields();
                })
                .addOnFailureListener(e -> Toast.makeText(getContext(), "Could not disable alert.", Toast.LENGTH_SHORT).show());
    }

    private void loadExistingAlarmSettings(String alarmIdToEdit){
        FirebaseUser currentUser = auth.getCurrentUser();
        if( currentUser == null || getContext() == null) return;
        String userId = currentUser.getUid();

        db.collection("users").document(userId).collection("settings").document(alarmIdToEdit)
                .get()
                .addOnSuccessListener(documentSnapshot -> {
                    if(documentSnapshot.exists() && getContext() != null ) {
                        // Fetch saved settings
                        long startTimeInMinutes = documentSnapshot.contains("startTimeInMinutes") ? documentSnapshot.getLong("startTimeInMinutes") : 0L;
                        long endTimeInMinutes = documentSnapshot.contains("endTimeInMinutes") ? documentSnapshot.getLong("endTimeInMinutes") : 0L;
                        long frequencyHours = documentSnapshot.contains("frequencyHours") ? documentSnapshot.getLong("frequencyHours") : 1L; // Default to 1 hour
                        long uvThreshold = documentSnapshot.contains("uvThreshold") ? documentSnapshot.getLong("uvThreshold") : 3L; // Default to 3
                        String customMessage = documentSnapshot.getString("customMessage");

                        loadSavedSettingsFromDatabase(documentSnapshot, startTimeInMinutes, endTimeInMinutes, customMessage);
                    }
                })
                .addOnFailureListener(e -> {
                    //Handle failure
                    Toast.makeText(getContext(), "Failed to laord alarm settings", Toast.LENGTH_SHORT).show();
                    dismiss();
                    });
}

    private void loadSavedSettingsFromDatabase(DocumentSnapshot documentSnapshot, long startTimeInMinutes, long endTimeInMinutes, String customMessage) {
        //convert time for display
        convertTimeToHours(startTimeInMinutes, endTimeInMinutes);

        //load button elements
        btnStartTime.setText(String.format(Locale.getDefault(), "Start:%02d:%02d", startHour, startMinute));
        btnEndTime.setText(String.format(Locale.getDefault(), "End:%02d:%02d", endHour, endMinute));

        //load custom message
        if (customMessage != null) {
            editTextMessage.setText(customMessage);
        }
        loadFrequencyHoursField(documentSnapshot);
        loadUvThresholdSpinner(documentSnapshot);
    }

    private void loadFrequencyHoursField(DocumentSnapshot documentSnapshot) {
        if (documentSnapshot.contains("frequencyHours")) {
            int freqPos = documentSnapshot.getLong("frequencyHours").intValue() - 1;
            if (freqPos >= 0 && freqPos < spinnerFrequency.getCount()) {
                spinnerFrequency.setSelection(freqPos);
            }
        }
    }

    private void loadUvThresholdSpinner(DocumentSnapshot documentSnapshot) {
        if (documentSnapshot.contains("uvThreshold")) {
            int uvValue = documentSnapshot.getLong("uvThreshold").intValue();
            ArrayAdapter<Integer> adapter = (ArrayAdapter<Integer>) spinnerUvThreshold.getAdapter();
            int uvPos = adapter.getPosition(uvValue);
            if (uvPos >= 0) {
                spinnerUvThreshold.setSelection(uvPos);
            }
        }
    }
    private void convertTimeToHours(long startTimeInMinutes, long endTimeInMinutes) {
        startHour = (int) (startTimeInMinutes / 60);
        startMinute = (int) (startTimeInMinutes % 60);
        endHour = (int) (endTimeInMinutes / 60);
        endMinute = (int) (endTimeInMinutes % 60);
    }

    private void clearUiFields() {
        if (!isAdded()) return; // Check if fragment is attached to an activity
        startHour = -1;
        endHour = -1;
        btnStartTime.setText("Start Time");
        btnEndTime.setText("End Time");
        editTextMessage.setText("");
        spinnerFrequency.setSelection(0);
        spinnerUvThreshold.setSelection(0);
    }

    //For testing
    private void triggerImmediateUvCheck() {
        if (getContext() == null) return;

        // Schedule an immediate worker to check conditions right after saving
        OneTimeWorkRequest immediateCheckRequest = new OneTimeWorkRequest.Builder(UvCheckWorker.class)
                .setInitialDelay(2, TimeUnit.SECONDS) // Small delay to ensure data is saved
                .build();
        WorkManager.getInstance(requireContext()).enqueue(immediateCheckRequest);

        Log.d("NotificationsDialog", "Scheduled immediate UV condition check");
    }

}
