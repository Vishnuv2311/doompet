package dev.vishnuv.realitycheck.service

import android.app.*
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.lifecycle.*
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import coil.compose.AsyncImage
import dagger.hilt.android.AndroidEntryPoint
import dev.vishnuv.realitycheck.MainActivity
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.data.model.TrackedApp
import dev.vishnuv.realitycheck.data.repository.TrackedAppRepository
import dev.vishnuv.realitycheck.ui.theme.RealityCheckTheme
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import java.util.*
import javax.inject.Inject

@AndroidEntryPoint
class UsageTrackerService : Service() {

    @Inject
    lateinit var repository: TrackedAppRepository

    private val serviceScope = CoroutineScope(Dispatchers.Main + Job())
    private var trackingJob: Job? = null
    
    private lateinit var windowManager: WindowManager
    private var overlayView: ComposeView? = null
    private var currentOverlayPackage: String? = null

    private var usageTracker = ForegroundUsageTracker()
    private var lastEventQueryTime = 0L

    companion object {
        private const val TAG = "UsageTrackerService"
        private const val CHANNEL_ID = "UsageTrackerChannel"
        private const val NOTIFICATION_ID = 1
        private const val CHECK_INTERVAL_MS = 3000L

        fun start(context: Context) {
            val intent = Intent(context, UsageTrackerService::class.java)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                // Background start can be refused (Android 12+) unless battery optimization is off
                Log.e(TAG, "Failed to start service", e)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()

        val notification = createNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            // A sticky restart from the background may not be allowed to go foreground; stop instead of crashing
            Log.e(TAG, "Failed to enter foreground", e)
            stopSelf()
            return
        }

        startTracking()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    private fun startTracking() {
        trackingJob?.cancel()
        trackingJob = serviceScope.launch {
            while (isActive) {
                try {
                    checkUsage()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // One bad tick must not kill the whole service
                    Log.e(TAG, "Usage check failed", e)
                }
                delay(CHECK_INTERVAL_MS)
            }
        }
    }

    private suspend fun checkUsage() {
        val usageStatsManager = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        updateUsageTracker(usageStatsManager, now)

        val currentAppPackage = usageTracker.foregroundPackage ?: return
        
        // Don't block our own app or system UI
        if (currentAppPackage == packageName || currentAppPackage == "com.android.systemui") {
            hideOverlay()
            return
        }

        val trackedApps = repository.getAllTrackedApps().first()
        val trackedApp = trackedApps.find { it.packageName == currentAppPackage && it.isTrackingEnabled }

        if (trackedApp != null) {
            val timeSpentMillis = usageTracker.usageMillis(currentAppPackage, now)

            if (timeSpentMillis >= trackedApp.limitMinutes * 60_000L) {
                showOverlay(trackedApp)
            } else {
                hideOverlay()
            }
        } else {
            hideOverlay()
        }
    }

    // Feeds only the events since the last tick, so the foreground app is known no matter how long it has been open
    private fun updateUsageTracker(usageStatsManager: UsageStatsManager, now: Long) {
        val dayStart = getStartOfDay(now)
        if (dayStart != usageTracker.dayStart) {
            if (lastEventQueryTime != 0L && dayStart > usageTracker.dayStart && lastEventQueryTime <= dayStart) {
                readEvents(usageStatsManager, lastEventQueryTime, dayStart)
            } else {
                // First run or the clock moved backwards: rebuild from midnight
                usageTracker = ForegroundUsageTracker()
            }
            usageTracker.startDay(dayStart)
            lastEventQueryTime = dayStart
        }
        readEvents(usageStatsManager, lastEventQueryTime, now)
        lastEventQueryTime = now
    }

    private fun readEvents(usageStatsManager: UsageStatsManager, startTime: Long, endTime: Long) {
        if (endTime <= startTime) return
        val usageEvents = usageStatsManager.queryEvents(startTime, endTime) ?: return
        val event = UsageEvents.Event()
        while (usageEvents.hasNextEvent()) {
            usageEvents.getNextEvent(event)
            usageTracker.onEvent(event.eventType, event.packageName, event.className, event.timeStamp)
        }
    }

    private fun getStartOfDay(now: Long): Long {
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = now
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    private fun showOverlay(trackedApp: TrackedApp) {
        if (currentOverlayPackage == trackedApp.packageName) return

        serviceScope.launch(Dispatchers.Main) {
            hideOverlay() // Ensure any previous overlay is removed
            
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or 
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.CENTER
            }

            val view = ComposeView(this@UsageTrackerService).apply {
                setContent {
                    RealityCheckTheme {
                        OverlayContent(
                            trackedApp = trackedApp,
                            onDismiss = {
                                hideOverlay()
                                // Navigate to home or our app
                                val intent = Intent(Intent.ACTION_MAIN).apply {
                                    addCategory(Intent.CATEGORY_HOME)
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                }
                                startActivity(intent)
                            }
                        )
                    }
                }
            }

            // Needed for ComposeView in Service
            val lifecycleOwner = MyLifecycleOwner()
            lifecycleOwner.performRestore(null)
            lifecycleOwner.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
            lifecycleOwner.handleLifecycleEvent(Lifecycle.Event.ON_START)
            lifecycleOwner.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
            
            view.setViewTreeLifecycleOwner(lifecycleOwner)
            // Manual tag setting for SavedStateRegistryOwner using R.id directly
            view.setTag(androidx.savedstate.R.id.view_tree_saved_state_registry_owner, lifecycleOwner)
            
            try {
                windowManager.addView(view, params)
                overlayView = view
                currentOverlayPackage = trackedApp.packageName
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun hideOverlay() {
        overlayView?.let {
            try {
                windowManager.removeView(it)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        overlayView = null
        currentOverlayPackage = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                CHANNEL_ID,
                "Usage Tracker Service Channel",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(serviceChannel)
        }
    }

    private fun createNotification(): Notification {
        val notificationIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, notificationIntent,
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.service_notification_title))
            .setContentText(getString(R.string.service_notification_desc))
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        serviceScope.cancel()
        hideOverlay()
        super.onDestroy()
    }
}

@Composable
fun OverlayContent(trackedApp: TrackedApp, onDismiss: () -> Unit) {
    // Outer box dims the background and centers the overlay content
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f)), // Dim the underlying app slightly
        contentAlignment = Alignment.Center
    ) {
        // Inner Card takes 90% of the screen
        Card(
            modifier = Modifier.fillMaxSize(0.9f),
            shape = MaterialTheme.shapes.extraLarge,
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                if (trackedApp.imageUri != null) {
                    AsyncImage(
                        model = trackedApp.imageUri,
                        contentDescription = "Motivational Overlay",
                        modifier = Modifier
                            .fillMaxSize()
                            // Keep the button area clean by padding the image at the bottom
                            .padding(bottom = 100.dp),
                        // Fit makes sure the entire image is visible, preventing clipping and distortion
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = stringResource(R.string.reality_check_overlay_title),
                                style = MaterialTheme.typography.displayMedium,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            Text(
                                text = stringResource(R.string.exceeded_limit_msg, trackedApp.packageName),
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(32.dp))

                            Text(
                                text = trackedApp.motivationalText.ifEmpty { "Time to take a break!" },
                                style = MaterialTheme.typography.headlineSmall,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
                
                // Always show the dismiss button at the bottom
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(32.dp)
                        .height(56.dp),
                    shape = MaterialTheme.shapes.large
                ) {
                    Text(stringResource(R.string.take_a_break_button))
                }
            }
        }
    }
}

// Custom LifecycleOwner for ComposeView in Service
class MyLifecycleOwner : LifecycleOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry: LifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    fun handleLifecycleEvent(event: Lifecycle.Event) {
        lifecycleRegistry.handleLifecycleEvent(event)
    }

    fun performRestore(savedState: android.os.Bundle?) {
        savedStateRegistryController.performRestore(savedState)
    }
}
