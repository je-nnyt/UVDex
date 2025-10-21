package com.example.uvdex;

import android.os.Bundle;
import android.os.Handler;
import android.text.TextUtils;
import android.util.Patterns;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;


import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SignUpActivity extends AppCompatActivity {
    private FirebaseAuth mAuth;
    private FirebaseFirestore db;
    TextView loginTxtView;
    EditText usernameEditText;
    EditText emailEditText;
    EditText passwordEditText;
    Button saveBtn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
       // FirebaseFirestore db;

        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_signup);

//        mAuth = FirebaseAuth.getInstance();
//        db = FirebaseFirestore.getInstance();
//
        initializeViews();
        setupClickListeners();

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.SignUp), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        //Initialize firebase intances
        mAuth =FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        usernameEditText=findViewById(R.id.usernameEditTxt);
        emailEditText=findViewById(R.id.emailEditTxt);
        passwordEditText=findViewById(R.id.passwordEditTxt);
        loginTxtView=findViewById(R.id.txtLogIn);
        saveBtn=findViewById(R.id.saveBtn);

        loginTxtView.setOnClickListener(view->{
            startActivity(new Intent(SignUpActivity.this,LogIn.class));
        });

        saveBtn.setOnClickListener(view -> {
            String username = usernameEditText.getText().toString();
            String email = emailEditText.getText().toString();
            String password = passwordEditText.getText().toString();
            // Validate input
            if(username.isEmpty() || email.isEmpty() || password.isEmpty()){
                Toast.makeText(SignUpActivity.this, "Please fill in all fields", Toast.LENGTH_SHORT).show();
                return;
            }

            if(password.length()<8){
                Toast.makeText(SignUpActivity.this, "Password must be at least 8 characters", Toast.LENGTH_SHORT).show();
                return;
            }

            if(!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()){
                Toast.makeText(SignUpActivity.this, "Invalid email address", Toast.LENGTH_SHORT).show();
                return;
            }

            saveBtn.setEnabled(false);

            //check if email exists
            mAuth.fetchSignInMethodsForEmail(email)
                    .addOnCompleteListener(task -> {
                        if (task.isSuccessful()) {
                            List<String> signInMethods = task.getResult().getSignInMethods();
                            if (signInMethods != null && !signInMethods.isEmpty()) {
                                Toast.makeText(SignUpActivity.this, "Email already exists", Toast.LENGTH_SHORT).show();
                                saveBtn.setEnabled(true);
                            } else {
                                registerUser(username, email, password);
                            }
                        } else {
                            Toast.makeText(SignUpActivity.this, "Failed to check email", Toast.LENGTH_SHORT).show();
                            saveBtn.setEnabled(true);
                        }
                    });
            });

}

    private void registerUser(String username, String email, String password) {
        mAuth.createUserWithEmailAndPassword(email, password)
                .addOnCompleteListener(this, task -> {
                    if(task.isSuccessful()){
                        //User created
                        FirebaseUser user = mAuth.getCurrentUser();
                        if(user!=null){
                            //store user data in firestore
                            if(user.isEmailVerified()){
                                saveUserProfile(user.getUid(),username,email);
                            }


                        }
                    } else {
                        //Registration failed
                        String errorMessage = "Registration failed";
                        if (task.getException() != null) {
                            errorMessage = task.getException().getMessage();
                            // Log the full error for debugging
                            Log.e("SIGNUP_ERROR", "Registration failed: ", task.getException());
                        }
                      //  Toast.makeText(SignUpActivity.this, "Registration failed", Toast.LENGTH_SHORT).show();
                    }
                }
                );
    }
    }
    private void initializeViews() {
        usernameEditText = findViewById(R.id.username);
        emailEditText = findViewById(R.id.email);
        passwordEditText = findViewById(R.id.password);
        signupButton = findViewById(R.id.signup_button);


    }
    private void setupClickListeners() {
        signupButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
              //  attemptSignUp();
            }
        });
    }
    private boolean validateInputs(String username, String email, String password) {
        // Validate username
        if (TextUtils.isEmpty(username)) {
            usernameEditText.setError("Username is required");
            usernameEditText.requestFocus();
            return false;
        }

        if (username.length() < 3) {
            usernameEditText.setError("Username must be at least 3 characters");
            usernameEditText.requestFocus();
            return false;
        }

        // Validate email
        if (TextUtils.isEmpty(email)) {
            emailEditText.setError("Email is required");
            emailEditText.requestFocus();
            return false;
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            emailEditText.setError("Please enter a valid email");
            emailEditText.requestFocus();
            return false;
        }

        // Validate password
        if (TextUtils.isEmpty(password)) {
            passwordEditText.setError("Password is required");
            passwordEditText.requestFocus();
            return false;
        }

        if (password.length() < 6) {
            passwordEditText.setError("Password must be at least 6 characters");
            passwordEditText.requestFocus();
            return false;
        }

        return true;
    }

//    private void saveUserToFirestore(FirebaseUser user, String username, String email) {
//        // Create user data map
//        Map<String, Object> userData = new HashMap<>();
//        userData.put("username", username);
//        userData.put("email", email);
//        userData.put("createdAt", com.google.firebase.Timestamp.now());
//        userData.put("userId", user.getUid());
//
//        // Save to Firestore
//        db.collection("users")
//                .document(user.getUid())
//                .set(userData)
//                .addOnSuccessListener(aVoid -> {
//                    Log.d(TAG, "User data saved to Firestore");
//
//                    // Send email verification
//                    sendEmailVerification(user);
//
//                    // Navigate to main activity or show success message
//                    navigateToMainActivity();
//                })
//                .addOnFailureListener(e -> {
//                    Log.w(TAG, "Error saving user data", e);
//                    Toast.makeText(SignUpActivity.this, "Error saving user data", Toast.LENGTH_SHORT).show();
//                    setLoadingState(false);
//                });
//    }

//    private void sendEmailVerification(FirebaseUser user) {
//        user.sendEmailVerification()
//                .addOnCompleteListener(task -> {
//                    if (task.isSuccessful()) {
//                        Log.d(TAG, "Email verification sent.");
//                        Toast.makeText(SignUpActivity.this,
//                                "Verification email sent to " + user.getEmail(), Toast.LENGTH_SHORT).show();
//                    }
//                });
//    }
//    private void attemptSignUp() {
//        // Get input values
//        String username = usernameEditText.getText().toString().trim();
//        String email = emailEditText.getText().toString().trim();
//        String password = passwordEditText.getText().toString().trim();
//
//        // Validate inputs
//        if (!validateInputs(username, email, password)) {
//            return;
//        }
//
//        // Show loading state
//        setLoadingState(true);
//
//        // Create user with Firebase Authentication
//        mAuth.createUserWithEmailAndPassword(email, password)
//                .addOnCompleteListener(this, task -> {
//                    if (task.isSuccessful()) {
//                        // Sign up success, update UI with the signed-in user's information
//                        Log.d(TAG, "createUserWithEmail:success");
//                        FirebaseUser user = mAuth.getCurrentUser();
//
//                        // Save additional user data to Firestore
//                        saveUserToFirestore(user, username, email);
//
//                    } else {
//                        // If sign up fails, display a message to the user.
//                        Log.w(TAG, "createUserWithEmail:failure", task.getException());
//                        Toast.makeText(SignUpActivity.this, "Authentication failed: " +
//                                task.getException().getMessage(), Toast.LENGTH_LONG).show();
//                        setLoadingState(false);
//                    }
//                });
//    }

    private void navigateToMainActivity() {
        // You can change this to navigate to main activity
        Toast.makeText(SignUpActivity.this, "Sign up successful!", Toast.LENGTH_SHORT).show();


        setLoadingState(false);
    }

    private void setLoadingState(boolean isLoading) {
        signupButton.setEnabled(!isLoading);
        signupButton.setText(isLoading ? "Creating Account..." : "Create Account");
    }

//    @Override
//    protected void onStart() {
//        super.onStart();
//        // Check if user is signed in (non-null) and update UI accordingly.
//        FirebaseUser currentUser = mAuth.getCurrentUser();
//        if (currentUser != null) {
//            // User is already signed in, redirect to main activity
//            // navigateToMainActivity();
//        }
//    }




}


    private void saveUserProfile(String uID, String username, String email){
        //Create a key-value pair, essentially a Firestore
        // Note: String -> Field Name, Object -> Field Values
        Map<String,Object> userProfile = new HashMap<>();
        userProfile.put("username",username);
        userProfile.put("email",email);
        userProfile.put("userID",uID);

        //Save user profile to firestore by creating a new document in the users collection
        // with the UID as the document ID
        db.collection("users").document(uID)
                .set(userProfile)
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(SignUpActivity.this, "User profile saved", Toast.LENGTH_SHORT).show();
                    //navigate back to main activity
                    startActivity(new Intent(SignUpActivity.this, MainActivity.class));
                    finish();
                })
                .addOnFailureListener(e-> {
                    Toast.makeText(SignUpActivity.this, "Failed to save user profile", Toast.LENGTH_SHORT).show();
                });
    }

    }

