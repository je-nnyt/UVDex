package com.example.uvdex;

import android.content.Intent;
import android.os.Bundle;
import androidx.core.content.ContextCompat;


import androidx.fragment.app.Fragment;
import android.os.Looper;
import java.util.Calendar;
import android.os.Handler;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
//import com.google.firebase.database.*;

public class HomeFragment extends Fragment {

    private TextView lastAppliedTextView;

    private TextView welcomeText, nameText, uvIndexValue, riskLevel, sunscreenReminder;
    private Button logoutBtn;
    private FirebaseAuth mAuth;

    private FirebaseFirestore db;
    private DatabaseReference userRef;

    private UvRepository uvRepo;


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
//f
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

        loadLastAppliedTime();

        scheduleMidnightReset();

        return view;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (uvRepo != null) uvRepo.stop(); // detach listener to avoid leaks
    }

    private void initializeViews(View view) {
        welcomeText = view.findViewById(R.id.welcomeText);
        nameText = view.findViewById(R.id.nameText);
        uvIndexValue = view.findViewById(R.id.uvIndexValue);
        riskLevel = view.findViewById(R.id.riskLevel);
        sunscreenReminder = view.findViewById(R.id.sunscreenReminder);
        logoutBtn = view.findViewById(R.id.logout);
        lastAppliedTextView = view.findViewById(R.id.lastAppliedTextView);

    }

    private void setupFirebase() {
        db = FirebaseFirestore.getInstance();
        mAuth = FirebaseAuth.getInstance();
        String currentUserId = mAuth.getCurrentUser().getUid();
        userRef = FirebaseDatabase.getInstance().getReference().child("users").child(currentUserId);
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
    private void loadLastAppliedTime() {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) return;

        String userId = currentUser.getUid();

        db.collection("users").document(userId)
                .get()
                .addOnSuccessListener(document -> {
                    if (document.exists()) {
                        String lastAppliedTime = document.getString("lastAppliedTime");

                        if (lastAppliedTime != null && !lastAppliedTime.isEmpty()) {
                            lastAppliedTextView.setText("Last applied: " + lastAppliedTime);
                        } else {
                            lastAppliedTextView.setText("Last applied: Not yet");
                        }
                    } else {
                        lastAppliedTextView.setText("Last applied: Not yet");
                    }
                })
                .addOnFailureListener(e ->
                        lastAppliedTextView.setText("Failed to load time")
                );
    }
    private void scheduleMidnightReset() {
        Calendar calendar = Calendar.getInstance();
        calendar.add(Calendar.DAY_OF_YEAR, 1);
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);

        long millisUntilMidnight = calendar.getTimeInMillis() - System.currentTimeMillis();

        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            lastAppliedTextView.setText("Last applied: Not yet");

            FirebaseUser user = mAuth.getCurrentUser();
            if (user != null) {
                db.collection("users").document(user.getUid())
                        .update("lastAppliedTime", null);
            }
        }, millisUntilMidnight);
    }

}
