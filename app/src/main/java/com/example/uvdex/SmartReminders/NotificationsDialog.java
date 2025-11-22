package com.example.uvdex.SmartReminders;

import android.app.TimePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;

import androidx.annotation.NonNull;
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

// Handles the user interface dialog to add/manage alarm and triggers the background work
public class NotificationsDialog extends DialogFragment {

    public static final int NUMBER_OF_MINUTES_IN_1_HOUR = 60;
    private Spinner spinnerFrequency, spinnerUvThreshold;
    private Button btnStartTime, btnEndTime, btnDelete;
    TextView btnSaveReminder, btnCancel;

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

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        // Make the delete button visible and functional only when editing an alarm
        if (alarmIdToEdit != null) {
            btnDelete.setVisibility(View.VISIBLE);
            btnDelete.setOnClickListener(v -> {
                FirebaseUser currentUser = auth.getCurrentUser();
                if (currentUser != null) {
                    // Directly call the delete method without confirmation
                    deleteSmartAlert(currentUser.getUid(), alarmIdToEdit);
                }
            });
        } else {
            btnDelete.setVisibility(View.GONE);
        }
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
        btnDelete = view.findViewById(R.id.btnDelete);
    }

    private void setupSpinners(){
        if (getContext() == null) {
            return;
        }
        //frequency dropdown (for the sake of demo, we include the minutes)
        String[] frequencies = {"Every 1 minute", "Every 2 minutes", "Every 3 minutes", "Every 4 minutes", "Every 1 hour", "Every 2 hours", "Every 3 hours", "Every 4 hours"};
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

        //Fetch Frequency
        //Determines if user chose hours or minutes
        String selectedFrequencyText = spinnerFrequency.getSelectedItem().toString();
        long frequencyValue;
        String frequencyUnit;

        if(selectedFrequencyText.contains("minute")){
            frequencyUnit = "minutes";
            frequencyValue = Long.parseLong(selectedFrequencyText.replaceAll("[^0-9]", ""));
        } else {
            frequencyUnit ="hours";
            frequencyValue = Long.parseLong(selectedFrequencyText.replaceAll("[^0-9]", ""));

        }

        //Fetch Uv and message
        int uvThreshold = (int) spinnerUvThreshold.getSelectedItem();
        String customMessage = editTextMessage.getText().toString();

        //Validate start/end hour
        if(startHour == -1 || endHour == -1){
            Toast.makeText(getContext(), "Please select start and end times", Toast.LENGTH_SHORT).show();
            return;
        }

        //convert time to total minutes
        int startTimeInMinutes = startHour * NUMBER_OF_MINUTES_IN_1_HOUR + startMinute;
        int endTimeInMinutes = endHour * NUMBER_OF_MINUTES_IN_1_HOUR + endMinute;

        if (isValidStartEndTime(endTimeInMinutes, startTimeInMinutes)) return;

        //Get current user
        FirebaseUser currentUser = auth.getCurrentUser();
        if(currentUser == null) {
            Toast.makeText(getContext(), "User not logged in", Toast.LENGTH_SHORT).show();
            return;
        }
        String userId = currentUser.getUid();

        // **FIX 1: Call to saveSettingsFirestore is separated. It no longer calls create/edit itself.**
        Map<String, Object> reminderSettings = saveSettingsFirestore(uvThreshold, startTimeInMinutes, endTimeInMinutes, frequencyValue, frequencyUnit, customMessage);

        // **FIX 2: Logic to save frequency for the other feature (countdown) is moved here.**

        storeFrequencyForCountdown(userId, (int) frequencyValue, frequencyUnit);

        if (alarmIdToEdit != null ){
            editReminder(userId, reminderSettings);
        } else {
            createReminder(userId, reminderSettings);
        }
    }

    // **FIX 3: This method is now non-static and only creates the map.**
    // It can now correctly access the 'auth' instance variable.
    @NonNull
    private Map<String, Object> saveSettingsFirestore(int uvThreshold, int startTimeInMinutes, int endTimeInMinutes, long frequencyValue, String frequencyUnit, String customMessage) {
        Map<String, Object> reminderSettings = new HashMap<>();
        reminderSettings.put("uvThreshold", uvThreshold);
        reminderSettings.put("startTimeInMinutes", startTimeInMinutes);
        reminderSettings.put("endTimeInMinutes", endTimeInMinutes);
        reminderSettings.put("frequencyValue", frequencyValue);
        reminderSettings.put("frequencyUnit", frequencyUnit);
        reminderSettings.put("customMessage", customMessage);
        reminderSettings.put("last_notification_timestamp", 0L);
        reminderSettings.put("enabled", true);

        return reminderSettings;
    }

    private void storeFrequencyForCountdown(String userId,int frequencyValue, String frequencyUnit) {
        Map<String, Object> frequencyData = new HashMap<>();
        if (frequencyUnit.equals("hours")) {
            frequencyData.put("sunscreenFrequencyHours", frequencyValue);
            frequencyData.put("sunscreenFrequencyMinutes", 0);
        } else {
            frequencyData.put("sunscreenFrequencyHours", 0);
            frequencyData.put("sunscreenFrequencyMinutes", frequencyValue);
        }
        frequencyData.put("lastUpdated", System.currentTimeMillis());

        Log.d("FrequencyDebug", "=== SAVING FREQUENCY TO FIRESTORE ===");
        Log.d("FrequencyDebug", "User ID: " + userId);
        Log.d("FrequencyDebug", "Frequency: " + frequencyValue + " " + frequencyUnit);

        db.collection("users").document(userId).collection("user_preferences")
                .document("sunscreen_settings")
                .set(frequencyData)
                .addOnSuccessListener(aVoid -> {
                    Log.d("FrequencyDebug", "SUCCESS: Frequency saved for countdown: " + frequencyValue + " " + frequencyUnit);
                })
                .addOnFailureListener(e -> {
                    Log.e("FrequencyDebug", "FAILED to save frequency: " + e.getMessage());
                });
    }

    private void createReminder(String userId, Map<String, Object> reminderSettings) {
        db.collection("users").document(userId).collection("settings")
                .add(reminderSettings)
                .addOnSuccessListener(documentReference -> {
                    Log.d("Firestore", "New document saved with ID: " + documentReference.getId());

                    //Send a successful message
                    if (getContext() != null) {
                        Toast.makeText(getContext(), "Smart Alert Saved", Toast.LENGTH_SHORT).show();
                    }

                    if (isAdded() && getParentFragmentManager() != null) {
                        Bundle result = new Bundle();
                        result.putBoolean("refreshList", true);
                        getParentFragmentManager().setFragmentResult("alarmAction", result);
                    }

                    // **FIX 4: Pass the NEW document ID from documentReference**
                    triggerImmediateConditionCheck(documentReference.getId(), reminderSettings);

                    dismiss();
                })
                .addOnFailureListener(e -> {
                    Log.w("FirestoreError", "Error writing document", e); // 'e' is the exception
                    if (getContext() != null)
                        Toast.makeText(getContext(), "Error saving settings", Toast.LENGTH_SHORT).show();
                });
    }

    private void editReminder(String userId, Map<String, Object> reminderSettings) {
        db.collection("users").document(userId).collection("settings").document(alarmIdToEdit)
                // **FIX 5: Use update() instead of set() to avoid accidental data loss if map is incomplete.**
                .update(reminderSettings)
                .addOnSuccessListener(aVoid -> { // **FIX 6: The listener for set/update is on `aVoid`, not `documentReference`**
                    Log.d("Firestore", "Document with ID " + alarmIdToEdit + " successfully updated: ");

                    triggerImmediateConditionCheck(alarmIdToEdit,reminderSettings);
                    //Send a successful message
                    if (getContext() != null) {
                        Toast.makeText(getContext(), "Smart Alert Saved", Toast.LENGTH_SHORT).show();
                    }

                    if (isAdded() && getParentFragmentManager() != null) {
                        Bundle result = new Bundle();
                        result.putBoolean("refreshList", true);
                        getParentFragmentManager().setFragmentResult("alarmAction", result);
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
                    if(getContext() != null) { // Add null check for context
                        WorkManager.getInstance(requireContext()).cancelUniqueWork("UvCheckWorker");
                        Toast.makeText(getContext(), "Smart Alert Disabled.", Toast.LENGTH_SHORT).show();
                    }
                    //Clear the UI fields to give user feedback
                    clearUiFields();
                })
                .addOnFailureListener(e -> {
                    if(getContext() != null) { // Add null check for context
                        Toast.makeText(getContext(), "Could not disable alert.", Toast.LENGTH_SHORT).show();
                    }
                });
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
                        long frequencyValue = documentSnapshot.contains("frequencyValue") ? documentSnapshot.getLong("frequencyValue") : 1L;
                        String frequencyUnit = documentSnapshot.contains("frequencyUnit") ? documentSnapshot.getString("frequencyUnit") : "minutes";
                        long uvThreshold = documentSnapshot.contains("uvThreshold") ? documentSnapshot.getLong("uvThreshold") : 3L; // Default to 3
                        String customMessage = documentSnapshot.getString("customMessage");

                        loadSavedSettingsFromDatabase(documentSnapshot, startTimeInMinutes, endTimeInMinutes, customMessage);
                    }
                })
                .addOnFailureListener(e -> {
                    //Handle failure
                    if(getContext() != null) { // Add null check for context
                        Toast.makeText(getContext(), "Failed to load alarm settings", Toast.LENGTH_SHORT).show();
                    }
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

    private void loadUvThresholdSpinner(DocumentSnapshot documentSnapshot) {
        if (documentSnapshot.contains("uvThreshold")) {
            int uvValue = documentSnapshot.getLong("uvThreshold").intValue();
            ArrayAdapter<Integer> adapter = (ArrayAdapter<Integer>) spinnerUvThreshold.getAdapter();
            if(adapter != null) { // Add null check for adapter
                int uvPos = adapter.getPosition(uvValue);
                if (uvPos >= 0) {
                    spinnerUvThreshold.setSelection(uvPos);
                }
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

    private void loadFrequencyHoursField (DocumentSnapshot documentSnapshot){
        if(!documentSnapshot.contains("frequencyValue") || !documentSnapshot.contains("frequencyUnit")){
            //Select default selection if data is missing
            spinnerFrequency.setSelection(0);
            return;
        }

        long frequencyValue = documentSnapshot.getLong("frequencyValue");
        String frequencyUnit = documentSnapshot.getString("frequencyUnit");

        //Determine if unit is hours or hour, minute or minutes
        String unitLabel = frequencyUnit;
        if(frequencyValue == 1 && frequencyUnit.endsWith("s")) {
            unitLabel = frequencyUnit.substring(0, frequencyUnit.length() - 1);
        }

        //String format used for adapter
        String targetString = String.format("Every %d %s", frequencyValue, unitLabel);

        // Store spinner string into adapter using the format defined by targetString
        ArrayAdapter<String> adapter = (ArrayAdapter<String>) spinnerFrequency.getAdapter();
        if(adapter != null) { // Add null check for adapter
            int position = adapter.getPosition(targetString);

            if (position >= 0) {
                spinnerFrequency.setSelection(position);
            } else {
                // safely default to the first option.
                spinnerFrequency.setSelection(0);
            }
        }
    }

    // Deletes the document from Firestore and refreshes the UI
    private void deleteSmartAlert(String userId, String alarmId) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection("users").document(userId).collection("settings").document(alarmId)
                .delete()
                .addOnSuccessListener( aVoid -> {
                    if (getContext()!= null){
                        Toast.makeText(getContext(), "Smart Reminder Deleted", Toast.LENGTH_SHORT).show();
                        Bundle result = new Bundle();
                        result.putBoolean("refreshList", true);
                        getParentFragmentManager().setFragmentResult("alarmAction", result);
                        dismiss();
                    }
                })
                .addOnFailureListener( e-> {
                    if (getContext()!= null){
                        Toast.makeText(getContext(), "Failed to delete notification.", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void triggerImmediateConditionCheck(String alarmId, Map<String, Object> alarmSettings) {
        if (getContext() == null || alarmId == null) return; // Add null check for alarmId

        Log.d("NotificationsDialog", "Triggering immediate condition check for alarm: " + alarmId);

        // Use AlarmReceiver to trigger an immediate check
        Intent alarmIntent = new Intent(getContext(), AlarmReceiver.class);
        alarmIntent.setAction("com.example.uvdex.SMART_REMINDER_CHECK");
        alarmIntent.putExtra("alarmId", alarmId);
        getContext().sendBroadcast(alarmIntent);
    }
}
