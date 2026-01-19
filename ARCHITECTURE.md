# X3 Preloading Cordova - Complete Architecture Documentation

## Table of Contents
1. [Architecture Overview](#architecture-overview)
2. [Component Descriptions](#component-descriptions)
3. [Lifecycle Flow](#lifecycle-flow)
4. [Why This Architecture?](#why-this-architecture)
5. [Common Mistakes to Avoid](#common-mistakes-to-avoid)
6. [Production Best Practices](#production-best-practices)
7. [Testing Guide](#testing-guide)
8. [Troubleshooting](#troubleshooting)

---

## Architecture Overview

This architecture implements **background Cordova preloading** with native activities, designed for enterprise applications (banking, finance, healthcare) that require:
- Fast, responsive native login screens
- Instant dashboard display after authentication
- Proper separation of concerns (native auth, Cordova business logic)
- Zero race conditions between native and JavaScript
- Production-grade security and stability

### Key Principles

1. **Single CordovaActivity Instance**: ONE WebView, ONE JavaScript context, preserved across the entire session
2. **Background Preloading**: Cordova loads while user sees splash/login screens
3. **Visibility Control**: CordovaActivity remains invisible until login succeeds
4. **Safe Lifecycle Management**: Native activities can finish without destroying Cordova
5. **Synchronized Native↔JS Communication**: Queue commands until deviceready fires

---

## Component Descriptions

### 1. AndroidManifest.xml

```xml
<!-- THREE ACTIVITIES -->
<activity android:name=".SplashActivity" />          <!-- Entry point -->
<activity android:name=".LoginActivity" />           <!-- Native login -->
<activity android:name=".PreloadCordovaActivity"     <!-- Cordova dashboard -->
          android:launchMode="singleTask" />         <!-- CRITICAL: ONE instance -->
```

#### Launch Modes Explained

**singleTask for PreloadCordovaActivity:**
- Only ONE instance exists in the entire app lifecycle
- Finishing SplashActivity or LoginActivity does NOT destroy it
- `FLAG_ACTIVITY_REORDER_TO_FRONT` brings it to foreground without recreation
- Preserves WebView, JavaScript context, loaded plugins, DOM state

**Standard for Splash/Login:**
- These are transient screens - they finish after their job is done
- Standard launch mode allows them to be created and destroyed independently

---

### 2. SplashActivity.kt

**Purpose**: App entry point, initiates background preload

**Timeline:**
```
t=0ms    : App launches, SplashActivity.onCreate()
t=100ms  : Starts PreloadCordovaActivity (HIDDEN mode)
t=100-2000ms: Shows splash screen, Cordova loads in background
t=2000ms : Navigates to LoginActivity, finishes itself
```

**Key Code:**
```kotlin
// Start Cordova preload immediately
val intent = Intent(this, PreloadCordovaActivity::class.java).apply {
    putExtra(PreloadCordovaActivity.EXTRA_START_HIDDEN, true) // ← HIDDEN!
}
startActivity(intent)

// Later: Navigate to login and finish
startActivity(Intent(this, LoginActivity::class.java))
finish() // ← SplashActivity dies, PreloadCordovaActivity lives
```

**Why It's Safe:**
- PreloadCordovaActivity uses singleTask launch mode
- It's in the same task as SplashActivity
- Finishing SplashActivity removes it from back stack
- PreloadCordovaActivity continues running in background (hidden)

---

### 3. LoginActivity.kt

**Purpose**: Native authentication UI

**Responsibilities:**
- Show native login form (fast, responsive, pixel-perfect)
- Authenticate with backend API
- On success: Pass SSO token to Cordova
- Finish safely without destroying Cordova

**Key Code:**
```kotlin
private fun navigateToCordovaDashboard(loginResult: LoginResult) {
    val intent = Intent(this, PreloadCordovaActivity::class.java).apply {
        // CRITICAL: Bring existing instance to front
        addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        
        // Pass SSO token
        putExtra(PreloadCordovaActivity.EXTRA_SSO_TOKEN, loginResult.ssoToken)
    }
    
    startActivity(intent)
    finish() // ← LoginActivity dies, PreloadCordovaActivity appears
}
```

**Why FLAG_ACTIVITY_REORDER_TO_FRONT?**
- Does NOT create a new instance
- Brings the existing (hidden) PreloadCordovaActivity to foreground
- Calls `onNewIntent()` with the new intent (containing SSO token)
- Preserves all loaded state (WebView, JavaScript, plugins)

---

### 4. PreloadCordovaActivity.kt

**Purpose**: The ONE Cordova activity that lives throughout the session

**Lifecycle States:**

#### State 1: CREATION (from SplashActivity)
```kotlin
override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    
    // Load Cordova
    loadUrl(launchUrl) // ← Loads www/index.html
    
    // Check if starting hidden
    if (intent.getBooleanExtra(EXTRA_START_HIDDEN, false)) {
        makeActivityInvisible() // ← User can't see it yet
    }
    
    // Initialize bridge
    initializeNativeBridge()
    registerDeviceReadyListener()
}
```

#### State 2: HIDDEN (during login)
```kotlin
private fun makeActivityInvisible() {
    appView?.view?.visibility = View.INVISIBLE
    // Activity is running, loading Cordova, but not visible
}
```

#### State 3: BROUGHT TO FOREGROUND (after login)
```kotlin
override fun onNewIntent(intent: Intent?) {
    super.onNewIntent(intent)
    
    // Make visible
    makeActivityVisible()
    
    // Handle SSO token
    val ssoToken = intent?.getStringExtra(EXTRA_SSO_TOKEN)
    if (ssoToken != null) {
        triggerSSOLogin(ssoToken) // ← Execute JavaScript
    }
}
```

**JavaScript Execution Queue:**
```kotlin
private val jsCommandQueue = ConcurrentLinkedQueue<String>()

private fun executeJavaScript(jsCode: String, forced: Boolean = false) {
    if (!forced && !isCordovaReady) {
        jsCommandQueue.offer(jsCode) // ← Queue until deviceready
        return
    }
    
    appView?.engine?.webView?.evaluateJavascript(jsCode) { result ->
        Log.d(TAG, "JS executed: $result")
    }
}

// Called when JavaScript notifies deviceready
private fun onCordovaReady() {
    isCordovaReady = true
    processJavaScriptQueue() // ← Execute all queued commands
}
```

**Why Queue Commands?**
- Login might complete before Cordova finishes loading
- JavaScript calls before deviceready will fail silently
- Queue ensures no race conditions
- All commands execute in order after Cordova is ready

---

### 5. JavaScript Integration (index.js)

**deviceready Synchronization:**
```javascript
document.addEventListener('deviceready', onDeviceReady, false);

function onDeviceReady() {
    console.log('[Cordova] deviceready fired!');
    AppState.cordovaReady = true;
    
    // CRITICAL: Notify native code
    if (window.NativeBridge) {
        window.NativeBridge.onDeviceReady();
    }
    
    // Now safe to handle native calls
    setupNativeBridge();
}
```

**Native→JS Bridge:**
```javascript
// Option 1: Hash-based routing
window.handleSSOLogin = function(token) {
    AppState.ssoToken = token;
    window.location.hash = '#ssoLogin';
    performSSOAuthentication(token);
};

// Option 2: CustomEvent
window.addEventListener('nativeSSOLogin', function(event) {
    const { token } = event.detail;
    handleSSOLogin(token);
});

// Option 3: Direct function call from native
// Native calls: callJavaScriptFunction('handleSSOLogin', token)
```

**JS→Native Bridge:**
```javascript
function handleLogout() {
    // Clear JS state
    localStorage.clear();
    sessionStorage.clear();
    
    // Notify native
    if (window.NativeBridge) {
        window.NativeBridge.logout(false); // false = soft logout
    }
}
```

---

## Lifecycle Flow

### Complete App Lifecycle

```
┌─────────────────────────────────────────────────────────────┐
│ APP LAUNCH                                                   │
└─────────────────────────────────────────────────────────────┘
                           │
                           ▼
    ┌──────────────────────────────────────┐
    │  SplashActivity.onCreate()           │
    │  - Show splash screen                │
    │  - Start PreloadCordovaActivity      │
    │    (HIDDEN, in background)           │
    └──────────────────────────────────────┘
                           │
                           ▼
    ┌──────────────────────────────────────┐
    │  PreloadCordovaActivity.onCreate()   │
    │  - Load Cordova (www/index.html)     │
    │  - Initialize plugins                │
    │  - Register deviceready listener     │
    │  - Stay INVISIBLE                    │
    └──────────────────────────────────────┘
                           │
                  (2 seconds pass)
                           │
                           ▼
    ┌──────────────────────────────────────┐
    │  SplashActivity.navigateToLogin()    │
    │  - Start LoginActivity               │
    │  - finish()                          │ ← Splash dies
    └──────────────────────────────────────┘
                           │
                           ▼
    ┌──────────────────────────────────────┐
    │  LoginActivity.onCreate()            │
    │  - Show native login UI              │
    │  - User enters credentials           │
    └──────────────────────────────────────┘
                           │
              (Meanwhile, in background...)
                           │
    ┌──────────────────────────────────────┐
    │  JavaScript deviceready fires        │
    │  - Cordova fully loaded              │
    │  - Notifies native: deviceready!     │
    │  - Native sets isCordovaReady=true   │
    └──────────────────────────────────────┘
                           │
                  (User logs in)
                           │
                           ▼
    ┌──────────────────────────────────────┐
    │  LoginActivity.onLoginSuccess()      │
    │  - Save auth token                   │
    │  - Start PreloadCordovaActivity      │
    │    with FLAG_ACTIVITY_REORDER_TO_    │
    │    FRONT + SSO_TOKEN extra           │
    │  - finish()                          │ ← Login dies
    └──────────────────────────────────────┘
                           │
                           ▼
    ┌──────────────────────────────────────┐
    │  PreloadCordovaActivity.onNewIntent()│
    │  - Make VISIBLE                      │
    │  - Extract SSO token                 │
    │  - Execute JavaScript:               │
    │    window.location.hash = '#ssoLogin'│
    │    handleSSOLogin(token)             │
    └──────────────────────────────────────┘
                           │
                           ▼
    ┌──────────────────────────────────────┐
    │  DASHBOARD VISIBLE                   │
    │  - Instant appearance (preloaded!)   │
    │  - JavaScript handles SSO flow       │
    │  - User sees dashboard               │
    └──────────────────────────────────────┘
```

### Logout Flow

**Soft Logout:**
```
User clicks Logout
    → JavaScript clears state
    → Calls window.NativeBridge.logout(false)
    → Native makes activity INVISIBLE
    → Shows LoginActivity
    → PreloadCordovaActivity stays alive in background
```

**Hard Logout:**
```
User clicks Logout (hard reset)
    → Calls window.NativeBridge.logout(true)
    → Native calls finishAffinity()
    → All activities destroyed
    → Restarts app with SplashActivity
    → Fresh Cordova instance
```

---

## Why This Architecture?

### Problem 1: Slow Dashboard Load After Login

**Traditional Approach:**
```kotlin
// LoginActivity after successful login
val intent = Intent(this, MainActivity::class.java) // Cordova activity
startActivity(intent) // ← Creates NEW activity
```

**Issues:**
- Creates new activity instance
- Initializes Cordova from scratch
- Loads WebView, initializes plugins, parses index.html
- User sees loading spinner for 2-5 seconds
- Poor user experience

**Our Solution:**
- Cordova loads BEFORE user finishes login
- When login succeeds, dashboard is already ready
- Instant transition (0ms delay)

### Problem 2: Race Conditions (Native→JS)

**Traditional Approach:**
```kotlin
// After login
startActivity(Intent(this, MainActivity::class.java))

// Immediately try to execute JavaScript
executeJavaScript("window.location.hash = '#ssoLogin'")
// ← FAILS! Cordova not ready yet
```

**Issues:**
- JavaScript executed before deviceready
- Commands fail silently
- Inconsistent behavior
- Hard to debug

**Our Solution:**
```kotlin
private fun executeJavaScript(jsCode: String) {
    if (!isCordovaReady) {
        jsCommandQueue.offer(jsCode) // ← Queue it
        return
    }
    // Execute immediately if ready
}

// When deviceready fires
private fun onCordovaReady() {
    processJavaScriptQueue() // ← Execute all queued commands
}
```

### Problem 3: Reusing WebView Across Activities

**Why You MUST NOT Do This:**
```kotlin
// ANTI-PATTERN - DO NOT USE
companion object {
    var sharedWebView: CordovaWebView? = null // ← DANGEROUS!
}

// Activity A
override fun onCreate() {
    if (sharedWebView == null) {
        sharedWebView = CordovaWebView(this)
    }
}

// Activity B
override fun onCreate() {
    layout.addView(sharedWebView) // ← CRASH!
}
```

**Problems:**
- WebView has strong reference to original Context
- Context changes when you move WebView to new Activity
- Memory leaks (old Activity can't be GC'd)
- Plugin lifecycle crashes (plugins bound to old Activity)
- Undefined behavior with Activity lifecycle events
- Input focus issues
- Theme/configuration mismatches

**Correct Approach:**
- ONE Activity with ONE WebView
- singleTask launch mode
- Never move WebView between Activities
- Never detach/reattach WebView

### Problem 4: Plugin Lifecycle Crashes

**Scenario:**
```kotlin
// Activity A
val cordova = CordovaActivity()
// User grants camera permission

// Activity B (reuses WebView)
// Camera plugin tries to use old Activity reference
// ← CRASH! Activity A is destroyed
```

**Why It Happens:**
- Cordova plugins store reference to Activity
- Plugins bind to Activity lifecycle (onResume, onPause, etc.)
- Moving WebView to new Activity breaks these references
- Permission callbacks go to destroyed Activity

**Our Solution:**
- ONE CordovaActivity for entire session
- Plugins always reference the same, living Activity
- Lifecycle callbacks work correctly
- Permissions handled properly

---

## Common Mistakes to Avoid

### ❌ Mistake 1: Creating Multiple CordovaActivity Instances

```kotlin
// WRONG
val intent = Intent(this, PreloadCordovaActivity::class.java)
startActivity(intent) // Creates new instance every time
```

**Result:** Multiple WebViews, memory waste, lost state

**Correct:**
```kotlin
val intent = Intent(this, PreloadCordovaActivity::class.java)
intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT) // Reuse existing
startActivity(intent)
```

### ❌ Mistake 2: Executing JavaScript Before deviceready

```kotlin
// WRONG
override fun onCreate() {
    super.onCreate()
    loadUrl(launchUrl)
    executeJavaScript("alert('Hello')") // ← Fails silently
}
```

**Result:** JavaScript not executed, no error thrown

**Correct:**
```kotlin
private fun executeJavaScript(jsCode: String) {
    if (!isCordovaReady) {
        jsCommandQueue.offer(jsCode)
        return
    }
    appView?.engine?.webView?.evaluateJavascript(jsCode)
}
```

### ❌ Mistake 3: Not Handling Activity Finish Correctly

```kotlin
// WRONG in LoginActivity
override fun onBackPressed() {
    super.onBackPressed() // Finishes LoginActivity
    // PreloadCordovaActivity is now on top, but invisible!
}
```

**Result:** User sees blank screen

**Correct:**
```kotlin
override fun onBackPressed() {
    // Go back to splash or exit app
    finish()
    finishAffinity() // Or restart app
}
```

### ❌ Mistake 4: Using Standard Launch Mode

```xml
<!-- WRONG -->
<activity android:name=".PreloadCordovaActivity"
          android:launchMode="standard" />
```

**Result:** New instance created every time, preloading useless

**Correct:**
```xml
<activity android:name=".PreloadCordovaActivity"
          android:launchMode="singleTask" />
```

### ❌ Mistake 5: Not Escaping JavaScript Strings

```kotlin
// WRONG
fun passToken(token: String) {
    val js = "window.token = '$token';"
    executeJavaScript(js)
    // If token contains ' or ", JavaScript syntax error!
}
```

**Result:** JavaScript injection, syntax errors

**Correct:**
```kotlin
private fun escapeJavaScript(input: String): String {
    return input
        .replace("\\", "\\\\")
        .replace("'", "\\'")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
}
```

---

## Production Best Practices

### 1. Security

**Escape All Native→JS Data:**
```kotlin
fun passUserData(userData: JSONObject) {
    // Use JSONObject, don't build strings manually
    val jsCode = """
        window.userData = $userData;
    """.trimIndent()
    executeJavaScript(jsCode)
}
```

**Validate JS→Native Calls:**
```kotlin
@JavascriptInterface
fun logout(hardReset: Boolean) {
    // Validate on UI thread
    mainHandler.post {
        if (isUserAuthenticated()) {
            performLogout(hardReset)
        }
    }
}
```

### 2. Error Handling

**Wrap JS Execution:**
```kotlin
private fun executeJavaScript(jsCode: String) {
    try {
        appView?.engine?.webView?.evaluateJavascript(jsCode) { result ->
            if (result == "null" || result.contains("error")) {
                Log.e(TAG, "JS error: $result")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to execute JS", e)
    }
}
```

**JavaScript Error Handling:**
```javascript
function handleSSOLogin(token) {
    try {
        performSSOAuthentication(token);
    } catch (error) {
        console.error('[SSO] Error:', error);
        window.NativeBridge?.logToNative('SSO error: ' + error.message);
    }
}
```

### 3. Memory Management

**Clean Up on Destroy:**
```kotlin
override fun onDestroy() {
    handler.removeCallbacksAndMessages(null)
    jsCommandQueue.clear()
    super.onDestroy()
}
```

**Avoid Leaks in JavaScript:**
```javascript
// Store references carefully
let eventListeners = [];

function addListener(event, handler) {
    document.addEventListener(event, handler);
    eventListeners.push({ event, handler });
}

function cleanup() {
    eventListeners.forEach(({ event, handler }) => {
        document.removeEventListener(event, handler);
    });
    eventListeners = [];
}
```

### 4. Logging

**Comprehensive Logging:**
```kotlin
companion object {
    private const val TAG = "PreloadCordova"
}

Log.d(TAG, "onCreate() - Cordova initializing")
Log.d(TAG, "deviceready received")
Log.d(TAG, "JS command queued: ${jsCode.take(100)}")
Log.e(TAG, "Error executing JS", exception)
```

**JavaScript Logging:**
```javascript
console.log('[Cordova] deviceready fired');
console.log('[SSO] Authenticating...');
console.error('[Error] Something went wrong:', error);

// Log to native
window.NativeBridge?.logToNative('Important event happened');
```

### 5. Testing

**Test Scenarios:**
1. Cold start (app not in memory)
2. Warm start (app in background)
3. Login before Cordova ready
4. Login after Cordova ready
5. Slow network (delayed plugin loading)
6. Rotation during preload
7. App killed during login
8. Multiple logout/login cycles

**Verify:**
- No duplicate WebView instances
- JavaScript state persists
- Plugins work after reorder-to-front
- No memory leaks
- Proper back button handling

---

## Testing Guide

### Manual Testing Checklist

1. **Fresh Install**
   - [ ] Splash screen appears immediately
   - [ ] Login screen appears after 2 seconds
   - [ ] Login form is responsive
   - [ ] After login, dashboard appears instantly (< 100ms)
   - [ ] SSO token processed correctly

2. **Logout/Login Cycle**
   - [ ] Soft logout shows login screen
   - [ ] Login again shows dashboard instantly
   - [ ] JavaScript state cleared properly
   - [ ] No duplicate WebViews (check memory)

3. **Hard Reset**
   - [ ] App restarts completely
   - [ ] Fresh Cordova instance
   - [ ] All state cleared

4. **Rotation**
   - [ ] Rotate during splash → no crash
   - [ ] Rotate during login → form state preserved
   - [ ] Rotate in dashboard → Cordova handles it

5. **Back Button**
   - [ ] Splash → back exits app
   - [ ] Login → back shows splash or exits
   - [ ] Dashboard → back exits app (not to login)

### Debugging

**Check WebView Instances:**
```kotlin
// Add to PreloadCordovaActivity
override fun onCreate() {
    super.onCreate()
    Log.d(TAG, "WebView instance: ${appView.hashCode()}")
}

override fun onNewIntent() {
    super.onNewIntent(intent)
    Log.d(TAG, "Reusing WebView: ${appView.hashCode()}")
}
```

**Check JavaScript Execution:**
```kotlin
private fun executeJavaScript(jsCode: String) {
    Log.d(TAG, "Executing JS: ${jsCode.take(100)}")
    
    appView?.engine?.webView?.evaluateJavascript(jsCode) { result ->
        Log.d(TAG, "JS result: $result")
    }
}
```

**Monitor deviceready:**
```javascript
let devicereadyFired = false;

document.addEventListener('deviceready', function() {
    devicereadyFired = true;
    console.log('[DEBUG] deviceready fired at:', Date.now());
    window.NativeBridge?.logToNative('deviceready fired');
});
```

---

## Troubleshooting

### Issue: Dashboard Not Showing After Login

**Symptoms:** Blank screen after login

**Possible Causes:**
1. PreloadCordovaActivity still invisible
2. FLAG_ACTIVITY_REORDER_TO_FRONT not used
3. Wrong launch mode in manifest

**Solution:**
```kotlin
// In LoginActivity
val intent = Intent(this, PreloadCordovaActivity::class.java).apply {
    addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT) // ← Critical
}
startActivity(intent)
finish()
```

### Issue: JavaScript Not Executing

**Symptoms:** Native calls JS but nothing happens

**Possible Causes:**
1. Called before deviceready
2. JavaScript syntax error
3. WebView not initialized

**Solution:**
```kotlin
// Check queue
private fun executeJavaScript(jsCode: String) {
    if (!isCordovaReady) {
        Log.w(TAG, "Cordova not ready - queueing command")
        jsCommandQueue.offer(jsCode)
        return
    }
    
    // Wrap in try-catch
    val safeJs = """
        try {
            $jsCode
        } catch(e) {
            console.error('[Native JS] Error:', e);
        }
    """.trimIndent()
    
    appView?.engine?.webView?.evaluateJavascript(safeJs) { result ->
        Log.d(TAG, "JS result: $result")
    }
}
```

### Issue: Multiple WebView Instances

**Symptoms:** High memory usage, state resets

**Causes:**
1. Not using singleTask
2. Creating new instances manually

**Solution:**
- Verify manifest: `android:launchMode="singleTask"`
- Always use FLAG_ACTIVITY_REORDER_TO_FRONT
- Check logs for multiple onCreate() calls

### Issue: Plugin Crashes

**Symptoms:** Camera, permissions, or other plugins crash

**Causes:**
1. Reusing WebView across activities
2. Plugin references destroyed activity

**Solution:**
- Never move WebView between activities
- Use single CordovaActivity pattern
- Ensure plugins reference living activity

---

## Conclusion

This architecture provides:
- ✅ Instant dashboard display (preloaded)
- ✅ Zero race conditions (command queueing)
- ✅ Stable plugin lifecycle (single activity)
- ✅ Clean separation (native auth, Cordova logic)
- ✅ Production-ready (security, error handling)
- ✅ Memory efficient (one WebView instance)
- ✅ Maintainable (clear component boundaries)

Perfect for enterprise applications requiring fast, reliable native→Cordova integration.
