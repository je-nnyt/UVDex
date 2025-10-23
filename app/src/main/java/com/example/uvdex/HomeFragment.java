package com.example.uvdex;

import android.content.Intent;
import android.os.Bundle;

import androidx.fragment.app.Fragment;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
//import com.google.firebase.database.*;

public class HomeFragment extends Fragment {

    private TextView welcomeText, nameText, uvIndexValue, riskLevel, sunscreenReminder;
    private Button logoutBtn;
    private FirebaseAuth mAuth;
    private DatabaseReference userRef;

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

        return view;
    }

    private void initializeViews(View view) {
        welcomeText = view.findViewById(R.id.welcomeText);
        nameText = view.findViewById(R.id.nameText);
        uvIndexValue = view.findViewById(R.id.uvIndexValue);
        riskLevel = view.findViewById(R.id.riskLevel);
        sunscreenReminder = view.findViewById(R.id.sunscreenReminder);
        logoutBtn = view.findViewById(R.id.logout);

    }

    private void setupFirebase() {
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
}