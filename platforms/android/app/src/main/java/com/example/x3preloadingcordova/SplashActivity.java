package com.example.x3preloadingcordova;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import androidx.appcompat.app.AppCompatActivity;

/**
 * SplashActivity - App Entry Point
 * 
 * Responsibilities:
 * 1. Show splash screen to user (brand logo, loading indicator)
 * 2. Start PreloadCordovaActivity in HIDDEN mode (background preload)
 * 3. Perform any initialization tasks (check auth state, load config, etc.)
 * 4. Navigate to LoginActivity or directly to dashboard
 * 5. Finish itself safely without affecting PreloadCordovaActivity
 * 
 * Key Design Decisions:
 * - PreloadCordovaActivity is started FIRST (so it loads while splash shows)
 * - Uses EXTRA_START_HIDDEN flag to keep Cordova invisible
 * - singleTask launch mode on PreloadCordovaActivity ensures it survives this finish()
 * 
 * Timeline:
 * t=0ms    : SplashActivity starts
 * t=100ms  : PreloadCordovaActivity starts in background (hidden)
 * t=100-2000ms: Cordova loads plugins, WebView, index.html
 * t=2000ms : SplashActivity finishes, launches LoginActivity
 * t=2000+  : PreloadCordovaActivity keeps running in background
 */
public class SplashActivity extends AppCompatActivity {

    private static final String TAG = "SplashActivity";
    private static final long SPLASH_DURATION_MS = 2000L; // 2 seconds minimum

    private Handler handler;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        
        // Set splash layout (create a simple layout with your logo)
        setContentView(R.layout.activity_splash);
        
        Log.d(TAG, "onCreate() - Splash started");
        
        handler = new Handler(Looper.getMainLooper());
        
        // STEP 1: Start preloading Cordova immediately (in hidden mode)
        startCordovaPreload();
        
        // STEP 2: Perform initialization tasks
        performInitialization();
        
        // STEP 3: Navigate to next screen after splash duration
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                navigateToNextScreen();
            }
        }, SPLASH_DURATION_MS);
    }

    /**
     * Start PreloadCordovaActivity in HIDDEN mode
     * This begins loading Cordova while splash screen is visible
     */
    private void startCordovaPreload() {
        Log.d(TAG, "Starting Cordova preload in background...");
        
        Intent intent = new Intent(this, PreloadCordovaActivity.class);
        // CRITICAL: Tell PreloadCordovaActivity to start hidden
        intent.putExtra(PreloadCordovaActivity.EXTRA_START_HIDDEN, true);
        
        // Don't use FLAG_ACTIVITY_NEW_TASK here - we want it in the same task
        // The singleTask launch mode in manifest handles the instance management
        
        startActivity(intent);
        
        Log.d(TAG, "Cordova preload started (activity created but invisible)");
    }

    /**
     * Perform any initialization tasks
     * Examples:
     * - Check if user is already logged in
     * - Load configuration from network
     * - Initialize analytics
     * - Check for app updates
     */
    private void performInitialization() {
        // Example: Check if user has valid session
        boolean hasValidSession = checkUserSession();
        
        if (hasValidSession) {
            Log.d(TAG, "User has valid session - will skip login");
            // We'll navigate directly to dashboard
        } else {
            Log.d(TAG, "No valid session - will show login");
        }
        
        // Add your initialization logic here
        // Examples:
        // - FirebaseApp.initializeApp(this)
        // - Analytics.init()
        // - ConfigManager.loadRemoteConfig()
    }

    /**
     * Navigate to the next screen
     * Based on authentication state, go to Login or Dashboard
     */
    private void navigateToNextScreen() {
        boolean hasValidSession = checkUserSession();
        
        if (hasValidSession) {
            // User already logged in - go directly to dashboard
            Log.d(TAG, "Navigating directly to dashboard");
            navigateToDashboard();
        } else {
            // User needs to login
            Log.d(TAG, "Navigating to login screen");
            navigateToLogin();
        }
        
        // Finish splash activity - it's no longer needed
        // PreloadCordovaActivity will continue running in background
        finish();
    }

    /**
     * Navigate to LoginActivity
     */
    private void navigateToLogin() {
        Intent intent = new Intent(this, LoginActivity.class);
        startActivity(intent);
    }

    /**
     * Navigate directly to dashboard (Cordova)
     * Use this when user is already authenticated
     */
    private void navigateToDashboard() {
        Intent intent = new Intent(this, PreloadCordovaActivity.class);
        // Bring the existing PreloadCordovaActivity to front (don't create new)
        intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        
        // Pass any data needed
        // intent.putExtra("user_id", userId);
        
        startActivity(intent);
    }

    /**
     * Check if user has a valid session
     * Replace with your actual authentication logic
     */
    private boolean checkUserSession() {
        // Example implementation:
        SharedPreferences sharedPrefs = getSharedPreferences("app_prefs", MODE_PRIVATE);
        String authToken = sharedPrefs.getString("auth_token", null);
        long tokenExpiry = sharedPrefs.getLong("token_expiry", 0);
        
        boolean isValid = authToken != null && !authToken.isEmpty() && 
                          System.currentTimeMillis() < tokenExpiry;
        
        Log.d(TAG, "Session valid: " + isValid);
        return isValid;
    }

    @Override
    public void onDestroy() {
        Log.d(TAG, "onDestroy() - Splash finished");
        if (handler != null) {
            handler.removeCallbacksAndMessages(null);
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        // Disable back button on splash screen
        Log.d(TAG, "Back button pressed - ignoring on splash screen");
    }
}
