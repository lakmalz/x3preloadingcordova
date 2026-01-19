/**
 * X3 Preloading Cordova - JavaScript Application
 * 
 * This file demonstrates the complete integration with the native preloading architecture:
 * 
 * 1. DEVICEREADY SYNCHRONIZATION:
 *    - Listens for Cordova's deviceready event
 *    - Notifies native code when Cordova is ready
 *    - Prevents race conditions with native→JS calls
 * 
 * 2. NATIVE BRIDGE:
 *    - Receives SSO tokens from LoginActivity
 *    - Receives user data from native code
 *    - Handles route changes triggered by native
 * 
 * 3. ROUTING:
 *    - Hash-based routing (#dashboard, #ssoLogin, etc.)
 *    - Handles SSO login flow
 *    - Manages application state
 * 
 * 4. LOGOUT:
 *    - Soft logout (clear state, return to login)
 *    - Hard logout (native restart)
 */

// ============================================================================
// APPLICATION STATE
// ============================================================================

const AppState = {
    cordovaReady: false,
    currentUser: null,
    ssoToken: null,
    currentRoute: '/'
};

// ============================================================================
// INITIALIZATION
// ============================================================================

/**
 * Main entry point - Wait for Cordova deviceready
 */
document.addEventListener('deviceready', onDeviceReady, false);

/**
 * Called when Cordova is fully initialized
 * This is the CRITICAL synchronization point
 */
function onDeviceReady() {
    console.log('[Cordova] deviceready fired!');
    console.log('Running cordova-' + cordova.platformId + '@' + cordova.version);
    
    // Update state
    AppState.cordovaReady = true;
    updateDebugInfo();
    
    // CRITICAL: Notify native code that Cordova is ready
    // This allows native code to start executing queued JavaScript commands
    notifyNativeDeviceReady();
    
    // Setup native bridge listeners
    setupNativeBridge();
    
    // Setup UI event listeners
    setupEventListeners();
    
    // Handle initial route
    handleRouteChange();
    
    // Listen for hash changes
    window.addEventListener('hashchange', handleRouteChange);
    
    console.log('[Cordova] Initialization complete');
}

/**
 * Notify native code that Cordova is ready
 * This unblocks any queued native→JS calls
 */
function notifyNativeDeviceReady() {
    try {
        if (window.NativeBridge && typeof window.NativeBridge.onDeviceReady === 'function') {
            window.NativeBridge.onDeviceReady();
            console.log('[Native Bridge] Notified native that deviceready fired');
        } else {
            console.warn('[Native Bridge] NativeBridge.onDeviceReady not available');
        }
    } catch (error) {
        console.error('[Native Bridge] Error notifying native:', error);
    }
}

// ============================================================================
// NATIVE BRIDGE - Receive calls from native code
// ============================================================================

/**
 * Setup listeners for native→JS communication
 */
function setupNativeBridge() {
    // Listen for SSO login events from native
    window.addEventListener('nativeSSOLogin', handleNativeSSOLogin);
    
    // Listen for user data from native
    window.addEventListener('nativeUserData', handleNativeUserData);
    
    console.log('[Native Bridge] Event listeners registered');
}

/**
 * Handle SSO login triggered by native code
 * Called after successful native login
 */
window.handleSSOLogin = function(token) {
    console.log('[SSO] Native SSO login received');
    console.log('[SSO] Token:', token);
    
    // Store token
    AppState.ssoToken = token;
    
    // Perform SSO authentication
    performSSOAuthentication(token);
};

/**
 * Handle SSO login via CustomEvent
 */
function handleNativeSSOLogin(event) {
    const { token } = event.detail;
    console.log('[SSO] CustomEvent received with token');
    
    if (token) {
        window.handleSSOLogin(token);
    }
}

/**
 * Handle user data from native
 */
function handleNativeUserData(event) {
    const userData = event.detail;
    console.log('[User Data] Received from native:', userData);
    
    // Store user data
    AppState.currentUser = userData;
    
    // Update UI
    updateUserInfo(userData);
}

/**
 * Perform SSO authentication
 */
function performSSOAuthentication(token) {
    // Show SSO loading state
    showState('sso-login');
    
    console.log('[SSO] Authenticating with token...');
    
    // Simulate SSO authentication (replace with your actual API call)
    setTimeout(() => {
        console.log('[SSO] Authentication successful');
        
        // Navigate to dashboard
        window.location.hash = '#dashboard';
        
        // Show dashboard
        showState('dashboard');
        
        // Load user data if not already present
        if (!AppState.currentUser && window.nativeUserData) {
            AppState.currentUser = window.nativeUserData;
            updateUserInfo(window.nativeUserData);
        }
        
        updateDebugInfo();
    }, 1000);
}

// ============================================================================
// ROUTING
// ============================================================================

/**
 * Handle route changes (hash-based routing)
 */
function handleRouteChange() {
    const hash = window.location.hash.slice(1) || '/';
    AppState.currentRoute = hash;
    
    console.log('[Router] Route changed to:', hash);
    
    // Route to appropriate handler
    switch (hash) {
        case 'ssoLogin':
            // SSO login flow - triggered by native after successful login
            console.log('[Router] Handling SSO login route');
            showState('sso-login');
            
            // Wait for token from native
            // If token already set, proceed
            if (AppState.ssoToken) {
                performSSOAuthentication(AppState.ssoToken);
            }
            break;
            
        case 'dashboard':
            console.log('[Router] Showing dashboard');
            showState('dashboard');
            updateUserInfo(AppState.currentUser || window.nativeUserData);
            break;
            
        default:
            // Default route
            console.log('[Router] Default route');
            showState('dashboard');
            break;
    }
    
    updateDebugInfo();
}

// ============================================================================
// UI MANAGEMENT
// ============================================================================

/**
 * Show specific application state
 */
function showState(stateName) {
    const states = ['loading', 'sso-login', 'dashboard'];
    
    states.forEach(state => {
        const element = document.getElementById(`${state}-state`);
        if (element) {
            element.style.display = (state === stateName) ? 'block' : 'none';
        }
    });
    
    console.log('[UI] Showing state:', stateName);
}

/**
 * Update user information in UI
 */
function updateUserInfo(userData) {
    if (!userData) {
        console.log('[UI] No user data to display');
        return;
    }
    
    const nameEl = document.getElementById('user-name');
    const emailEl = document.getElementById('user-email');
    
    if (nameEl) nameEl.textContent = userData.displayName || userData.username || 'Unknown';
    if (emailEl) emailEl.textContent = userData.email || 'N/A';
    
    console.log('[UI] User info updated');
}

/**
 * Update debug information
 */
function updateDebugInfo() {
    const cordovaReadyEl = document.getElementById('cordova-ready');
    const currentRouteEl = document.getElementById('current-route');
    const ssoTokenEl = document.getElementById('sso-token');
    
    if (cordovaReadyEl) {
        cordovaReadyEl.textContent = AppState.cordovaReady ? 'Yes' : 'No';
        cordovaReadyEl.style.color = AppState.cordovaReady ? 'green' : 'red';
    }
    
    if (currentRouteEl) {
        currentRouteEl.textContent = AppState.currentRoute;
    }
    
    if (ssoTokenEl) {
        ssoTokenEl.textContent = AppState.ssoToken ? 
            AppState.ssoToken.substring(0, 20) + '...' : 
            'Not set';
    }
}

/**
 * Setup UI event listeners
 */
function setupEventListeners() {
    // Logout button
    const logoutBtn = document.getElementById('btn-logout');
    if (logoutBtn) {
        logoutBtn.addEventListener('click', handleLogout);
    }
    
    // Refresh button
    const refreshBtn = document.getElementById('btn-refresh');
    if (refreshBtn) {
        refreshBtn.addEventListener('click', handleRefresh);
    }
    
    console.log('[UI] Event listeners setup complete');
}

// ============================================================================
// USER ACTIONS
// ============================================================================

/**
 * Handle logout
 */
function handleLogout() {
    console.log('[Logout] User requested logout');
    
    // Option 1: Soft logout (clear JS state, native shows login)
    handleSoftLogout();
    
    // Option 2: Hard logout (restart app)
    // Uncomment to use hard logout instead:
    // handleHardLogout();
}

/**
 * Soft logout - Clear state and notify native
 */
function handleSoftLogout() {
    console.log('[Logout] Performing soft logout');
    
    // Clear application state
    AppState.currentUser = null;
    AppState.ssoToken = null;
    AppState.currentRoute = '/';
    
    // Clear storage
    if (window.localStorage) {
        localStorage.clear();
    }
    if (window.sessionStorage) {
        sessionStorage.clear();
    }
    
    // Reset hash
    window.location.hash = '';
    
    // Notify native code to handle logout
    try {
        if (window.NativeBridge && typeof window.NativeBridge.logout === 'function') {
            window.NativeBridge.logout(false); // false = soft logout
            console.log('[Logout] Notified native code');
        }
    } catch (error) {
        console.error('[Logout] Error notifying native:', error);
    }
}

/**
 * Hard logout - Restart entire app
 */
function handleHardLogout() {
    console.log('[Logout] Performing hard logout (app restart)');
    
    try {
        if (window.NativeBridge && typeof window.NativeBridge.logout === 'function') {
            window.NativeBridge.logout(true); // true = hard logout (restart app)
        }
    } catch (error) {
        console.error('[Logout] Error performing hard logout:', error);
    }
}

/**
 * Handle refresh action
 */
function handleRefresh() {
    console.log('[Action] Refresh requested');
    
    // Reload user data or refresh dashboard content
    // Example: Call your API to fetch latest data
    
    alert('Dashboard refreshed!');
}

/**
 * Global logout handler (can be called from anywhere)
 */
window.handleLogout = handleSoftLogout;

// ============================================================================
// UTILITY FUNCTIONS
// ============================================================================

/**
 * Log to native console (useful for debugging)
 */
function logToNative(message) {
    try {
        if (window.NativeBridge && typeof window.NativeBridge.logToNative === 'function') {
            window.NativeBridge.logToNative(message);
        }
    } catch (error) {
        console.error('[Native] Error logging to native:', error);
    }
}

// Export for debugging
window.AppState = AppState;
window.logToNative = logToNative;

console.log('[App] JavaScript loaded and ready');
