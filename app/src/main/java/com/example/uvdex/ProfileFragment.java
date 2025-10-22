package com.example.uvdex;

import android.os.Bundle;

import androidx.fragment.app.Fragment;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.HashMap;
import java.util.Map;

public class ProfileFragment extends Fragment {

    private EditText usernameEditText, displayNameEditText;
    private TextView emailTextView;
    private Button saveButton;
    private ProgressBar progressBar;

//    private FirebaseAuth mAuth;
//    private FirebaseFirestore db;
    private String currentUserId;

    public ProfileFragment() {
        // Required empty public constructor
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_profile, container, false);

        // Initialize Firebase
//        mAuth = FirebaseAuth.getInstance();
//        db = FirebaseFirestore.getInstance();
//
//        // Initialize views
//        initViews(view);
//        setupClickListeners();
//        loadUserData();

        return view;
    }

//    private void initViews(View view) {
//        usernameEditText = view.findViewById(R.id.usernameEditText);
//        displayNameEditText = view.findViewById(R.id.displayNameEditText);
//        emailTextView = view.findViewById(R.id.emailTextView);
//        saveButton = view.findViewById(R.id.saveButton);
//        progressBar = view.findViewById(R.id.progressBar);
//    }
//
//    private void setupClickListeners() {
//        saveButton.setOnClickListener(v -> updateProfile());
//    }

//    private void loadUserData() {
//        FirebaseUser currentUser = mAuth.getCurrentUser();
//
//        if (currentUser != null) {
//            currentUserId = currentUser.getUid();
//            emailTextView.setText(currentUser.getEmail());
//
//            db.collection("users").document(currentUserId)
//                    .get()
//                    .addOnCompleteListener(task -> {
//                        if (task.isSuccessful() && task.getResult() != null) {
//                            DocumentSnapshot document = task.getResult();
//                            if (document.exists()) {
//                                String username = document.getString("username");
//                                String displayName = document.getString("displayName");
//
//                                usernameEditText.setText(username != null ? username : "");
//                                displayNameEditText.setText(displayName != null ? displayName : "");
//                            }
//                        } else {
//                            // If no document exists, create one with default values
//                            createUserDocument();
//                        }
//                    });
//        } else {
//            // User not logged in, handle accordingly
//            Toast.makeText(getContext(), "Please log in", Toast.LENGTH_SHORT).show();
//        }
//    }
//
//    private void updateProfile() {
//        String username = usernameEditText.getText().toString().trim();
//        String displayName = displayNameEditText.getText().toString().trim();
//
//        if (username.isEmpty()) {
//            usernameEditText.setError("Username is required");
//            return;
//        }
//
//        showProgress(true);
//
//        // Update user document in Firestore
//        Map<String, Object> userData = new HashMap<>();
//        userData.put("username", username);
//        userData.put("displayName", displayName);
//        userData.put("updatedAt", FieldValue.serverTimestamp());
//
//        db.collection("users").document(currentUserId)
//                .set(userData, SetOptions.merge())
//                .addOnCompleteListener(task -> {
//                    showProgress(false);
//
//                    if (task.isSuccessful()) {
//                        Toast.makeText(getContext(), "Profile updated successfully", Toast.LENGTH_SHORT).show();
//                    } else {
//                        Toast.makeText(getContext(), "Failed to update profile", Toast.LENGTH_SHORT).show();
//                    }
//                });
//    }
//
//    private void createUserDocument() {
//        FirebaseUser currentUser = mAuth.getCurrentUser();
//        if (currentUser != null) {
//            Map<String, Object> userData = new HashMap<>();
//            userData.put("email", currentUser.getEmail());
//            userData.put("username", "");
//            userData.put("displayName", "");
//            userData.put("createdAt", FieldValue.serverTimestamp());
//
//            db.collection("users").document(currentUserId)
//                    .set(userData)
//                    .addOnSuccessListener(aVoid -> {
//                        // Document created successfully
//                    })
//                    .addOnFailureListener(e -> {
//                        Toast.makeText(getContext(), "Error creating user profile", Toast.LENGTH_SHORT).show();
//                    });
//        }
//    }
//
//    private void showProgress(boolean show) {
//        progressBar.setVisibility(show ? View.VISIBLE : View.GONE);
//        saveButton.setEnabled(!show);
//    }
}