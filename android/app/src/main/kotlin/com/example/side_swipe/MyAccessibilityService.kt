package com.example.side_swipe

import android.accessibilityservice.AccessibilityService
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import java.lang.ref.WeakReference

/**
 * Minimal AccessibilityService subclass that provides the ability to perform
 * the global Recent Apps action (GLOBAL_ACTION_RECENTS).
 */
class MyAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "MyAccessibilityService"
        private var instanceRef: WeakReference<MyAccessibilityService>? = null

        /**
         * Returns true if the service is currently connected and bound by the system.
         */
        fun isConnected(): Boolean {
            return instanceRef?.get() != null
        }

        /**
         * Triggers the Android "Recent Apps" global action.
         * Returns true if the action was successfully requested.
         */
        fun triggerRecents(): Boolean {
            val service = instanceRef?.get()
            return if (service != null) {
                val success = service.performGlobalAction(GLOBAL_ACTION_RECENTS)
                Log.d(TAG, "performGlobalAction(GLOBAL_ACTION_RECENTS) returned: $success")
                success
            } else {
                Log.w(TAG, "MyAccessibilityService instance is null. Is the service enabled in Accessibility settings?")
                false
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
        Log.i(TAG, "MyAccessibilityService connected successfully.")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString()
            if (!pkg.isNullOrEmpty()) {
                AppTracker.onAppForegrounded(this, pkg)
            }
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "MyAccessibilityService interrupted.")
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instanceRef?.get() === this) {
            instanceRef = null
        }
        Log.i(TAG, "MyAccessibilityService destroyed.")
    }
}
