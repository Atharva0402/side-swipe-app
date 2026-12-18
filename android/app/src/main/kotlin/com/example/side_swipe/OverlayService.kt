package com.example.side_swipe

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.core.app.NotificationCompat
import kotlin.math.abs

/**
 * Foreground service that renders a thin horizontal overlay strip near the bottom of the screen.
 * Swiping left or right on the strip triggers the Recent Apps global action.
 */
class OverlayService : Service() {

    companion object {
        private const val TAG = "OverlayService"
        const val ACTION_START = "com.example.side_swipe.action.START"
        const val ACTION_STOP = "com.example.side_swipe.action.STOP"

        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "side_swipe_overlay_channel"

        // Tunable gesture thresholds (in density-independent pixels)
        private const val OVERLAY_HEIGHT_DP = 32f
        private const val SWIPE_THRESHOLD_DP = 35f
        private const val SWIPE_VELOCITY_THRESHOLD_DP = 120f

        @Volatile
        var isRunning: Boolean = false
            private set
    }

    private var windowManager: WindowManager? = null
    private var overlayLayout: FrameLayout? = null
    private var isViewAttached = false

    private val pollHandler = Handler(Looper.getMainLooper())
    private val pollRunnable = object : Runnable {
        override fun run() {
            if (isRunning) {
                AppTracker.updateFromUsageStats(applicationContext)
                pollHandler.postDelayed(this, 1000)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "OverlayService onCreate")
        windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START
        Log.i(TAG, "OverlayService onStartCommand action: $action")

        if (action == ACTION_STOP) {
            stopOverlay()
            stopSelf()
            return START_NOT_STICKY
        }

        // Start as foreground service with persistent notification
        startForegroundNotification()
        isRunning = true

        // Start background polling of UsageStats
        pollHandler.removeCallbacks(pollRunnable)
        pollHandler.post(pollRunnable)

        // Add or ensure overlay window is attached
        showOverlay()

        return START_STICKY
    }

    private fun startForegroundNotification() {
        createNotificationChannel()

        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            this.flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val pendingIntent = if (launchIntent != null) {
            PendingIntent.getActivity(
                this,
                0,
                launchIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        } else {
            null
        }

        val stopIntent = Intent(this, OverlayService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Side-Swipe Active")
            .setContentText("Swipe horizontally at the bottom to open Recent Apps")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, "Stop Service", stopPendingIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // Android 14+ (API 34) requires explicit foreground service type
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Side-Swipe Overlay Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows persistent status while bottom gesture overlay is active"
                setShowBadge(false)
            }
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager?.createNotificationChannel(channel)
        }
    }

    private fun showOverlay() {
        if (isViewAttached || windowManager == null) return

        val density = resources.displayMetrics.density
        val heightPx = (OVERLAY_HEIGHT_DP * density).toInt()
        val swipeThresholdPx = SWIPE_THRESHOLD_DP * density
        val swipeVelocityThresholdPx = SWIPE_VELOCITY_THRESHOLD_DP * density

        // Root container: thin transparent view, full width at bottom of screen
        val container = FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
        }

        // Subtle centered gesture indicator pill (48dp x 3dp, translucent white/gray)
        val indicatorPill = View(this).apply {
            val pillWidthPx = (48 * density).toInt()
            val pillHeightPx = (3 * density).toInt()
            layoutParams = FrameLayout.LayoutParams(pillWidthPx, pillHeightPx).apply {
                gravity = Gravity.CENTER
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = pillHeightPx / 2f
                setColor(0x55FFFFFF) // Subtle semi-transparent white
            }
        }
        container.addView(indicatorPill)

        // Setup GestureDetector to detect horizontal flings only
        val gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean {
                // Must return true to receive subsequent gesture events (scroll, fling)
                return true
            }

            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float
            ): Boolean {
                if (e1 == null) return false

                val deltaX = e2.x - e1.x
                val deltaY = e2.y - e1.y

                val absDeltaX = abs(deltaX)
                val absDeltaY = abs(deltaY)
                val absVelocityX = abs(velocityX)

                // Must be predominantly horizontal swipe and exceed thresholds
                if (absDeltaX > absDeltaY && absDeltaX >= swipeThresholdPx && absVelocityX >= swipeVelocityThresholdPx) {
                    val direction = if (deltaX > 0) "RIGHT" else "LEFT"
                    Log.i(TAG, "Gesture detected: SWIPE $direction (deltaX=$deltaX, velocityX=$velocityX). Switching to previous app.")
                    
                    val switched = AppTracker.switchToPreviousApp(applicationContext)
                    if (!switched) {
                        Log.w(TAG, "Could not switch to previous app. Check permissions.")
                    }
                    return true
                }
                return false
            }
        })

        // OnTouchListener dispatches to gesture detector and consumes touch on the strip
        container.setOnTouchListener { _, event ->
            gestureDetector.onTouchEvent(event)
            // Return true to consume touches within this strip
            true
        }

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            heightPx,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM
        }

        try {
            windowManager?.addView(container, params)
            overlayLayout = container
            isViewAttached = true
            Log.i(TAG, "Overlay strip added to WindowManager successfully.")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to add overlay view to WindowManager", e)
        }
    }

    private fun stopOverlay() {
        pollHandler.removeCallbacks(pollRunnable)
        if (isViewAttached && overlayLayout != null) {
            try {
                windowManager?.removeView(overlayLayout)
                Log.i(TAG, "Overlay strip removed from WindowManager.")
            } catch (e: Exception) {
                Log.e(TAG, "Error removing overlay strip from WindowManager", e)
            }
            overlayLayout = null
            isViewAttached = false
        }
        isRunning = false
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.i(TAG, "OverlayService onDestroy")
        stopOverlay()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }
}
