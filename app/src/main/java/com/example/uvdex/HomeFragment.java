package com.example.uvdex;

import android.content.Intent;
import android.os.Bundle;
import androidx.core.content.ContextCompat;


import androidx.fragment.app.Fragment;

import android.os.CountDownTimer;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;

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

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
//import com.google.firebase.database.*;

public class HomeFragment extends Fragment {

    private TextView welcomeText, nameText, uvIndexValue, riskLevel, sunscreenReminder, countdownTimer;
    private MaterialButton sunscreenButton;
    private Button logoutBtn;
    private FirebaseAuth mAuth;

    private FirebaseFirestore db;
    private DatabaseReference userRef;
    private DatabaseReference statsRef;

    private UvRepository uvRepo;

    private CountDownTimer timer;
    private long timeRemaining = 0;
    private boolean isTimerRunning = false;

    public HomeFragment() {
        // Required empty public constructor
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        // Inflate the layout for this fragment
        View view = inflater.inflate(R.layout.fragment_home, container, false);

        initializeViews(view);
        setupFirebase();
        loadUserData();
        setupSunscreenButton();
        uvRepo = new UvRepository();
        uvRepo.start(new UvRepository.UvCallback() {
            @Override
            public void onValue(Double uvi) {
                if (uvi == null) {
                    uvIndexValue.setText("--");
                    sunscreenReminder.setVisibility(View.GONE);
                    riskLevel.setText("Risk: —");
                    return;
                }
                uvIndexValue.setText(String.format(java.util.Locale.US, "%.1f", uvi));
                updateRiskLevel(uvi);
            }
            @Override
            public void onError(@NonNull DatabaseError e) {
                uvIndexValue.setText("Error");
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

        return view;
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
        sunscreenReminder = view.findViewById(R.id.sunscreenReminder);
        logoutBtn = view.findViewById(R.id.logout);
        sunscreenButton = view.findViewById(R.id.SunscreenButton);
        countdownTimer = view.findViewById(R.id.countdownTimer);

    }

    private void setupFirebase() {
        db = FirebaseFirestore.getInstance();
        mAuth = FirebaseAuth.getInstance();
        String currentUserId = mAuth.getCurrentUser().getUid();
        userRef = FirebaseDatabase.getInstance().getReference().child("users").child(currentUserId);
        statsRef = FirebaseDatabase.getInstance().getReference().child("sunscreen_stats").child(currentUserId);
    }


    private void setupSunscreenButton() {
        sunscreenButton.setOnClickListener(v -> {
            checkAndRecordSunscreenApplication();
        });
    }

    private void checkAndRecordSunscreenApplication() {
        String currentUserId = mAuth.getCurrentUser().getUid();
        String todayDate = getCurrentDate();

        // Add debug logging
        Log.d("SunscreenDebug", "User ID: " + currentUserId);
        Log.d("SunscreenDebug", "Today's date: " + todayDate);

        statsRef.child(todayDate).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                Log.d("SunscreenDebug", "DataSnapshot exists: " + dataSnapshot.exists());

                if (dataSnapshot.exists()) {
                    Long lastApplicationTime = dataSnapshot.child("lastApplicationTime").getValue(Long.class);
                    Integer applicationCount = dataSnapshot.child("applicationCount").getValue(Integer.class);

                    Log.d("SunscreenDebug", "Last application time: " + lastApplicationTime);
                    Log.d("SunscreenDebug", "Application count: " + applicationCount);

                    if (lastApplicationTime != null) {
                        long currentTime = System.currentTimeMillis();
                        long timeDiff = currentTime - lastApplicationTime;
                        long threeHoursInMillis = 3 * 60 * 60 * 1000;

                        Log.d("SunscreenDebug", "Time difference: " + timeDiff + " ms");
                        Log.d("SunscreenDebug", "3 hours in ms: " + threeHoursInMillis + " ms");

                        if (timeDiff < threeHoursInMillis) {
                            long remainingTime = threeHoursInMillis - timeDiff;
                            startCountdownTimer(remainingTime);
                            Toast.makeText(getContext(),
                                    "Please wait until the timer expires to apply again",
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                    }

                    // Update existing record
                    updateSunscreenRecord(todayDate, (applicationCount != null ? applicationCount : 0) + 1);
                } else {
                    // Create new record for today
                    Log.d("SunscreenDebug", "Creating new record for today");
                    createNewSunscreenRecord(todayDate);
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

    private void updateSunscreenRecord(String date, int newCount) {
        Map<String, Object> updateData = new HashMap<>();
        updateData.put("lastApplicationTime", System.currentTimeMillis());
        updateData.put("applicationCount", newCount);

        statsRef.child(date).updateChildren(updateData)
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(getContext(), "Sunscreen application recorded! (Total today: " + newCount + ")", Toast.LENGTH_SHORT).show();
                    // Start the 3-hour countdown
                    startCountdownTimer(3 * 60 * 60 * 1000);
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
                    Toast.makeText(getContext(), "Sunscreen application recorded!", Toast.LENGTH_SHORT).show();
                    // Start the 3-hour countdown
                    startCountdownTimer(3 * 60 * 60 * 1000);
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

        timer = new CountDownTimer(durationInMillis, 1000) {
            public void onTick(long millisUntilFinished) {
                timeRemaining = millisUntilFinished;
                updateCountdownText(millisUntilFinished);
            }

            public void onFinish() {
                // Enable button and hide countdown
                sunscreenButton.setEnabled(true);
                sunscreenButton.setAlpha(1.0f);
                countdownTimer.setVisibility(View.GONE);
                sunscreenButton.setText("I applied sunscreen");
                isTimerRunning = false;
            }
        }.start();
    }

    private void updateCountdownText(long millisUntilFinished) {
        long hours = millisUntilFinished / (60 * 60 * 1000);
        long minutes = (millisUntilFinished % (60 * 60 * 1000)) / (60 * 1000);
        long seconds = (millisUntilFinished % (60 * 1000)) / 1000;

        String timeText = String.format(Locale.getDefault(),
                "Next application in: %02d:%02d:%02d", hours, minutes, seconds);
        countdownTimer.setText(timeText);

        // Update button text to show it's disabled
        sunscreenButton.setText("Application recorded");
    }

    private void updateButtonState() {
        String currentUserId = mAuth.getCurrentUser().getUid();
        String todayDate = getCurrentDate();

        statsRef.child(todayDate).child("lastApplicationTime").addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                if (dataSnapshot.exists() && !isTimerRunning) {
                    Long lastApplicationTime = dataSnapshot.getValue(Long.class);
                    if (lastApplicationTime != null) {
                        long currentTime = System.currentTimeMillis();
                        long timeDiff = currentTime - lastApplicationTime;
                        long threeHoursInMillis = 3 * 60 * 60 * 1000;

                        if (timeDiff < threeHoursInMillis) {
                            // Start countdown with remaining time
                            long remainingTime = threeHoursInMillis - timeDiff;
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
        if (uvIndex >= 8.0) {
            riskLevel.setText("Risk: HIGH!");
            riskLevel.setTextColor(getResources().getColor(android.R.color.holo_red_dark));
            sunscreenReminder.setVisibility(View.VISIBLE);
        } else if (uvIndex >= 6.0) {
            riskLevel.setText("Risk: MODERATE");
            riskLevel.setTextColor(getResources().getColor(android.R.color.holo_orange_dark));
            sunscreenReminder.setVisibility(View.VISIBLE);
        } else if (uvIndex >= 3.0) {
            riskLevel.setText("Risk: LOW");
            riskLevel.setTextColor(getResources().getColor(android.R.color.holo_green_dark));
            sunscreenReminder.setVisibility(View.VISIBLE);
        } else {
            riskLevel.setText("Risk: MINIMAL");
            riskLevel.setTextColor(getResources().getColor(android.R.color.darker_gray));
            sunscreenReminder.setVisibility(View.GONE);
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
    }
