package com.example.uvdex;

import android.util.Log;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;


import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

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
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_signup);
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

