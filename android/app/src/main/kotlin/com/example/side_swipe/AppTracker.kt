package com.example.side_swipe

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.util.Log

/**
 * Tracks the current and previous foreground applications using UsageStatsManager
 * and accessibility window state events.
 */
object AppTracker {
    private const val TAG = "AppTracker"

    @Volatile
    var currentApp: String? = null
        private set

    @Volatile
    var previousApp: String? = null
        private set

    private var homeLauncherPackage: String? = null

    /**
     * Checks if the app has been granted "Usage Access" (PACKAGE_USAGE_STATS).
     */
    fun checkUsagePermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /**
     * Called when a window or package change is detected.
     */
    fun onAppForegrounded(context: Context, packageName: String) {
        if (shouldIgnorePackage(context, packageName)) return

        synchronized(this) {
            if (currentApp != packageName) {
                if (currentApp != null) {
                    previousApp = currentApp
                }
                currentApp = packageName
                Log.d(TAG, "Foreground changed -> current: $currentApp, previous: $previousApp")
            }
        }
    }

    private fun shouldIgnorePackage(context: Context, packageName: String): Boolean {
        if (packageName == context.packageName) return true
        if (packageName == "com.android.systemui") return true
        if (packageName == getHomeLauncherPackage(context)) return true
        return false
    }

    private fun getHomeLauncherPackage(context: Context): String? {
        if (homeLauncherPackage != null) return homeLauncherPackage
        try {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val resolveInfo = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            homeLauncherPackage = resolveInfo?.activityInfo?.packageName
        } catch (e: Exception) {
            Log.w(TAG, "Error resolving home launcher package: ${e.message}")
        }
        return homeLauncherPackage
    }

    /**
     * Polls UsageStatsManager to extract recent foreground transitions.
     */
    fun updateFromUsageStats(context: Context) {
        if (!checkUsagePermission(context)) return

        try {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return
            val endTime = System.currentTimeMillis()
            val beginTime = endTime - (1000 * 60 * 15) // Look back 15 minutes
            val events = usm.queryEvents(beginTime, endTime)
            val event = UsageEvents.Event()

            var latestResumed: String? = null
            var priorResumed: String? = null

            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val type = event.eventType
                if (type == UsageEvents.Event.ACTIVITY_RESUMED ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && type == UsageEvents.Event.ACTIVITY_RESUMED) ||
                    type == UsageEvents.Event.MOVE_TO_FOREGROUND
                ) {
                    val pkg = event.packageName
                    if (pkg != null && !shouldIgnorePackage(context, pkg)) {
                        if (latestResumed != pkg) {
                            priorResumed = latestResumed
                            latestResumed = pkg
                        }
                    }
                }
            }

            synchronized(this) {
                if (latestResumed != null) {
                    if (currentApp != latestResumed) {
                        previousApp = currentApp ?: priorResumed
                        currentApp = latestResumed
                    } else if (previousApp == null && priorResumed != null) {
                        previousApp = priorResumed
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to query UsageStatsManager: ${e.message}")
        }
    }

    /**
     * Directly switches to the previously foregrounded application.
     * Falls back to Recent Apps if no previous app is recorded.
     */
    fun switchToPreviousApp(context: Context): Boolean {
        // Ensure state is updated before switching
        updateFromUsageStats(context)

        val targetPackage = synchronized(this) {
            if (!previousApp.isNullOrEmpty() && previousApp != currentApp) {
                previousApp
            } else {
                null
            }
        }

        if (targetPackage != null) {
            try {
                val launchIntent = context.packageManager.getLaunchIntentForPackage(targetPackage)
                if (launchIntent != null) {
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                    context.startActivity(launchIntent)
                    Log.i(TAG, "Switched to previous app: $targetPackage")

                    // Swap in stack so consecutive swipes toggle back and forth between the two apps
                    synchronized(this) {
                        val temp = currentApp
                        currentApp = targetPackage
                        previousApp = temp
                    }
                    return true
                } else {
                    Log.w(TAG, "No launch intent found for $targetPackage")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error launching $targetPackage", e)
            }
        }

        // Fallback: Trigger standard Recent Apps action
        Log.i(TAG, "No previous app to switch to, triggering GLOBAL_ACTION_RECENTS")
        return MyAccessibilityService.triggerRecents()
    }
}
