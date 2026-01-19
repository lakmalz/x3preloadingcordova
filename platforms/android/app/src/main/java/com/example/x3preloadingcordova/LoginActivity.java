package com.example.x3preloadingcordova;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * LoginActivity - Native Login Screen
 * 
 * Responsibilities:
 * 1. Show native login UI (username/password or biometric)
 * 2. Authenticate user (call API, validate credentials)
 * 3. On success: Bring PreloadCordovaActivity to foreground and pass SSO token
 * 4. Finish itself safely without destroying PreloadCordovaActivity
 * 
 * Key Points:
 * - PreloadCordovaActivity is already running in background (started by SplashActivity)
 * - After login success, we use FLAG_ACTIVITY_REORDER_TO_FRONT to show it
 * - We pass SSO token/user data via Intent extras
 * - PreloadCordovaActivity will execute JavaScript with this data
 * 
 * Architecture Benefits:
 * - Cordova is already loaded when user finishes login
 * - No loading spinner after login - instant dashboard display
 * - Native login screen is fast and responsive
 * - Separation of concerns: Native handles auth, Cordova handles business logic
 */
public class LoginActivity extends AppCompatActivity {

    private static final String TAG = "LoginActivity";

    // UI Components
    private EditText etUsername;
    private EditText etPassword;
    private Button btnLogin;
    private ProgressBar progressBar;

    // Handler for async operations
    private Handler handler;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        
        // Set login layout (create your own login UI)
        setContentView(R.layout.activity_login);
        
        Log.d(TAG, "onCreate() - Login screen displayed");
        
        handler = new Handler(Looper.getMainLooper());
        
        initializeViews();
        setupListeners();
    }

    /**
     * Initialize UI components
     */
    private void initializeViews() {
        etUsername = findViewById(R.id.et_username);
        etPassword = findViewById(R.id.et_password);
        btnLogin = findViewById(R.id.btn_login);
        progressBar = findViewById(R.id.progress_bar);
        
        progressBar.setVisibility(View.GONE);
    }

    /**
     * Setup button click listeners
     */
    private void setupListeners() {
        btnLogin.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String username = etUsername.getText().toString().trim();
                String password = etPassword.getText().toString().trim();
                
                if (validateInput(username, password)) {
                    performLogin(username, password);
                }
            }
        });
    }

    /**
     * Validate login input
     */
    private boolean validateInput(String username, String password) {
        if (username.isEmpty()) {
            etUsername.setError("Username required");
            etUsername.requestFocus();
            return false;
        }
        
        if (password.isEmpty()) {
            etPassword.setError("Password required");
            etPassword.requestFocus();
            return false;
        }
        
        if (password.length() < 6) {
            etPassword.setError("Password must be at least 6 characters");
            etPassword.requestFocus();
            return false;
        }
        
        return true;
    }

    /**
     * Perform login authentication
     * Replace with your actual authentication logic
     */
    private void performLogin(final String username, final String password) {
        Log.d(TAG, "Login attempt for username: " + username);
        
        // Show loading
        setLoading(true);
        
        // Perform async login (simulating network call)
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    // Simulate API call (replace with your actual authentication)
                    final LoginResult result = authenticateUser(username, password);
                    
                    // Post result to main thread
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            setLoading(false);
                            
                            if (result.success) {
                                Log.d(TAG, "Login successful");
                                onLoginSuccess(result);
                            } else {
                                Log.d(TAG, "Login failed: " + result.message);
                                onLoginFailure(result.message);
                            }
                        }
                    });
                } catch (Exception e) {
                    Log.e(TAG, "Login error", e);
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            setLoading(false);
                            onLoginFailure("Network error: " + e.getMessage());
                        }
                    });
                }
            }
        }).start();
    }

    /**
     * Authenticate user (replace with your actual API call)
     */
    private LoginResult authenticateUser(String username, String password) {
        // Simulate network delay
        try {
            Thread.sleep(1500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        
        // Example: Call your authentication API
        // Response response = authApi.login(username, password);
        
        // For demo purposes, accept any username with password "password123"
        if ("password123".equals(password)) {
            try {
                JSONObject userData = new JSONObject();
                userData.put("username", username);
                userData.put("email", username + "@example.com");
                userData.put("displayName", capitalizeFirstLetter(username));
                
                JSONArray roles = new JSONArray();
                roles.put("user");
                roles.put("dashboard_access");
                userData.put("roles", roles);
                
                return new LoginResult(
                    true,
                    "Login successful",
                    "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.example.token",
                    "user_" + username,
                    userData
                );
            } catch (JSONException e) {
                return new LoginResult(false, "Error creating user data");
            }
        } else {
            return new LoginResult(false, "Invalid credentials");
        }
    }

    /**
     * Handle successful login
     */
    private void onLoginSuccess(LoginResult result) {
        Log.d(TAG, "Processing successful login");
        
        // Save auth token locally
        saveAuthToken(result.ssoToken, result.userId);
        
        // Show success message
        Toast.makeText(this, "Login successful! Opening dashboard...", Toast.LENGTH_SHORT).show();
        
        // Navigate to Cordova dashboard
        navigateToCordovaDashboard(result);
        
        // Finish login activity - we're done here
        finish();
    }

    /**
     * Handle login failure
     */
    private void onLoginFailure(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        etPassword.setText("");
        etPassword.requestFocus();
    }

    /**
     * Save authentication token
     */
    private void saveAuthToken(String token, String userId) {
        SharedPreferences sharedPrefs = getSharedPreferences("app_prefs", MODE_PRIVATE);
        SharedPreferences.Editor editor = sharedPrefs.edit();
        editor.putString("auth_token", token);
        editor.putString("user_id", userId);
        editor.putLong("token_expiry", System.currentTimeMillis() + (24 * 60 * 60 * 1000)); // 24 hours
        editor.apply();
        
        Log.d(TAG, "Auth token saved");
    }

    /**
     * Navigate to Cordova dashboard
     * This brings PreloadCordovaActivity (which is already running) to the foreground
     */
    private void navigateToCordovaDashboard(LoginResult loginResult) {
        Log.d(TAG, "Navigating to Cordova dashboard...");
        
        Intent intent = new Intent(this, PreloadCordovaActivity.class);
        
        // CRITICAL: Use FLAG_ACTIVITY_REORDER_TO_FRONT
        // This brings the existing PreloadCordovaActivity to front without recreating it
        // The WebView, JavaScript context, and all loaded resources are preserved
        intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        
        // Pass SSO token to Cordova
        intent.putExtra(PreloadCordovaActivity.EXTRA_SSO_TOKEN, loginResult.ssoToken);
        
        // Pass user data as JSON string
        if (loginResult.userData != null) {
            intent.putExtra(PreloadCordovaActivity.EXTRA_USER_DATA, loginResult.userData.toString());
        }
        
        // Optional: Pass custom JavaScript command
        // Example: Navigate to a specific route
        // intent.putExtra(PreloadCordovaActivity.EXTRA_JS_COMMAND, "window.location.hash = '#dashboard'");
        
        startActivity(intent);
        
        Log.d(TAG, "PreloadCordovaActivity brought to foreground with SSO token");
    }

    /**
     * Show/hide loading indicator
     */
    private void setLoading(boolean loading) {
        progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnLogin.setEnabled(!loading);
        etUsername.setEnabled(!loading);
        etPassword.setEnabled(!loading);
    }

    /**
     * Capitalize first letter of string
     */
    private String capitalizeFirstLetter(String input) {
        if (input == null || input.isEmpty()) {
            return input;
        }
        return input.substring(0, 1).toUpperCase() + input.substring(1);
    }

    @Override
    public void onDestroy() {
        Log.d(TAG, "onDestroy() - Login activity finished");
        if (handler != null) {
            handler.removeCallbacksAndMessages(null);
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        // Allow back button to go back to splash or exit app
        super.onBackPressed();
    }

    /**
     * Data class for login result
     */
    public static class LoginResult {
        public boolean success;
        public String message;
        public String ssoToken;
        public String userId;
        public JSONObject userData;

        public LoginResult(boolean success, String message) {
            this.success = success;
            this.message = message;
            this.userData = new JSONObject();
        }

        public LoginResult(boolean success, String message, String ssoToken, String userId, JSONObject userData) {
            this.success = success;
            this.message = message;
            this.ssoToken = ssoToken;
            this.userId = userId;
            this.userData = userData != null ? userData : new JSONObject();
        }
    }
}
