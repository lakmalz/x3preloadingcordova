# X3 Preloading Cordova - Production Build Configuration

## Build.gradle Configuration

Add these to `platforms/android/app/build.gradle` inside the `android` block:

```gradle
android {
    // ... existing configuration

    // Enable WebView debugging in debug builds
    buildTypes {
        debug {
            debuggable true
            minifyEnabled false
        }
        release {
            minifyEnabled true
            shrinkResources true
            proguardFiles getDefaultProguardFile('proguard-android-optimize.txt'), 'proguard-rules.pro'
        }
    }

    // Kotlin support
    compileOptions {
        sourceCompatibility JavaVersion.VERSION_11
        targetCompatibility JavaVersion.VERSION_11
    }

    kotlinOptions {
        jvmTarget = '11'
    }
}

dependencies {
    // Existing Cordova dependencies...
    
    // AndroidX libraries
    implementation 'androidx.appcompat:appcompat:1.6.1'
    implementation 'androidx.core:core-ktx:1.12.0'
    implementation 'com.google.android.material:material:1.10.0'
    
    // Kotlin Coroutines
    implementation 'org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3'
    implementation 'org.jetbrains.kotlinx:kotlinx-coroutines-core:1.7.3'
    
    // JSON handling
    implementation 'com.google.code.gson:gson:2.10.1'
    
    // For encrypted shared preferences (production)
    implementation 'androidx.security:security-crypto:1.1.0-alpha06'
}
```

## ProGuard Rules

Create `platforms/android/app/proguard-rules.pro`:

```proguard
# Cordova
-keep class org.apache.cordova.** { *; }
-keep class org.apache.cordova.engine.** { *; }
-keep class org.chromium.** { *; }

# JavaScript Interface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Keep NativeBridge
-keep class com.example.x3preloadingcordova.PreloadCordovaActivity$NativeBridge { *; }
-keepclassmembers class com.example.x3preloadingcordova.PreloadCordovaActivity$NativeBridge {
    @android.webkit.JavascriptInterface <methods>;
}

# Keep Kotlin metadata
-keep class kotlin.Metadata { *; }

# Keep coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# Gson
-keepattributes Signature
-keepattributes *Annotation*
-dontwarn sun.misc.**
-keep class com.google.gson.** { *; }

# Keep data classes
-keep class com.example.x3preloadingcordova.LoginActivity$LoginResult { *; }

# Remove logging in release
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
}
```

## Security Configuration

Create `platforms/android/app/src/main/res/xml/network_security_config.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<network-security-config>
    <!-- Production: Only allow HTTPS -->
    <base-config cleartextTrafficPermitted="false">
        <trust-anchors>
            <certificates src="system" />
            <!-- Add your certificates for SSL pinning -->
            <!-- <certificates src="@raw/my_ca" /> -->
        </trust-anchors>
    </base-config>
    
    <!-- Debug: Allow localhost for testing -->
    <domain-config cleartextTrafficPermitted="true">
        <domain includeSubdomains="true">localhost</domain>
        <domain includeSubdomains="true">10.0.2.2</domain> <!-- Android emulator -->
    </domain-config>
</network-security-config>
```

Update `AndroidManifest.xml`:
```xml
<application
    android:networkSecurityConfig="@xml/network_security_config"
    ...>
```

## Secure Token Storage (Production)

Add to `LoginActivity.kt`:

```kotlin
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

private fun saveAuthTokenSecure(token: String?, userId: String?) {
    val masterKey = MasterKey.Builder(this)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    val sharedPreferences = EncryptedSharedPreferences.create(
        this,
        "secure_prefs",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    sharedPreferences.edit().apply {
        putString("auth_token", token)
        putString("user_id", userId)
        putLong("token_expiry", System.currentTimeMillis() + (24 * 60 * 60 * 1000))
        apply()
    }
}

private fun getAuthTokenSecure(): String? {
    val masterKey = MasterKey.Builder(this)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    val sharedPreferences = EncryptedSharedPreferences.create(
        this,
        "secure_prefs",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    return sharedPreferences.getString("auth_token", null)
}
```

## Enable WebView Debugging

Add to `PreloadCordovaActivity.kt`:

```kotlin
override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    
    // Enable WebView debugging in debug builds
    if (BuildConfig.DEBUG) {
        WebView.setWebContentsDebuggingEnabled(true)
    }
    
    // ... rest of code
}
```

## Version Code & Name

Update `config.xml`:

```xml
<widget id="com.example.x3preloadingcordova" 
        version="1.0.0" 
        android-versionCode="10000"
        xmlns="http://www.w3.org/ns/widgets">
```

Version code calculation: `major * 10000 + minor * 100 + patch`
- 1.0.0 → 10000
- 1.2.3 → 10203
- 2.5.1 → 20501

## Signing Configuration (Release)

Create `platforms/android/release-signing.properties`:

```properties
storeFile=path/to/keystore.jks
storeType=jks
keyAlias=your-key-alias
# Don't commit passwords! Use environment variables
storePassword=env:KEYSTORE_PASSWORD
keyPassword=env:KEY_PASSWORD
```

Add to `.gitignore`:
```
platforms/android/release-signing.properties
platforms/android/*.jks
platforms/android/*.keystore
```

## Build Commands

### Debug Build
```bash
cordova build android --debug
```

### Release Build
```bash
# Set environment variables first
export KEYSTORE_PASSWORD=your_store_password
export KEY_PASSWORD=your_key_password

# Build
cordova build android --release
```

### Build APK
```bash
cordova build android --release -- --packageType=apk
```

### Build AAB (for Play Store)
```bash
cordova build android --release -- --packageType=bundle
```

## Performance Optimizations

### Enable R8/D8 Optimizations

In `platforms/android/gradle.properties`:
```properties
android.enableR8=true
android.enableR8.fullMode=true
```

### Multidex Configuration

If you exceed 64K method limit, add to `build.gradle`:

```gradle
android {
    defaultConfig {
        multiDexEnabled true
    }
}

dependencies {
    implementation 'androidx.multidex:multidex:2.0.1'
}
```

### Reduce APK Size

```gradle
android {
    buildTypes {
        release {
            // Remove unused resources
            shrinkResources true
            minifyEnabled true
            
            // Use APK splits for architecture-specific builds
            splits {
                abi {
                    enable true
                    reset()
                    include 'armeabi-v7a', 'arm64-v8a', 'x86', 'x86_64'
                    universalApk false
                }
            }
        }
    }
}
```

## Testing Configuration

### Automated Testing

Add to `build.gradle`:
```gradle
dependencies {
    testImplementation 'junit:junit:4.13.2'
    androidTestImplementation 'androidx.test.ext:junit:1.1.5'
    androidTestImplementation 'androidx.test.espresso:espresso-core:3.5.1'
}
```

### Test Device Ready

Create `platforms/android/app/src/androidTest/java/.../PreloadCordovaActivityTest.kt`:

```kotlin
@RunWith(AndroidJUnit4::class)
class PreloadCordovaActivityTest {
    @get:Rule
    val activityRule = ActivityScenarioRule(PreloadCordovaActivity::class.java)

    @Test
    fun testCordovaLoads() {
        onView(withId(R.id.cordova_webview))
            .check(matches(isDisplayed()))
    }
}
```

## CI/CD Configuration

### GitHub Actions

Create `.github/workflows/android-build.yml`:

```yaml
name: Android CI

on:
  push:
    branches: [ main ]
  pull_request:
    branches: [ main ]

jobs:
  build:
    runs-on: ubuntu-latest
    
    steps:
    - uses: actions/checkout@v3
    
    - name: Set up JDK 11
      uses: actions/setup-java@v3
      with:
        java-version: '11'
        distribution: 'temurin'
    
    - name: Setup Node.js
      uses: actions/setup-node@v3
      with:
        node-version: '18'
    
    - name: Install Cordova
      run: npm install -g cordova
    
    - name: Install dependencies
      run: npm install
    
    - name: Build Android Debug
      run: cordova build android --debug
    
    - name: Upload APK
      uses: actions/upload-artifact@v3
      with:
        name: app-debug
        path: platforms/android/app/build/outputs/apk/debug/app-debug.apk
```

## Monitoring & Analytics

### Firebase Crashlytics Setup

```kotlin
// In build.gradle
dependencies {
    implementation platform('com.google.firebase:firebase-bom:32.5.0')
    implementation 'com.google.firebase:firebase-crashlytics-ktx'
    implementation 'com.google.firebase:firebase-analytics-ktx'
}
```

```kotlin
// In each Activity
try {
    // Your code
} catch (e: Exception) {
    FirebaseCrashlytics.getInstance().recordException(e)
    Log.e(TAG, "Error", e)
}
```

## Environment-Specific Builds

### Build Flavors

Add to `build.gradle`:

```gradle
android {
    flavorDimensions "environment"
    
    productFlavors {
        dev {
            dimension "environment"
            applicationIdSuffix ".dev"
            versionNameSuffix "-dev"
            buildConfigField "String", "API_URL", "\"https://dev-api.example.com\""
        }
        
        staging {
            dimension "environment"
            applicationIdSuffix ".staging"
            versionNameSuffix "-staging"
            buildConfigField "String", "API_URL", "\"https://staging-api.example.com\""
        }
        
        production {
            dimension "environment"
            buildConfigField "String", "API_URL", "\"https://api.example.com\""
        }
    }
}
```

Build commands:
```bash
cordova build android --dev --debug
cordova build android --staging --debug
cordova build android --production --release
```

## Final Checklist

- [ ] Enable ProGuard for release builds
- [ ] Configure network security (disable cleartext in production)
- [ ] Use EncryptedSharedPreferences for tokens
- [ ] Enable WebView debugging in debug builds only
- [ ] Set up proper signing configuration
- [ ] Configure CI/CD pipeline
- [ ] Add crash reporting (Firebase/Sentry)
- [ ] Test on multiple devices and Android versions
- [ ] Verify APK size is reasonable (< 20MB)
- [ ] Test release build thoroughly
- [ ] Prepare store listing (screenshots, descriptions)
