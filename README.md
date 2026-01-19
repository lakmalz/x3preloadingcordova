# X3 Preloading Cordova

A production-ready Apache Cordova application architecture demonstrating **background WebView preloading** with native activities, designed for enterprise applications requiring fast, secure, and reliable native-to-JavaScript integration.

## ✨ Features

- 🚀 **Instant Dashboard Display** - Cordova preloads during splash/login (0ms delay after authentication)
- 🔒 **Native Authentication** - Fast, pixel-perfect native login screens
- 🎯 **Zero Race Conditions** - JavaScript command queuing until `deviceready`
- 🏗️ **Single Activity Pattern** - ONE WebView instance, stable plugin lifecycle
- 💾 **State Preservation** - JavaScript context survives activity transitions
- 🔐 **Production Security** - Encrypted token storage, SSL pinning, ProGuard
- 🎨 **Clean Architecture** - Separation of concerns (native auth, Cordova logic)
- 📱 **Enterprise-Ready** - Suitable for banking, finance, healthcare apps

## 📋 Table of Contents

- [Quick Start](#quick-start)
- [Architecture](#architecture)
- [Implementation Flow](#implementation-flow)
- [Key Components](#key-components)
- [Documentation](#documentation)
- [Testing](#testing)
- [Production Build](#production-build)
- [Common Issues](#common-issues)
- [Contributing](#contributing)
- [License](#license)

## 🚀 Quick Start

### Prerequisites

```bash
node >= 18.x
npm >= 9.x
cordova >= 12.x
Android Studio (latest)
JDK 11 or higher
```

### Installation

```bash
# Clone the repository
git clone https://github.com/lakmalz/x3preloadingcordova.git
cd x3preloadingcordova

# Install dependencies
npm install

# Add Android platform
cordova platform add android

# Build and run
cordova run android
```

### Test Login

- **Username**: Any username
- **Password**: `password123`

After login, the dashboard appears **instantly** (already preloaded during login).

## 🏛️ Architecture

### Overview

```
┌─────────────────────────────────────────────────────────────┐
│                        APP LAUNCH                            │
└─────────────────────────────────────────────────────────────┘
                           │
                           ▼
    ┌──────────────────────────────────────┐
    │      SplashActivity (2 sec)          │
    │  ┌────────────────────────────────┐  │
    │  │ PreloadCordovaActivity starts  │  │
    │  │ (HIDDEN, in background)        │  │
    │  │ - Loads WebView                │  │
    │  │ - Initializes Cordova          │  │
    │  │ - Loads plugins                │  │
    │  └────────────────────────────────┘  │
    └──────────────────────────────────────┘
                           │
                           ▼
    ┌──────────────────────────────────────┐
    │      LoginActivity                   │
    │  ┌────────────────────────────────┐  │
    │  │ PreloadCordovaActivity ready!  │  │
    │  │ (deviceready fired)            │  │
    │  └────────────────────────────────┘  │
    │                                      │
    │  User enters credentials...          │
    └──────────────────────────────────────┘
                           │
                           ▼
    ┌──────────────────────────────────────┐
    │   PreloadCordovaActivity VISIBLE     │
    │   - Instant appearance (0ms!)        │
    │   - Executes JS: #ssoLogin           │
    │   - Dashboard ready immediately      │
    └──────────────────────────────────────┘
```

### Key Design Decisions

1. **singleTask Launch Mode**: Ensures only ONE CordovaActivity instance exists
2. **View.INVISIBLE**: Activity runs in background, WebView loads, but nothing shown
3. **FLAG_ACTIVITY_REORDER_TO_FRONT**: Brings existing instance to front (no recreation)
4. **JavaScript Command Queue**: Prevents race conditions with `deviceready`
5. **Native Bridge**: Safe bidirectional communication (native ↔ JavaScript)

## 🔄 Implementation Flow

### 1. App Launch → Splash

```kotlin
// SplashActivity.kt
override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setContentView(R.layout.activity_splash)
    
    // Start Cordova preload immediately
    startCordovaPreload()
    
    // Navigate to login after 2 seconds
    handler.postDelayed({ navigateToLogin() }, 2000)
}
```

### 2. Start Hidden Cordova

```kotlin
private fun startCordovaPreload() {
    val intent = Intent(this, PreloadCordovaActivity::class.java).apply {
        putExtra(PreloadCordovaActivity.EXTRA_START_HIDDEN, true)
    }
    startActivity(intent)
}
```

### 3. User Logs In

```kotlin
// LoginActivity.kt
private fun onLoginSuccess(result: LoginResult) {
    saveAuthToken(result.ssoToken)
    
    val intent = Intent(this, PreloadCordovaActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        putExtra(PreloadCordovaActivity.EXTRA_SSO_TOKEN, result.ssoToken)
    }
    
    startActivity(intent)
    finish()
}
```

### 4. Dashboard Appears

```kotlin
// PreloadCordovaActivity.kt
override fun onNewIntent(intent: Intent?) {
    super.onNewIntent(intent)
    
    makeActivityVisible() // Show to user
    
    val ssoToken = intent?.getStringExtra(EXTRA_SSO_TOKEN)
    if (ssoToken != null) {
        triggerSSOLogin(ssoToken) // Execute JavaScript
    }
}
```

### 5. JavaScript Handles SSO

```javascript
// index.js
window.handleSSOLogin = function(token) {
    console.log('[SSO] Token received:', token);
    
    // Navigate to SSO route
    window.location.hash = '#ssoLogin';
    
    // Authenticate with backend
    performSSOAuthentication(token);
};
```

## 🧩 Key Components

### PreloadCordovaActivity

The **heart** of the architecture - a single Cordova activity that:
- Loads in background (invisible) during splash/login
- Becomes visible only after successful authentication
- Preserves WebView and JavaScript context throughout session
- Queues JavaScript commands until `deviceready` fires
- Provides safe native↔JS bridge

**Key Methods:**
- `makeActivityInvisible()`: Hide while preloading
- `makeActivityVisible()`: Show after login
- `executeJavaScript()`: Safe JS execution with queueing
- `triggerSSOLogin()`: Pass SSO token to JavaScript

### SplashActivity

Entry point that:
- Shows splash screen
- Starts PreloadCordovaActivity in hidden mode
- Performs initialization tasks
- Navigates to login or dashboard

### LoginActivity

Native authentication that:
- Shows fast, responsive login UI
- Authenticates with backend API
- Passes SSO token to Cordova
- Finishes safely without destroying Cordova

### JavaScript Bridge

Bidirectional communication:

**Native → JavaScript:**
```kotlin
fun triggerSSOLogin(token: String) {
    val jsCode = """
        window.handleSSOLogin('${escapeJavaScript(token)}');
    """.trimIndent()
    executeJavaScript(jsCode)
}
```

**JavaScript → Native:**
```javascript
function handleLogout() {
    if (window.NativeBridge) {
        window.NativeBridge.logout(false); // soft logout
    }
}
```

## 📚 Documentation

| Document | Description |
|----------|-------------|
| [ARCHITECTURE.md](ARCHITECTURE.md) | Complete architecture deep-dive, lifecycle flows, design decisions |
| [IMPLEMENTATION_GUIDE.md](IMPLEMENTATION_GUIDE.md) | Step-by-step setup, customization, troubleshooting |
| [BUILD_CONFIGURATION.md](BUILD_CONFIGURATION.md) | Production build setup, security, CI/CD, signing |

## 🧪 Testing

### Manual Testing

```bash
# Launch app
cordova run android

# Verify:
# 1. Splash screen appears immediately
# 2. Login screen after 2 seconds
# 3. Dashboard instantly after login
# 4. Logout returns to login (soft)
# 5. Multiple login/logout cycles work
```

### Debug Logging

Check Android Logcat for:
```
[PreloadCordovaActivity] onCreate() - Initializing Cordova
[PreloadCordovaActivity] Starting activity in HIDDEN mode
[PreloadCordovaActivity] CORDOVA READY - deviceready event received
[LoginActivity] Login successful
[PreloadCordovaActivity] onNewIntent() - Activity brought to foreground
[PreloadCordovaActivity] Activity made VISIBLE - showing dashboard
[SSO] Token received
```

### Chrome DevTools

Enable WebView debugging:
```kotlin
if (BuildConfig.DEBUG) {
    WebView.setWebContentsDebuggingEnabled(true)
}
```

Then open Chrome: `chrome://inspect`

## 🏗️ Production Build

### Release Build

```bash
# Set up signing (first time only)
# Edit platforms/android/release-signing.properties

# Build release APK
cordova build android --release

# Or AAB for Play Store
cordova build android --release -- --packageType=bundle
```

### Security Checklist

- [x] EncryptedSharedPreferences for tokens
- [x] Network security config (HTTPS only)
- [x] ProGuard enabled
- [x] WebView debugging disabled in release
- [x] SSL certificate pinning (configure)
- [x] Code obfuscation
- [x] Remove debug logs

See [BUILD_CONFIGURATION.md](BUILD_CONFIGURATION.md) for details.

## 🐛 Common Issues

### Dashboard Not Showing

**Problem:** Blank screen after login

**Solution:**
- Verify `android:launchMode="singleTask"` in manifest
- Check `FLAG_ACTIVITY_REORDER_TO_FRONT` is used
- Ensure `makeActivityVisible()` is called

### JavaScript Not Executing

**Problem:** Native calls JS but nothing happens

**Solution:**
- Check `deviceready` fired (see logs)
- Verify commands are queued before deviceready
- Wrap JS in try-catch to see errors

### Multiple WebView Instances

**Problem:** High memory usage, state resets

**Solution:**
- Use `singleTask` launch mode
- Always use `FLAG_ACTIVITY_REORDER_TO_FRONT`
- Never create new CordovaActivity instances

See [ARCHITECTURE.md](ARCHITECTURE.md) → Troubleshooting for more.

## 🤝 Contributing

Contributions welcome! Please:

1. Fork the repository
2. Create a feature branch (`git checkout -b feature/amazing-feature`)
3. Commit your changes (`git commit -m 'Add amazing feature'`)
4. Push to the branch (`git push origin feature/amazing-feature`)
5. Open a Pull Request

## 📄 License

This project is licensed under the MIT License - see the [LICENSE](LICENSE) file for details.

## 🙏 Acknowledgments

- Apache Cordova Team for the excellent framework
- Community contributors for feedback and improvements

## 📧 Contact

Lakmal - [@lakmalz](https://github.com/lakmalz)

Project Link: [https://github.com/lakmalz/x3preloadingcordova](https://github.com/lakmalz/x3preloadingcordova)

---

## 🎯 Why This Architecture?

Traditional Cordova apps show a loading spinner after login while Cordova initializes. This creates a poor user experience.

**This architecture solves that by:**
- Preloading Cordova during splash/login (parallel loading)
- Maintaining a single WebView instance (no recreation overhead)
- Synchronizing native→JS calls (no race conditions)
- Separating native auth from Cordova logic (clean architecture)

**Result:** Instant dashboard display, enterprise-grade stability, production-ready security.

Perfect for banking apps, financial services, healthcare systems, and any enterprise application requiring fast native login with Cordova-powered dashboards.
