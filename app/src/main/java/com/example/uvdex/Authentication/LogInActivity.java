package com.example.uvdex.Authentication;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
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

public class LogInActivity extends AppCompatActivity{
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
        if(extras!=null){
            String logoutMessage = extras.getString("LOGOUT_MESSAGE");
            if(logoutMessage != null && !logoutMessage.isEmpty()){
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

        buttonLogin.setOnClickListener(v-> {
                loginUser();
        });

        txtSignUp.setOnClickListener(v-> {
                Intent intent = new Intent(LogInActivity.this, SignUpActivity.class);
                startActivity(intent);
        });
        txtForgotPassword.setOnClickListener(v -> {
            Intent intent = new Intent(LogInActivity.this, ForgotPasswordActivity.class);
            startActivity(intent);
        });
    }

    @Override
    public void onStart(){
        super.onStart();
        //Check if user logged in
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if(currentUser != null){
            //user already logged in, so redirect to the homepage
            startUvMonitoringService();
            Intent intent = new Intent(LogInActivity.this, MainActivity.class);
            startActivity(intent);
            finish();
        } // else user remains on the login/signup page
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

        // Authenticate with Firebase
        mAuth.signInWithEmailAndPassword(email, password)
                .addOnCompleteListener(this, task -> {
                    if (task.isSuccessful()) {
                        // Login successful
                        Toast.makeText(LogInActivity.this, "Login successful!", Toast.LENGTH_SHORT).show();

                        //  Pair the ESP32 device with this user (important)
                        String deviceId = "esp32-uvdev-001"; // same ID used in Arduino
                        String uid = mAuth.getCurrentUser().getUid();
                        com.google.firebase.database.FirebaseDatabase.getInstance()
                                .getReference("devices")
                                .child(deviceId)
                                .child("targetUid")
                                .setValue(uid)
                                .addOnFailureListener(e ->
                                        android.util.Log.w("Login", "Failed to set targetUid: " + e.getMessage()));
                        startUvMonitoringService();
                        // Navigate to main activity
                        Intent intent = new Intent(LogInActivity.this, MainActivity.class);
                        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(intent);
                        finish();
                    } else {
                        // Login failed
                        Toast.makeText(LogInActivity.this, "Login failed: " + task.getException().getMessage(),
                                Toast.LENGTH_SHORT).show();
                    }
                });

    }
    private void startUvMonitoringService() {
        Intent serviceIntent = new Intent(this, UVMonitoringService.class);
        ContextCompat.startForegroundService(this, serviceIntent);
    }
}

