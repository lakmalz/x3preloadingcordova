package com.example.x3preloadingcordova;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import org.apache.cordova.CordovaActivity;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * PreloadCordovaActivity - Main Cordova Dashboard Activity
 * 
 * This activity is the heart of the preloading architecture:
 * 
 * 1. PRELOADING PHASE:
 *    - Started in background (with INVISIBLE flag) from SplashActivity
 *    - Loads Cordova WebView, index.html, and all plugins while user sees splash/login
 *    - Listens for 'deviceready' event from JavaScript
 *    - Queues any native→JS calls that arrive before deviceready
 * 
 * 2. VISIBILITY CONTROL:
 *    - Remains invisible (View.INVISIBLE) during splash and login
 *    - Made visible only after successful login
 *    - Uses FLAG_ACTIVITY_REORDER_TO_FRONT to bring to foreground without recreation
 * 
 * 3. JAVASCRIPT BRIDGE:
 *    - Safe JavascriptInterface for native→JS communication
 *    - Executes JS only after deviceready fires
 *    - Queues commands if Cordova not ready yet
 * 
 * 4. LIFECYCLE SAFETY:
 *    - singleTask launch mode ensures ONE instance
 *    - Survives finish() calls on SplashActivity and LoginActivity
 *    - Never recreated, preserves WebView and JS context
 * 
 * 5. PRODUCTION PATTERNS:
 *    - Thread-safe command queue
 *    - Proper error handling
 *    - Memory leak prevention
 *    - Comprehensive logging
 */
public class PreloadCordovaActivity extends CordovaActivity {

    private static final String TAG = "PreloadCordovaActivity";
    
    // Intent extras
    public static final String EXTRA_START_HIDDEN = "start_hidden";
    public static final String EXTRA_SSO_TOKEN = "sso_token";
    public static final String EXTRA_USER_DATA = "user_data";
    public static final String EXTRA_JS_COMMAND = "js_command";

    // State management
    private boolean isCordovaReady = false;
    private boolean isActivityVisible = false;
    private final ConcurrentLinkedQueue<String> jsCommandQueue = new ConcurrentLinkedQueue<>();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    
    // JavaScript Bridge
    private NativeBridge nativeBridge;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        
        Log.d(TAG, "onCreate() called - Initializing Cordova");
        
        // Load Cordova from www/index.html
        loadUrl(launchUrl);
        
        // Check if we should start hidden
        boolean startHidden = getIntent().getBooleanExtra(EXTRA_START_HIDDEN, false);
        
        if (startHidden) {
            Log.d(TAG, "Starting activity in HIDDEN mode (background preload)");
            makeActivityInvisible();
        } else {
            Log.d(TAG, "Starting activity in VISIBLE mode");
            isActivityVisible = true;
        }
        
        // Initialize Native Bridge
        initializeNativeBridge();
        
        // Register deviceready listener
        registerDeviceReadyListener();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        
        Log.d(TAG, "onNewIntent() called - Activity brought to foreground");
        
        // Make visible when brought back (after login success)
        makeActivityVisible();
        
        // Handle any JS commands passed via intent
        handleIntentData(intent);
    }

    /**
     * Make the entire activity invisible (background preload mode)
     * The activity is running, Cordova is loading, but nothing is shown to user
     */
    private void makeActivityInvisible() {
        if (appView != null && appView.getView() != null) {
            appView.getView().setVisibility(View.INVISIBLE);
        }
        isActivityVisible = false;
        Log.d(TAG, "Activity made INVISIBLE - preloading in background");
    }

    /**
     * Make the activity visible (after successful login)
     * This brings the preloaded Cordova dashboard to the foreground
     */
    private void makeActivityVisible() {
        if (appView != null && appView.getView() != null) {
            appView.getView().setVisibility(View.VISIBLE);
        }
        isActivityVisible = true;
        Log.d(TAG, "Activity made VISIBLE - showing dashboard");
    }

    /**
     * Initialize the Native→JavaScript bridge
     * This allows safe communication from native code to Cordova
     */
    private void initializeNativeBridge() {
        nativeBridge = new NativeBridge();
        
        // Add JavaScript interface (for direct native→JS communication)
        if (appView != null && appView.getEngine() != null) {
            WebView webView = (WebView) appView.getEngine().getView();
            if (webView != null) {
                webView.addJavascriptInterface(nativeBridge, "NativeBridge");
            }
        }
        
        Log.d(TAG, "Native bridge initialized");
    }

    /**
     * Register listener for Cordova's deviceready event
     * This is the signal that Cordova and all plugins are initialized
     */
    private void registerDeviceReadyListener() {
        // Inject JavaScript that will notify native when deviceready fires
        String jsCode = 
            "(function() {" +
            "    document.addEventListener('deviceready', function() {" +
            "        console.log('[Native] deviceready fired - notifying native');" +
            "        if (window.NativeBridge) {" +
            "            window.NativeBridge.onDeviceReady();" +
            "        }" +
            "    }, false);" +
            "})();";
        
        // Execute after a short delay to ensure WebView is ready
        mainHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                executeJavaScript(jsCode, true);
            }
        }, 500);
    }

    /**
     * Called from JavaScript when deviceready fires
     */
    private void onCordovaReady() {
        Log.d(TAG, "CORDOVA READY - deviceready event received");
        isCordovaReady = true;
        
        // Process any queued JavaScript commands
        processJavaScriptQueue();
    }

    /**
     * Execute JavaScript code in the WebView
     * 
     * @param jsCode The JavaScript code to execute
     * @param forced If true, executes immediately even if Cordova not ready (use with caution)
     */
    private void executeJavaScript(String jsCode, boolean forced) {
        if (!forced && !isCordovaReady) {
            String preview = jsCode.length() > 100 ? jsCode.substring(0, 100) + "..." : jsCode;
            Log.d(TAG, "Cordova not ready yet - queueing JS command: " + preview);
            jsCommandQueue.offer(jsCode);
            return;
        }
        
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                try {
                    if (appView != null && appView.getEngine() != null) {
                        WebView webView = (WebView) appView.getEngine().getView();
                        if (webView != null) {
                            webView.evaluateJavascript(jsCode, result -> {
                                Log.d(TAG, "JS executed successfully. Result: " + result);
                            });
                        }
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error executing JavaScript", e);
                }
            }
        });
    }

    /**
     * Overload for default forced=false
     */
    private void executeJavaScript(String jsCode) {
        executeJavaScript(jsCode, false);
    }

    /**
     * Process all queued JavaScript commands
     * Called after deviceready fires
     */
    private void processJavaScriptQueue() {
        Log.d(TAG, "Processing " + jsCommandQueue.size() + " queued JavaScript commands");
        
        String command;
        while ((command = jsCommandQueue.poll()) != null) {
            executeJavaScript(command);
        }
    }

    /**
     * Handle data passed via Intent (from LoginActivity)
     */
    private void handleIntentData(Intent intent) {
        if (intent == null) return;
        
        // Handle SSO token
        String ssoToken = intent.getStringExtra(EXTRA_SSO_TOKEN);
        if (ssoToken != null && !ssoToken.isEmpty()) {
            Log.d(TAG, "SSO Token received - triggering SSO login");
            triggerSSOLogin(ssoToken);
        }
        
        // Handle user data JSON
        String userData = intent.getStringExtra(EXTRA_USER_DATA);
        if (userData != null && !userData.isEmpty()) {
            Log.d(TAG, "User data received");
            passUserDataToJS(userData);
        }
        
        // Handle custom JS command
        String jsCommand = intent.getStringExtra(EXTRA_JS_COMMAND);
        if (jsCommand != null && !jsCommand.isEmpty()) {
            Log.d(TAG, "Custom JS command received");
            executeJavaScript(jsCommand);
        }
    }

    /**
     * Trigger SSO login in JavaScript
     * Example: Navigate to #ssoLogin route with token
     */
    public void triggerSSOLogin(String token) {
        String jsCode = 
            "(function() {" +
            "    // Method 1: Hash-based routing" +
            "    window.location.hash = '#ssoLogin';" +
            "    " +
            "    // Method 2: Call a global function with token" +
            "    if (typeof window.handleSSOLogin === 'function') {" +
            "        window.handleSSOLogin('" + escapeJavaScript(token) + "');" +
            "    }" +
            "    " +
            "    // Method 3: Dispatch custom event" +
            "    var event = new CustomEvent('nativeSSOLogin', {" +
            "        detail: { token: '" + escapeJavaScript(token) + "' }" +
            "    });" +
            "    window.dispatchEvent(event);" +
            "    " +
            "    console.log('[Native] SSO login triggered');" +
            "})();";
        
        executeJavaScript(jsCode);
    }

    /**
     * Pass user data to JavaScript
     */
    public void passUserDataToJS(String userDataJson) {
        String jsCode = 
            "(function() {" +
            "    try {" +
            "        var userData = " + userDataJson + ";" +
            "        " +
            "        // Store in window object" +
            "        window.nativeUserData = userData;" +
            "        " +
            "        // Dispatch event" +
            "        var event = new CustomEvent('nativeUserData', {" +
            "            detail: userData" +
            "        });" +
            "        window.dispatchEvent(event);" +
            "        " +
            "        console.log('[Native] User data passed to JS:', userData);" +
            "    } catch(e) {" +
            "        console.error('[Native] Error processing user data:', e);" +
            "    }" +
            "})();";
        
        executeJavaScript(jsCode);
    }

    /**
     * Execute a custom JavaScript function
     */
    public void callJavaScriptFunction(String functionName, Object... args) {
        StringBuilder jsonArgs = new StringBuilder();
        for (int i = 0; i < args.length; i++) {
            if (i > 0) jsonArgs.append(",");
            
            Object arg = args[i];
            if (arg instanceof String) {
                jsonArgs.append("'").append(escapeJavaScript((String) arg)).append("'");
            } else if (arg instanceof Number || arg instanceof Boolean) {
                jsonArgs.append(arg.toString());
            } else {
                jsonArgs.append("'").append(escapeJavaScript(arg.toString())).append("'");
            }
        }
        
        String jsCode = 
            "(function() {" +
            "    if (typeof " + functionName + " === 'function') {" +
            "        " + functionName + "(" + jsonArgs.toString() + ");" +
            "    } else {" +
            "        console.warn('[Native] Function " + functionName + " not found');" +
            "    }" +
            "})();";
        
        executeJavaScript(jsCode);
    }

    /**
     * Handle logout - Options:
     * 1. Soft logout: Clear JS state, navigate to login screen
     * 2. Hard logout: Finish activity and restart app
     */
    public void handleLogout(boolean hardReset) {
        Log.d(TAG, "Logout requested - hardReset: " + hardReset);
        
        if (hardReset) {
            // Hard reset: Destroy everything and restart
            Log.d(TAG, "Performing HARD RESET - restarting app");
            finishAffinity(); // Close all activities
            
            // Restart app with SplashActivity
            Intent intent = new Intent(this, SplashActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
        } else {
            // Soft logout: Clear state and show login
            Log.d(TAG, "Performing SOFT LOGOUT - showing login");
            
            // Clear JavaScript state
            String jsCode = 
                "(function() {" +
                "    // Clear local storage" +
                "    if (window.localStorage) {" +
                "        localStorage.clear();" +
                "    }" +
                "    " +
                "    // Clear session storage" +
                "    if (window.sessionStorage) {" +
                "        sessionStorage.clear();" +
                "    }" +
                "    " +
                "    // Reset hash" +
                "    window.location.hash = '';" +
                "    " +
                "    // Call logout function if exists" +
                "    if (typeof window.handleLogout === 'function') {" +
                "        window.handleLogout();" +
                "    }" +
                "    " +
                "    console.log('[Native] Soft logout completed');" +
                "})();";
            
            executeJavaScript(jsCode);
            
            // Hide Cordova and show login
            makeActivityInvisible();
            
            Intent intent = new Intent(this, LoginActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            startActivity(intent);
        }
    }

    /**
     * Escape JavaScript string to prevent injection
     */
    private String escapeJavaScript(String input) {
        return input
            .replace("\\", "\\\\")
            .replace("'", "\\'")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t");
    }

    @Override
    public void onDestroy() {
        Log.d(TAG, "onDestroy() called");
        super.onDestroy();
    }

    /**
     * Native Bridge - JavaScript Interface
     * Allows JavaScript to call native methods safely
     */
    public class NativeBridge {
        
        /**
         * Called from JavaScript when deviceready fires
         */
        @JavascriptInterface
        public void onDeviceReady() {
            Log.d(TAG, "NativeBridge.onDeviceReady() called from JavaScript");
            mainHandler.post(new Runnable() {
                @Override
                public void run() {
                    PreloadCordovaActivity.this.onCordovaReady();
                }
            });
        }
        
        /**
         * JavaScript can request logout
         */
        @JavascriptInterface
        public void logout(final boolean hardReset) {
            Log.d(TAG, "NativeBridge.logout() called from JavaScript");
            mainHandler.post(new Runnable() {
                @Override
                public void run() {
                    handleLogout(hardReset);
                }
            });
        }
        
        /**
         * JavaScript can log to native console (useful for debugging)
         */
        @JavascriptInterface
        public void logToNative(String message) {
            Log.d(TAG, "[JS] " + message);
        }
    }
}
