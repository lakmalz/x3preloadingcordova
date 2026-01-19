# Quick Implementation Guide

## Setup Steps

### 1. Update AndroidManifest.xml

Replace the existing MainActivity declaration in `platforms/android/app/src/main/AndroidManifest.xml` with:

```xml
<?xml version='1.0' encoding='utf-8'?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:tools="http://schemas.android.com/tools"
    package="com.example.x3preloadingcordova">

    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />

    <application
        android:allowBackup="false"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:supportsRtl="true"
        android:theme="@style/Theme.AppCompat.Light.NoActionBar"
        android:usesCleartextTraffic="true"
        tools:ignore="UnusedAttribute">

        <!-- Splash Activity - Entry Point -->
        <activity
            android:name=".SplashActivity"
            android:exported="true"
            android:label="@string/app_name"
            android:theme="@style/Theme.AppCompat.Light.NoActionBar"
            android:screenOrientation="portrait">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>

        <!-- Login Activity -->
        <activity
            android:name=".LoginActivity"
            android:exported="false"
            android:label="@string/app_name"
            android:theme="@style/Theme.AppCompat.Light.NoActionBar"
            android:screenOrientation="portrait"
            android:windowSoftInputMode="adjustResize" />

        <!-- Preload Cordova Activity - Main Dashboard -->
        <activity
            android:name=".PreloadCordovaActivity"
            android:exported="false"
            android:label="@string/app_name"
            android:launchMode="singleTask"
            android:configChanges="orientation|keyboardHidden|keyboard|screenSize|locale|smallestScreenSize|screenLayout|uiMode"
            android:theme="@style/Theme.AppCompat.Light.NoActionBar"
            android:windowSoftInputMode="adjustResize" />

        <!-- File Provider (if needed for Cordova file operations) -->
        <provider
            android:authorities="${applicationId}.provider"
            android:exported="false"
            android:grantUriPermissions="true"
            android:name="androidx.core.content.FileProvider">
            <meta-data
                android:name="android.support.FILE_PROVIDER_PATHS"
                android:resource="@xml/file_paths" />
        </provider>

    </application>

</manifest>
```

### 2. Add Kotlin Files

Copy the following files to `platforms/android/app/src/main/java/com/example/x3preloadingcordova/`:

- `PreloadCordovaActivity.kt`
- `SplashActivity.kt`
- `LoginActivity.kt`

### 3. Add Layout Files

Copy the following files to `platforms/android/app/src/main/res/layout/`:

- `activity_splash.xml`
- `activity_login.xml`

### 4. Update JavaScript

Replace `www/index.html` and `www/js/index.js` with the provided versions.

Add `www/css/app.css` for modern styling.

### 5. Build and Run

```bash
# Clean previous builds
cordova clean android

# Build
cordova build android

# Run on device/emulator
cordova run android
```

## Testing the Flow

1. **Launch App**: Should see splash screen immediately
2. **After 2 seconds**: Login screen appears
3. **Login**: Use any username with password `password123`
4. **Dashboard**: Should appear instantly (< 100ms) after login

## Customization

### Change Splash Duration

Edit `SplashActivity.kt`:
```kotlin
companion object {
    private const val SPLASH_DURATION_MS = 3000L // Change to 3 seconds
}
```

### Change Demo Credentials

Edit `LoginActivity.kt`:
```kotlin
private suspend fun authenticateUser(username: String, password: String): LoginResult {
    // Replace with your actual API call
    if (password == "your_password") { // Change here
        // ... return success
    }
}
```

### Custom SSO Logic

Edit `PreloadCordovaActivity.kt`:
```kotlin
fun triggerSSOLogin(token: String) {
    val jsCode = """
        // Add your custom logic here
        window.location.hash = '#your-custom-route';
    """.trimIndent()
    executeJavaScript(jsCode)
}
```

### Add More Routes

Edit `www/js/index.js`:
```javascript
function handleRouteChange() {
    const hash = window.location.hash.slice(1) || '/';
    
    switch (hash) {
        case 'profile':
            showProfileScreen();
            break;
        case 'settings':
            showSettingsScreen();
            break;
        // Add more routes
    }
}
```

## Common Configurations

### Disable Splash Screen

```kotlin
// In SplashActivity.kt
companion object {
    private const val SPLASH_DURATION_MS = 0L // Skip splash
}
```

### Skip Login (Direct to Dashboard)

```kotlin
// In SplashActivity.kt
private fun checkUserSession(): Boolean {
    return true // Always return true to skip login
}
```

### Add Biometric Authentication

```kotlin
// In LoginActivity.kt
private fun setupBiometricAuth() {
    val executor = ContextCompat.getMainExecutor(this)
    val biometricPrompt = BiometricPrompt(this, executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                // Handle success
                navigateToCordovaDashboard(loginResult)
            }
        })
    // Show prompt
}
```

## Production Checklist

- [ ] Replace demo login with real API authentication
- [ ] Implement proper token storage (EncryptedSharedPreferences)
- [ ] Add error handling for network failures
- [ ] Implement token refresh logic
- [ ] Add proper SSL certificate pinning
- [ ] Test logout flows (soft and hard)
- [ ] Test rotation and lifecycle events
- [ ] Add analytics/crash reporting
- [ ] Test on various Android versions
- [ ] Verify no memory leaks (Android Profiler)

## Dependencies

Add to `platforms/android/app/build.gradle`:

```gradle
dependencies {
    implementation 'androidx.appcompat:appcompat:1.6.1'
    implementation 'com.google.android.material:material:1.9.0'
    implementation 'org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3'
}
```

## Debugging

### Enable Verbose Logging

```kotlin
// In each Activity
companion object {
    private const val TAG = "YourActivity"
}

// Add logs everywhere
Log.d(TAG, "Important event happened")
```

### Chrome DevTools for WebView

```kotlin
// In PreloadCordovaActivity.onCreate()
if (BuildConfig.DEBUG) {
    WebView.setWebContentsDebuggingEnabled(true)
}
```

Then open Chrome: `chrome://inspect`

### Monitor deviceready

```javascript
// In index.js
console.log('[Cordova] Script loaded at:', Date.now());

document.addEventListener('deviceready', function() {
    console.log('[Cordova] deviceready at:', Date.now());
    window.NativeBridge?.logToNative('deviceready fired!');
});
```

## Troubleshooting

### "Activity not found" Error

- Check AndroidManifest.xml has all three activities
- Verify package name matches everywhere
- Clean and rebuild

### Blank Screen After Login

- Check PreloadCordovaActivity is using `singleTask`
- Verify FLAG_ACTIVITY_REORDER_TO_FRONT is set
- Check makeActivityVisible() is called

### JavaScript Not Executing

- Verify deviceready fired (check logs)
- Ensure commands are queued before deviceready
- Check JavaScript syntax (use try-catch)

### App Crashes on Logout

- Don't call finish() on PreloadCordovaActivity
- Use proper flags (REORDER_TO_FRONT, CLEAR_TOP)
- Check back stack management

## Need Help?

See `ARCHITECTURE.md` for complete architecture documentation and detailed explanations.
