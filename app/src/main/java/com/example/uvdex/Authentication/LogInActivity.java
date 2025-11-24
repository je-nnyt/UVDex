package com.example.uvdex.Authentication;

import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.uvdex.MainActivity;
import com.example.uvdex.R;
import com.example.uvdex.SmartReminders.UVMonitoringService;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.FirebaseDatabase;

public class LogInActivity extends AppCompatActivity {
    private EditText editTextEmail, editTextPassword;
    private Button buttonLogin;
    private TextView txtSignUp;
    private FirebaseAuth mAuth;
    private TextView txtForgotPassword;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_login);

        Bundle extras = getIntent().getExtras();
        if (extras != null) {
            String logoutMessage = extras.getString("LOGOUT_MESSAGE");
            if (logoutMessage != null && !logoutMessage.isEmpty()) {
                Toast.makeText(this, logoutMessage, Toast.LENGTH_SHORT).show();
            }
        }
        mAuth = FirebaseAuth.getInstance();

        initializeTextViews();

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.login), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        buttonLogin.setOnClickListener(v -> {
            loginUser();
        });

        txtSignUp.setOnClickListener(v -> {
            Intent intent = new Intent(LogInActivity.this, SignUpActivity.class);
            startActivity(intent);
        });

        txtForgotPassword.setOnClickListener(v -> {
            Intent intent = new Intent(LogInActivity.this, ForgotPasswordActivity.class);
            startActivity(intent);
        });
    }

    @Override
    public void onStart() {
        super.onStart();
        // Check if user logged in
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser != null) {
            // Check network before proceeding
            if (isNetworkAvailable()) {
                startUvMonitoringService();
                Intent intent = new Intent(LogInActivity.this, MainActivity.class);
                startActivity(intent);
                finish();
            } else {
                showNetworkError();
            }
        }
        // else user remains on the login/signup page
    }

    private void initializeTextViews() {
        editTextEmail = findViewById(R.id.editTextEmail);
        editTextPassword = findViewById(R.id.editTextPassword);
        buttonLogin = findViewById(R.id.login_button);
        txtSignUp = findViewById(R.id.txtSignUp);
        txtForgotPassword = findViewById(R.id.txtForgotPassword);
    }

    private void loginUser() {
        String email = editTextEmail.getText().toString().trim();
        String password = editTextPassword.getText().toString().trim();

        // Basic validation
        if (email.isEmpty()) {
            editTextEmail.setError("Email is required");
            editTextEmail.requestFocus();
            return;
        }

        if (password.isEmpty()) {
            editTextPassword.setError("Password is required");
            editTextPassword.requestFocus();
            return;
        }

        // Check network connectivity before attempting login
        if (!isNetworkAvailable()) {
            showNetworkError();
            return;
        }

        // Show loading state
        buttonLogin.setEnabled(false);
        buttonLogin.setText("Logging in...");

        // Authenticate with Firebase with proper error handling
        mAuth.signInWithEmailAndPassword(email, password)
                .addOnCompleteListener(this, task -> {
                    // Re-enable button regardless of outcome
                    buttonLogin.setEnabled(true);
                    buttonLogin.setText("Login");

                    if (task.isSuccessful()) {
                        handleLoginSuccess();
                    } else {
                        handleLoginFailure(task.getException());
                    }
                });
    }

    private void handleLoginSuccess() {
        // Login successful
        Toast.makeText(LogInActivity.this, "Login successful!", Toast.LENGTH_SHORT).show();

        // Check network again before database operations
        if (!isNetworkAvailable()) {
            Toast.makeText(this, "Login successful, but no internet for device pairing", Toast.LENGTH_LONG).show();
            proceedToMainActivity();
            return;
        }

        // Pair the ESP32 device with this user (important)
        String deviceId = "esp32-uvdev-001"; // same ID used in Arduino
        FirebaseUser currentUser = mAuth.getCurrentUser();

        if (currentUser != null) {
            String uid = currentUser.getUid();
            FirebaseDatabase.getInstance()
                    .getReference("devices")
                    .child(deviceId)
                    .child("targetUid")
                    .setValue(uid)
                    .addOnCompleteListener(dbTask -> {
                        if (dbTask.isSuccessful()) {
                            android.util.Log.d("Login", "Device pairing successful");
                        } else {
                            android.util.Log.w("Login", "Device pairing failed: " +
                                    (dbTask.getException() != null ? dbTask.getException().getMessage() : "Unknown error"));
                        }
                        proceedToMainActivity();
                    })
                    .addOnFailureListener(e -> {
                        android.util.Log.w("Login", "Device pairing failed: " + e.getMessage());
                        proceedToMainActivity(); // Continue even if pairing fails
                    });
        } else {
            proceedToMainActivity();
        }
    }

    private void proceedToMainActivity() {
        startUvMonitoringService();
        Intent intent = new Intent(LogInActivity.this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        finish();
    }

    private void handleLoginFailure(Exception exception) {
        String errorMessage = "Login failed: ";

        if (exception != null) {
            String exceptionMessage = exception.getMessage();
            if (exceptionMessage != null) {
                if (exceptionMessage.contains("network error") ||
                        exceptionMessage.contains("connection error") ||
                        exceptionMessage.contains("timeout")) {
                    errorMessage = "Network error: Please check your internet connection";
                } else if (exceptionMessage.contains("invalid email")) {
                    errorMessage = "Invalid email address";
                } else if (exceptionMessage.contains("password is invalid")) {
                    errorMessage = "Invalid password";
                } else if (exceptionMessage.contains("user not found")) {
                    errorMessage = "No account found with this email";
                } else {
                    errorMessage += exceptionMessage;
                }
            } else {
                errorMessage += "Unknown error occurred";
            }
        } else {
            errorMessage += "Unknown error occurred";
        }

        Toast.makeText(LogInActivity.this, errorMessage, Toast.LENGTH_LONG).show();
    }

    private boolean isNetworkAvailable() {
        try {
            ConnectivityManager connectivityManager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            NetworkInfo networkInfo = connectivityManager.getActiveNetworkInfo();
            return networkInfo != null && networkInfo.isConnected();
        } catch (Exception e) {
            android.util.Log.e("NetworkCheck", "Error checking network: " + e.getMessage());
            return false;
        }
    }

    private void showNetworkError() {
        new AlertDialog.Builder(this)
                .setTitle("No Internet Connection")
                .setMessage("Please check your internet connection and try again.")
                .setPositiveButton("OK", null)
                .show();
    }

    private void startUvMonitoringService() {
        try {
            Intent serviceIntent = new Intent(this, UVMonitoringService.class);
            ContextCompat.startForegroundService(this, serviceIntent);
        } catch (Exception e) {
            android.util.Log.e("LoginActivity", "Failed to start UV Monitoring Service: " + e.getMessage());
        }
    }
}