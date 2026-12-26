package com.example.darahkita.activities.auth;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.Log;
import android.util.Patterns;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.darahkita.R;
import com.example.darahkita.utils.PasswordToggle;
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.FirebaseTooManyRequestsException;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.google.firebase.firestore.FirebaseFirestore;

public class LoginActivity extends AppCompatActivity {

    private static final String TAG = "LoginActivity";

    private EditText etEmail, etPassword;
    private Button btnLogin;
    private TextView tvRegister, tvForgotPassword;
    private ProgressBar progressBar;
    private FirebaseAuth mAuth;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        mAuth = FirebaseAuth.getInstance();

        etEmail = findViewById(R.id.etEmail);
        etPassword = findViewById(R.id.etPassword);
        PasswordToggle.setup(etPassword, findViewById(R.id.btnTogglePassword));
        btnLogin = findViewById(R.id.btnLogin);
        tvRegister = findViewById(R.id.tvRegister);
        tvForgotPassword = findViewById(R.id.tvForgotPassword);

        SpannableString span = new SpannableString("Don't have an account? Register here");
        span.setSpan(new ForegroundColorSpan(Color.parseColor("#B71C1C")), 23, 36, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        span.setSpan(new StyleSpan(Typeface.BOLD), 23, 36, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        tvRegister.setText(span);

        progressBar = findViewById(R.id.progressBar);

        btnLogin.setOnClickListener(v -> loginUser());
        tvRegister.setOnClickListener(v ->
                startActivity(new Intent(LoginActivity.this, RegisterActivity.class)));
        tvForgotPassword.setOnClickListener(v -> showForgotPasswordDialog());
    }

    private void loginUser() {
        String email = etEmail.getText().toString().trim();
        String password = etPassword.getText().toString().trim();

        if (TextUtils.isEmpty(email)) { etEmail.setError("Email is required"); return; }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) { etEmail.setError("Please enter a valid email address"); return; }
        if (TextUtils.isEmpty(password)) { etPassword.setError("Password is required"); return; }

        progressBar.setVisibility(View.VISIBLE);
        btnLogin.setEnabled(false);

        mAuth.signInWithEmailAndPassword(email, password)
                .addOnCompleteListener(task -> {
                    progressBar.setVisibility(View.GONE);
                    btnLogin.setEnabled(true);

                    if (task.isSuccessful()) {
                        Log.d(TAG, "Auth sign-in successful, uid=" + mAuth.getCurrentUser().getUid());
                        Toast.makeText(LoginActivity.this, "Login successful!", Toast.LENGTH_SHORT).show();
                        goToDashboard();
                    } else {
                        Log.e(TAG, "Auth sign-in failed", task.getException());
                        Toast.makeText(LoginActivity.this,
                                loginErrorMessage(task.getException()),
                                Toast.LENGTH_LONG).show();
                    }
                });
    }

    /**
     * Wrong password and unknown email share one message on purpose,
     * so the app does not reveal which emails have accounts.
     */
    private String loginErrorMessage(Exception e) {
        if (e instanceof FirebaseAuthInvalidCredentialsException
                || e instanceof FirebaseAuthInvalidUserException) {
            return "Incorrect email or password.";
        }
        // firebase-auth 22.1.1 has no exception class for this server code (sent when email
        // enumeration protection is on), so it arrives as a generic "internal error".
        if (e != null && e.getMessage() != null
                && e.getMessage().contains("INVALID_LOGIN_CREDENTIALS")) {
            return "Incorrect email or password.";
        }
        if (e instanceof FirebaseNetworkException) {
            return "No internet connection. Please try again.";
        }
        if (e instanceof FirebaseTooManyRequestsException) {
            return "Too many attempts. Please try again later.";
        }
        return "Login failed. Please try again.";
    }

    private void goToDashboard() {
        String uid = mAuth.getCurrentUser().getUid();

        // Reads only the signed-in user's own document (allowed by firestore.rules)
        FirebaseFirestore.getInstance().collection("users").document(uid).get()
                .addOnSuccessListener(doc -> {
                    if (!doc.exists()) {
                        Log.e(TAG, "No user document found for uid: " + uid);
                        Toast.makeText(this, "Account data not found. Contact support.", Toast.LENGTH_LONG).show();
                        return;
                    }

                    String role = doc.getString("role");
                    String name = doc.getString("fullName");
                    Log.d(TAG, "Fetched role=[" + role + "] name=[" + name + "]");

                    if (role == null) {
                        Log.e(TAG, "Role field is null for uid: " + uid);
                        Toast.makeText(this, "User role missing. Contact support.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    if ("staff".equals(role.trim())) {
                        Intent intent = new Intent(this, com.example.darahkita.activities.staff.StaffDashboardActivity.class);
                        intent.putExtra("userName", name);
                        startActivity(intent);
                    } else {
                        Intent intent = new Intent(this, com.example.darahkita.activities.donor.DonorDashboardActivity.class);
                        intent.putExtra("userName", name);
                        startActivity(intent);
                    }
                    finish();
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Failed to fetch user document for uid: " + uid, e);
                    Toast.makeText(this, "Could not load account: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    /**
     * Shows a dialog with an email input (pre-filled from the login form if already typed)
     * and sends a Firebase password reset link straight away.
     * No Firestore lookup: the app does not read the users collection before login.
     */
    private void showForgotPasswordDialog() {
        final EditText input = new EditText(this);
        input.setHint("example@mail.com");
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);

        String prefill = etEmail.getText().toString().trim();
        if (!TextUtils.isEmpty(prefill)) {
            input.setText(prefill);
            input.setSelection(prefill.length());
        }

        int padding = (int) (20 * getResources().getDisplayMetrics().density);
        input.setPadding(padding, padding, padding, padding);

        new AlertDialog.Builder(this)
                .setTitle("Reset Password")
                .setMessage("Enter your account email. We'll send you a link to reset your password.")
                .setView(input)
                .setPositiveButton("Send", (dialog, which) -> {
                    String email = input.getText().toString().trim();
                    if (TextUtils.isEmpty(email)) {
                        Toast.makeText(this, "Please enter your email.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                        Toast.makeText(this, "Please enter a valid email address.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    sendResetEmail(email);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /**
     * Asks Firebase Auth to send the reset link. The same message is shown whether or not
     * the email is registered, so the app does not reveal which emails have accounts.
     */
    private void sendResetEmail(String email) {
        mAuth.sendPasswordResetEmail(email)
                .addOnSuccessListener(unused ->
                        Toast.makeText(this,
                                "If this email is registered, a reset link has been sent to " + email
                                        + ". Please check your inbox and Spam folder.",
                                Toast.LENGTH_LONG).show())
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Failed to send reset email", e);
                    Toast.makeText(this,
                            "If this email is registered, a reset link has been sent to " + email
                                    + ". Please check your inbox and Spam folder.",
                            Toast.LENGTH_LONG).show();
                });
    }
}