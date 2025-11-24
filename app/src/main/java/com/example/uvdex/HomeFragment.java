package com.example.uvdex;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;


import androidx.fragment.app.Fragment;

import android.os.CountDownTimer;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.example.uvdex.Authentication.LogInActivity;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.database.MutableData;

import com.google.firebase.database.Transaction;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
//import com.google.firebase.database.*;

public class HomeFragment extends Fragment {

    private TextView welcomeText, nameText, uvIndexValue, riskLevel, recommendationsText, countdownTimer;
    private MaterialButton sunscreenButton;
    private ImageButton logoutBtn,infoBtn;

    private FirebaseAuth mAuth;

    private FirebaseFirestore db;
    private DatabaseReference userRef;
    private DatabaseReference statsRef;
    private DatabaseReference countdownRef;

    private UvRepository uvRepo;

    private CountDownTimer timer;
    private long timeRemaining = 0;
    private boolean isTimerRunning = false;

    private TextView lastAppliedText;
    private int currentFrequencyHours = 2;
    private int currentFrequencyMinutes = 0;
    private TextView levelText, pointsText;

    public static final String ACTION_UV_UPDATE = "com.example.uvdex.UV_UPDATE";
    public static final String EXTRA_UV_VALUE = "extra_uv_value";

    public HomeFragment() {
        // Required empty public constructor
    }


    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        // Inflate the layout for this fragment
        View view = inflater.inflate(R.layout.fragment_home, container, false);

        initializeViews(view);
        //
        uvIndexValue.setText("0.0");
        updateRiskLevel(0.0);
        //
        setupFirebase();
        loadUserData();
        setupSunscreenButton();
        loadLastApplicationTime();
        setupInfoButton();
        loadFrequencySetting();
        loadUserLevel();



        uvRepo = new UvRepository();
        uvRepo.start(new UvRepository.UvCallback() {
            @Override
            public void onValue(Double uvi) {

                if (!isAdded()) return;

                if (uvi == null) {
                     // treat no data as 0.0
                    uvIndexValue.setText("0.0");
                    recommendationsText.setVisibility(View.GONE);
                    riskLevel.setText("Risk: —");
                    return;
                }

                uvIndexValue.setText(String.format(java.util.Locale.US, "%.1f", uvi));
                updateRiskLevel(uvi);

                //Broadcast the new UV value system-wide
                if (getContext() != null) {
                    Intent intent = new Intent(ACTION_UV_UPDATE);
                    intent.putExtra(EXTRA_UV_VALUE, uvi);
                    getContext().sendBroadcast(intent);
                    Log.d("HomeFragment", "Broadcast sent with UV value: " + uvi);
                }

            }

            @Override
            public void onError(@NonNull DatabaseError e) {
                //0.0 instead of showing "Error"
                uvIndexValue.setText("0.0");
                updateRiskLevel(0.0);
            }
        });


        logoutBtn.setOnClickListener(v->
        {
            //Sign the user out from Firebase
            FirebaseAuth.getInstance().signOut();

            Intent intent = new Intent(getActivity(), LogInActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);

            //Add toast message to intent (login activity)
            intent.putExtra("LOGOUT_MESSAGE", "Logged out successfully");
            startActivity(intent);
            if(getActivity()!=null){
                getActivity().finish();
            }

        });
        loadDisplayName();

        getParentFragmentManager().setFragmentResultListener("frequencyUpdate", this, (requestKey, result) -> {
            boolean shouldRefresh = result.getBoolean("refresh", false);
            if (shouldRefresh) {
                if (timer != null) {
                    timer.cancel();
                    timer = null;
                }

                Log.d("FrequencyDebug", "Received frequency update signal");
                loadFrequencySetting();

                enableSunscreenButton();
                clearCountdownState();
            }
        });

        return view;
    }
    @Override
    public void onResume() {
        super.onResume();
        // Check for active countdown when fragment becomes visible
        checkForActiveCountdown();
        loadLastApplicationTime();
        loadFrequencySetting();
    }

    @Override
    public void onPause() {
        super.onPause();
        // Save current countdown state to Firebase when fragment becomes inactive
        saveCountdownState();
    }
    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (uvRepo != null) uvRepo.stop(); // detach listener to avoid leaks
        if (timer != null) {
            timer.cancel();
        }
    }

    private void initializeViews(View view) {
        welcomeText = view.findViewById(R.id.welcomeText);
        nameText = view.findViewById(R.id.nameText);
        uvIndexValue = view.findViewById(R.id.uvIndexValue);
        riskLevel = view.findViewById(R.id.riskLevel);
        logoutBtn = view.findViewById(R.id.logout);
        sunscreenButton = view.findViewById(R.id.SunscreenButton);
        countdownTimer = view.findViewById(R.id.countdownTimer);
        recommendationsText = view.findViewById(R.id.recommendationsText);
        lastAppliedText = view.findViewById(R.id.lastAppliedText);
        levelText = view.findViewById(R.id.levelText);
        pointsText = view.findViewById(R.id.pointsText);
        infoBtn = view.findViewById(R.id.infopage);
        // Inflate the custom layout
//        View dialogView = LayoutInflater.from(getContext()).inflate(R.layout.dialog_info, null);
//        builder.setView(dialogView);
//
//        // Create the dialog
//        AlertDialog dialog = builder.create();
//
//        // Set OK button behavior
//        MaterialButton okButton = dialogView.findViewById(R.id.ok_button);
//
//        okButton.setOnClickListener(v -> {
//            dialog.dismiss();
//        });
//
//        // Show the dialog
//        dialog.show();
//
//        if (dialog.getWindow() != null) {
//            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
//        }
    }
    private void setupInfoButton() {
        infoBtn.setOnClickListener(v -> {
            showInfoDialog();
        });
    }
    private void showInfoDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(getContext());

        // Inflate the custom layout
        View dialogView = LayoutInflater.from(getContext()).inflate(R.layout.dialog_info, null);
        builder.setView(dialogView);

        // Create the dialog
        AlertDialog dialog = builder.create();

        // Set OK button behavior
        MaterialButton okButton = dialogView.findViewById(R.id.ok_button);

        okButton.setOnClickListener(v -> {
            dialog.dismiss();
        });

        // Show the dialog
        dialog.show();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
    }
    private void setupFirebase() {
        try {
            db = FirebaseFirestore.getInstance();
            mAuth = FirebaseAuth.getInstance();

            // Check if user is logged in
            FirebaseUser currentUser = mAuth.getCurrentUser();
            if (currentUser == null) {
                Log.e("FirebaseDebug", "No user logged in");
                // Handle the case where no user is logged in
                return;
            }

            String currentUserId = currentUser.getUid();
            Log.d("FirebaseDebug", "Current user ID: " + currentUserId);

            userRef = FirebaseDatabase.getInstance().getReference().child("users").child(currentUserId);
            statsRef = FirebaseDatabase.getInstance().getReference().child("sunscreen_stats").child(currentUserId);
            countdownRef = FirebaseDatabase.getInstance().getReference().child("countdown_timers").child(currentUserId);

            Log.d("FirebaseDebug", "All Firebase references initialized successfully");
        } catch (Exception e) {
            Log.e("FirebaseDebug", "Error setting up Firebase: " + e.getMessage());
            e.printStackTrace();
        }
    }


    private void setupSunscreenButton() {
        sunscreenButton.setOnClickListener(v -> {
            checkAndRecordSunscreenApplication();
        });
    }
    private void loadFrequencySetting() {
        try {
            FirebaseUser currentUser = mAuth.getCurrentUser();
            if (currentUser == null) {
                Log.e("HomeFragment", "User is null in loadFrequencySetting");
                return;
            }

            String userId = currentUser.getUid();

            db.collection("users").document(userId).collection("user_preferences")
                    .document("sunscreen_settings")
                    .get()
                    .addOnSuccessListener(documentSnapshot -> {
                        if (documentSnapshot.exists()) {
                            // Load both hour and minute frequencies
                            if (documentSnapshot.contains("sunscreenFrequencyHours")) {
                                currentFrequencyHours = documentSnapshot.getLong("sunscreenFrequencyHours").intValue();
                            } else {
                                currentFrequencyHours = 2; // Default fallback
                            }

                            if (documentSnapshot.contains("sunscreenFrequencyMinutes")) {
                                currentFrequencyMinutes = documentSnapshot.getLong("sunscreenFrequencyMinutes").intValue();
                            } else {
                                currentFrequencyMinutes = 0; // Default fallback
                            }

                            Log.d("FrequencyDebug", "Loaded frequency: " + currentFrequencyHours + " hours, " + currentFrequencyMinutes + " minutes");

                            // Update button state with new frequency
                            updateButtonState();
                        } else {
                            // Use default frequency
                            currentFrequencyHours = 2;
                            currentFrequencyMinutes = 0;
                            Log.d("FrequencyDebug", "Using default frequency: " + currentFrequencyHours + " hours");
                        }
                    })
                    .addOnFailureListener(e -> {
                        Log.e("FrequencyDebug", "Error loading frequency: " + e.getMessage());
                        currentFrequencyHours = 2; // Default fallback
                        currentFrequencyMinutes = 0;
                    });
        } catch (Exception e) {
            Log.e("HomeFragment", "Error in loadFrequencySetting: " + e.getMessage());
        }
    }

    private void checkAndRecordSunscreenApplication() {
        String currentUserId = mAuth.getCurrentUser().getUid();
        String todayDate = getCurrentDate();


        statsRef.child(todayDate).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot dataSnapshot) {

                if (dataSnapshot.exists()) {
                    Long lastApplicationTime = dataSnapshot.child("lastApplicationTime").getValue(Long.class);
                    Integer applicationCount = dataSnapshot.child("applicationCount").getValue(Integer.class);

                    Log.d("SunscreenDebug", "Last application time: " + lastApplicationTime);
                    Log.d("SunscreenDebug", "Application count: " + applicationCount);
                    Log.d("FrequencyDebug", "Current frequency: " + getFrequencyDisplayText());

                    if (lastApplicationTime != null) {
                        long currentTime = System.currentTimeMillis();
                        long timeDiff = currentTime - lastApplicationTime;
                        long frequencyInMillis = getTotalFrequencyInMillis();

                        Log.d("SunscreenDebug", "Time difference: " + timeDiff + " ms");
                        Log.d("SunscreenDebug", "2 hours in ms: " + frequencyInMillis + " ms");

                        if (timeDiff < frequencyInMillis) {
                            long remainingTime = frequencyInMillis - timeDiff;
                            startCountdownTimer(remainingTime);
                            Toast.makeText(getContext(),
                                    "Please wait " + getFrequencyDisplayText() + " between applications",
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                    }

                    // Update existing record
                    updateSunscreenRecord(todayDate, (applicationCount != null ? applicationCount : 0) + 1);
                    updateTotalApplicationsAndLevel();
                } else {
                    // Create new record for today
                    Log.d("SunscreenDebug", "Creating new record for today");
                    createNewSunscreenRecord(todayDate);
                    updateTotalApplicationsAndLevel();
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError databaseError) {
                Log.e("SunscreenDebug", "Database error: " + databaseError.getMessage());
                Log.e("SunscreenDebug", "Database error details: " + databaseError.getDetails());
                Toast.makeText(getContext(), "Error checking sunscreen data: " + databaseError.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }
    private long getTotalFrequencyInMillis() {
        long hoursInMillis = currentFrequencyHours * 60 * 60 * 1000L;
        long minutesInMillis = currentFrequencyMinutes * 60 * 1000L;
        return hoursInMillis + minutesInMillis;
    }

    private String getFrequencyDisplayText() {
        if (currentFrequencyMinutes > 0 && currentFrequencyHours > 0) {
            return currentFrequencyHours + " hour(s) " + currentFrequencyMinutes + " minute(s)";
        } else if (currentFrequencyMinutes > 0) {
            return currentFrequencyMinutes + " minute(s)";
        } else if (currentFrequencyHours > 0) {
            return currentFrequencyHours + " hour(s)";
        }else{
            return "2 hour(s)";
        }
    }
    private void checkForActiveCountdown() {
        // Add null check for countdownRef
        if (countdownRef == null) {
            Log.e("CountdownDebug", "countdownRef is null, cannot check for active countdown");
            enableSunscreenButton();
            return;
        }

        countdownRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                if (dataSnapshot.exists()) {
                    Long endTime = dataSnapshot.child("endTime").getValue(Long.class);
                    Long remainingTime = dataSnapshot.child("remainingTime").getValue(Long.class);

                    if (endTime != null && remainingTime != null) {
                        long currentTime = System.currentTimeMillis();

                        if (currentTime < endTime) {
                            // Countdown is still active
                            long actualRemainingTime = endTime - currentTime;
                            startCountdownTimer(actualRemainingTime);
                            Log.d("CountdownDebug", "Restored countdown: " + actualRemainingTime + "ms remaining");
                        } else {
                            // Countdown has expired, clean up
                            clearCountdownState();
                            enableSunscreenButton();
                        }
                    }
                } else {
                    // No active countdown
                    enableSunscreenButton();
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError databaseError) {
                Log.e("CountdownDebug", "Error checking countdown: " + databaseError.getMessage());
                enableSunscreenButton();
            }
        });
    }
    private void updateSunscreenRecord(String date, int newCount) {
        Map<String, Object> updateData = new HashMap<>();
        updateData.put("lastApplicationTime", System.currentTimeMillis());
        updateData.put("applicationCount", newCount);

        statsRef.child(date).updateChildren(updateData)
                .addOnSuccessListener(aVoid -> {
                   Log.d("Sunscreen Record", "Sunscreen application recorded! (Total today: " + newCount );
                    recordApplicationEvent(date);
                    startCountdownTimer(getTotalFrequencyInMillis());
                    loadLastApplicationTime();

                })
                .addOnFailureListener(e -> {
                    Toast.makeText(getContext(), "Failed to record application", Toast.LENGTH_SHORT).show();
                });
    }

    private void createNewSunscreenRecord(String date) {
        Map<String, Object> recordData = new HashMap<>();
        recordData.put("lastApplicationTime", System.currentTimeMillis());
        recordData.put("applicationCount", 1);
        recordData.put("date", date);

        statsRef.child(date).setValue(recordData)
                .addOnSuccessListener(aVoid -> {
                    recordApplicationEvent(date);
                    Toast.makeText(getContext(), "Sunscreen application recorded!", Toast.LENGTH_SHORT).show();
                    // Start the 3-hour countdown
                    startCountdownTimer(getTotalFrequencyInMillis());
                    loadLastApplicationTime();

                })
                .addOnFailureListener(e -> {
                    Toast.makeText(getContext(), "Failed to record application", Toast.LENGTH_SHORT).show();
                });
    }
    private void startCountdownTimer(long durationInMillis) {
        // Cancel existing timer if running
        if (timer != null) {
            timer.cancel();
        }

        // Disable button and show countdown
        sunscreenButton.setEnabled(false);
        sunscreenButton.setAlpha(0.5f);
        countdownTimer.setVisibility(View.VISIBLE);
        isTimerRunning = true;
        timeRemaining = durationInMillis;

        timer = new CountDownTimer(durationInMillis, 1000) {
            public void onTick(long millisUntilFinished) {
                timeRemaining = millisUntilFinished;
                updateCountdownText(millisUntilFinished);
                if (millisUntilFinished % 30000 == 0) {
                    saveCountdownState();
                }
            }

            public void onFinish() {
                if (!isAdded()) return;
                // Enable button and hide countdown
                sunscreenButton.setEnabled(true);
                sunscreenButton.setAlpha(1.0f);
                countdownTimer.setVisibility(View.GONE);
                sunscreenButton.setText("I applied sunscreen");
                isTimerRunning = false;
                timeRemaining = 0;
                clearCountdownState();
            }
        }.start();
    }
    private void enableSunscreenButton() {
        if (getActivity() != null) {
            getActivity().runOnUiThread(() -> {
                sunscreenButton.setEnabled(true);
                sunscreenButton.setAlpha(1.0f);
                countdownTimer.setVisibility(View.GONE);
                sunscreenButton.setText("I applied sunscreen");
            });
        }
    }
    private void saveCountdownState() {
        if (countdownRef == null) {
            Log.e("CountdownDebug", "countdownRef is null, cannot save state");
            return;
        }

        if (isTimerRunning && timeRemaining > 0) {
            long endTime = System.currentTimeMillis() + timeRemaining;

            Map<String, Object> countdownData = new HashMap<>();
            countdownData.put("endTime", endTime);
            countdownData.put("remainingTime", timeRemaining);
            countdownData.put("lastUpdated", System.currentTimeMillis());

            countdownRef.setValue(countdownData)
                    .addOnSuccessListener(aVoid -> {
                        Log.d("CountdownDebug", "Countdown state saved");
                    })
                    .addOnFailureListener(e -> {
                        Log.e("CountdownDebug", "Failed to save countdown state: " + e.getMessage());
                    });
        }
    }

    private void clearCountdownState() {
        if (countdownRef == null) {
            Log.e("CountdownDebug", "countdownRef is null, cannot clear state");
            return;
        }

        countdownRef.removeValue()
                .addOnSuccessListener(aVoid -> {
                    Log.d("CountdownDebug", "Countdown state cleared");
                })
                .addOnFailureListener(e -> {
                    Log.e("CountdownDebug", "Failed to clear countdown state: " + e.getMessage());
                });
    }
    private void updateCountdownText(long millisUntilFinished) {
        long hours = millisUntilFinished / (60 * 60 * 1000);
        long minutes = (millisUntilFinished % (60 * 60 * 1000)) / (60 * 1000);
        long seconds = (millisUntilFinished % (60 * 1000)) / 1000;

        String timeText = String.format(Locale.getDefault(),
                "Next application in: %02d:%02d:%02d", hours, minutes, seconds);
        countdownTimer.setText(timeText);

        // Update button text to show it's disabled
        sunscreenButton.setText(String.format("Apply again in %s", getFrequencyDisplayText()));
    }

    private void updateButtonState() {

        try {
            FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
            if (currentUser == null) {
                Log.e("HomeFragment", "User is null in HomeFragment");
                return;
            }
            String todayDate = getCurrentDate();

            statsRef.child(todayDate).child("lastApplicationTime").addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                    if (dataSnapshot.exists() && !isTimerRunning) {
                        Long lastApplicationTime = dataSnapshot.getValue(Long.class);
                        if (lastApplicationTime != null) {
                            long currentTime = System.currentTimeMillis();
                            long timeDiff = currentTime - lastApplicationTime;
                            long frequencyInMillis = getTotalFrequencyInMillis();

                            if (timeDiff < frequencyInMillis) {
                                // Start countdown with remaining time
                                long remainingTime = frequencyInMillis - timeDiff;
                                startCountdownTimer(remainingTime);
                            } else {
                                // Timer expired, enable button
                                sunscreenButton.setEnabled(true);
                                sunscreenButton.setAlpha(1.0f);
                                countdownTimer.setVisibility(View.GONE);
                                sunscreenButton.setText("I applied sunscreen");
                            }
                        }
                    } else if (!isTimerRunning) {
                        // No application today, button is enabled
                        sunscreenButton.setEnabled(true);
                        sunscreenButton.setAlpha(1.0f);
                        countdownTimer.setVisibility(View.GONE);
                        sunscreenButton.setText("I applied sunscreen");
                    }
                }

                @Override
                public void onCancelled(@NonNull DatabaseError databaseError) {
                    if (!isTimerRunning) {
                        sunscreenButton.setEnabled(true);
                        sunscreenButton.setAlpha(1.0f);
                        countdownTimer.setVisibility(View.GONE);
                        sunscreenButton.setText("I applied sunscreen");
                    }
                }
            });
        } catch (Exception e) {
            Log.e("HomeFragment", "error in updateButtonState");
        }
    }

    private String getCurrentDate() {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        return sdf.format(new Date());
    }

    private void loadUserData() {
        userRef.addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                if (dataSnapshot.exists()) {
                    // Get user data
                    String name = dataSnapshot.child("name").getValue(String.class);
                    Double uvIndex = dataSnapshot.child("uvIndex").getValue(Double.class);
                    String location = dataSnapshot.child("location").getValue(String.class);

                    // Update UI
                    updateUI(name, uvIndex, location);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError databaseError) {
                // Handle errors
                welcomeText.setText("Error loading data");
            }
        });

    }

    private void updateUI(String name, Double uvIndex, String location) {
        if (name != null) {
            nameText.setText(name);
        }

        if (uvIndex != null) {
            uvIndexValue.setText(String.format("%.1f", uvIndex));
            updateRiskLevel(uvIndex);
        }

    }

    private void updateRiskLevel(double uvIndex) {
        //Recommendation Strings
        String extremeRec= "Avoid being outside! Use SPF 50+ sunscreen Seek shade, wear protective clothing, a hat, and use SPF 50+ sunscreen!";
        String veryHighRec = " Take extra precautions. Apply SPF 50+! Seek shade and wear protective clothing.";
        String highRec = "Protection against sun damage is needed. Apply SPF 50+ sunscreen Wear protective clothing, a hat, and sunglasses.";
        String moderateRec = "Protection is needed. If you are outside, seek shade and wear protective clothing.";
        String lowRec = "No protection needed! You can safely enjoy the outdoors :)";

        if (uvIndex >= 11.0) {
            riskLevel.setText("Risk: EXTREME!");
            riskLevel.setTextColor(getResources().getColor(android.R.color.holo_purple));
            recommendationsText.setText(extremeRec);
            recommendationsText.setVisibility(View.VISIBLE);
        } else if (uvIndex >= 8.0 && uvIndex <=10.0) {
            riskLevel.setText("Risk: VERY HIGH");
            riskLevel.setTextColor(getResources().getColor(android.R.color.holo_red_dark));
            recommendationsText.setText(veryHighRec);
            recommendationsText.setVisibility(View.VISIBLE);
        } else if (uvIndex >= 6 && uvIndex <= 7) {
            riskLevel.setText("Risk: HIGH ");
            riskLevel.setTextColor(getResources().getColor(android.R.color.holo_orange_dark));
            recommendationsText.setText(highRec);
            recommendationsText.setVisibility(View.VISIBLE);
        } else if (uvIndex >= 3 && uvIndex <= 5){
            riskLevel.setText("Risk: MODERATE ");
            riskLevel.setTextColor(getResources().getColor(android.R.color.holo_orange_light));
            recommendationsText.setText(moderateRec);
            recommendationsText.setVisibility(View.VISIBLE);
        }else {
            riskLevel.setText("Risk: LOW");
            riskLevel.setTextColor(getResources().getColor(android.R.color.holo_green_dark));
            recommendationsText.setText(lowRec);
            recommendationsText.setVisibility(View.VISIBLE);
        }
    }

        private void loadDisplayName(){
            FirebaseUser currentUser = mAuth.getCurrentUser();
            if(currentUser!=null){
                String userId = currentUser.getUid();

                //Fetch user document from Firestore
                db.collection("users").document(userId)
                .get()
                        .addOnCompleteListener(task -> {
                            if(task.isSuccessful() && task.getResult()!=null){
                                DocumentSnapshot document = task.getResult();
                                if(document.exists()){
                                    //Get display and username from the document
                                    String displayName= document.getString("displayName");
                                    String username = document.getString("username");

                                    if (!isAdded()) return;

                                    if(displayName!=null){
                                        nameText.setText(displayName);
                                    } else {
                                        nameText.setText(username);
                                    }
                                } else {
                                    nameText.setText("");
                                }
                            }
                            });
                        }
            }

    private void loadLastApplicationTime() {
        String currentUserId = mAuth.getCurrentUser().getUid();
        String todayDate = getCurrentDate();

        statsRef.child(todayDate).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (snapshot.exists() && snapshot.hasChild("lastApplicationTime")) {
                    Long lastTime = snapshot.child("lastApplicationTime").getValue(Long.class);
                    if (lastTime != null) {
                        String formattedTime = formatTimestampToTime(lastTime);
                        lastAppliedText.setText("Last applied at: " + formattedTime);
                    } else {
                        lastAppliedText.setText("Last applied: Not yet");
                    }
                } else {
                    lastAppliedText.setText("Last applied: Not yet");
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                lastAppliedText.setText("Error loading last application");
            }
        });
    }


    private String formatTimestampToTime(long timestamp) {
        SimpleDateFormat sdf = new SimpleDateFormat("hh:mm a", Locale.getDefault());
        return sdf.format(new Date(timestamp));
    }

    //For notifs
//    private void triggerNotificationCheck(double uvValue) {
//        Log.d("HomeFragment", "UV received: " + uvValue + " - Storing for notifications");
//
//        // Store in SharedPreferences for workers
//        SharedPreferences prefs = requireContext().getSharedPreferences("UVData", Context.MODE_PRIVATE);
//        prefs.edit().putFloat("latestUV", (float) uvValue).apply();
//
//        // Trigger immediate notification check
//        OneTimeWorkRequest workRequest = new OneTimeWorkRequest.Builder(UvCheckWorker.class).build();
//        WorkManager.getInstance(requireContext()).enqueue(workRequest);
//
//        Log.d("HomeFragment", "Notification check triggered with UV: " + uvValue);
//    }
    private void recordApplicationEvent(String date) {
        // Create a new event under applications/
        DatabaseReference eventsRef =
                statsRef.child(date).child("applications").push();

        Map<String, Object> event = new HashMap<>();
        // Use server time to avoid phone clock issues
        event.put("time", com.google.firebase.database.ServerValue.TIMESTAMP);

        eventsRef.setValue(event)
                .addOnFailureListener(e ->
                        Log.e("SunscreenDebug", "Failed to record event: " + e.getMessage()));
    }

    private void updateTotalApplicationsAndLevel() {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) return;

        DatabaseReference userStatsRef = FirebaseDatabase.getInstance()
                .getReference("users")
                .child(currentUser.getUid())
                .child("totalApplications");

        userStatsRef.runTransaction(new Transaction.Handler() {
            @NonNull
            @Override
            public Transaction.Result doTransaction(@NonNull MutableData currentData) {

                Long currentValue = currentData.getValue(Long.class);
                if (currentValue == null) currentValue = 0L;

                currentValue++;   // increment
                currentData.setValue(currentValue);

                return Transaction.success(currentData);
            }

            @Override
            public void onComplete(DatabaseError error, boolean committed, DataSnapshot currentData) {
                if (committed && currentData != null) {
                    Long updatedLong = currentData.getValue(Long.class);
                    if (updatedLong != null) {
                        int updated = updatedLong.intValue();   // convert
                        if (updated % 10 == 0 && updated != 0) {
                            if (isAdded()) {
                                Toast.makeText(
                                        getContext(),
                                        "🎉 Congratulations! You've reached Level " + ((updated / 10) + 1) + "!",
                                        Toast.LENGTH_LONG
                                ).show();
                            }
                        }
                        updateLevelAndPoints(updated);
                        Log.d("PointsDebug", "Points updated: " + updated);
                    }
                }else if (error != null) {
                    Log.e("PointsDebug", "Transaction failed: " + error.getMessage());
                }
            }
        });
    }

    private void loadUserLevel() {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) return;

        DatabaseReference ref = FirebaseDatabase.getInstance()
                .getReference("users")
                .child(currentUser.getUid())
                .child("totalApplications");

        ref.addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Long totalLong = snapshot.getValue(Long.class);
                if (totalLong == null) totalLong = 0L;

                int total = totalLong.intValue();   // convert Long → int

                updateLevelAndPoints(total);
                Log.d("PointsDebug", "Loaded points: " + total);

            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }


    private void updateLevelAndPoints(int totalApplications) {
        if (!isAdded()) return;

        // ✔ Level increases every 10 clicks
        int level = (totalApplications / 10) + 1;

        // ✔ Points NEVER reset — total points = totalApplications
        int points = totalApplications;

        levelText.setText(" Level " + level);
        pointsText.setText(" Points: " + points);

        // ✔ Only show toast when crossing multiples of 10
    }

    private void restartTimerWithNewFrequency(){
        if(timer!=null){
            timer.cancel();
        }
        updateButtonState();
    }


    }

