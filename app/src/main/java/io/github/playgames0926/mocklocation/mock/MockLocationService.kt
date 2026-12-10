package io.github.playgames0926.mocklocation.mock

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.LocationManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.location.LocationServices
import io.github.playgames0926.mocklocation.MainActivity
import io.github.playgames0926.mocklocation.R
import io.github.playgames0926.mocklocation.coordinate.Coordinate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Foreground service that pushes the target coordinate to every sink once per second,
 * so the location holds while the app is in the background or the screen is off.
 */
class MockLocationService : LifecycleService() {

    private var sinks: List<MockLocationSink> = emptyList()
    private var pushJob: Job? = null

    private var target: Coordinate? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START -> handleStart(intent)
            ACTION_STOP -> stopMocking(MockLocationStatus.Idle)
        }
        return START_NOT_STICKY
    }

    private fun handleStart(intent: Intent) {
        val coordinate = Coordinate(
            intent.getDoubleExtra(EXTRA_LATITUDE, 0.0),
            intent.getDoubleExtra(EXTRA_LONGITUDE, 0.0),
        )
        target = coordinate
        try {
            startForegroundWithNotification(coordinate)
        } catch (exception: SecurityException) {
            // [推論] Per the Android 14 foreground service type docs: a location service without location permission is refused.
            stopMocking(MockLocationStatus.Failed(exception.message ?: exception.javaClass.simpleName))
            return
        } catch (exception: IllegalStateException) {
            // [推論] Per the Android 12 background start docs: ForegroundServiceStartNotAllowedException, an IllegalStateException.
            stopMocking(MockLocationStatus.Failed(exception.message ?: exception.javaClass.simpleName))
            return
        }

        // Already running: the loop picks up the new target on its next tick.
        if (pushJob?.isActive == true) {
            MockLocationStatusHolder.update(MockLocationStatus.Running(coordinate))
            return
        }

        // Checked again here: permission or the mock app selection can change between start() and this call.
        val missingRequirement = findMissingRequirement(this)
        if (missingRequirement != null) {
            stopMocking(MockLocationStatus.Failed(missingRequirement))
            return
        }
        sinks = createSinks()
        // A fresh run starts unpushed, so a leftover value cannot stand in for this run's first push.
        MockLocationStatusHolder.updateLastPushed(null)
        pushJob = lifecycleScope.launch { runPushLoop() }
    }

    private suspend fun runPushLoop() {
        var currentSinkName = ""
        try {
            for (sink in sinks) {
                currentSinkName = sink.name
                sink.start()
            }
            while (true) {
                val coordinate = target ?: break
                MockLocationStatusHolder.update(MockLocationStatus.Running(coordinate))
                for (sink in sinks) {
                    currentSinkName = sink.name
                    sink.push(coordinate)
                }
                MockLocationStatusHolder.updateLastPushed(coordinate)
                delay(PUSH_INTERVAL_MILLISECONDS)
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            stopMocking(MockLocationStatus.Failed("$currentSinkName: ${exception.message ?: exception.javaClass.simpleName}"))
        }
    }

    private fun createSinks(): List<MockLocationSink> {
        val locationManager = getSystemService(LocationManager::class.java)
        return listOf(
            LocationManagerSink(locationManager, LocationManager.GPS_PROVIDER),
            LocationManagerSink(locationManager, LocationManager.NETWORK_PROVIDER),
            FusedLocationSink(LocationServices.getFusedLocationProviderClient(this)),
        )
    }

    private fun stopMocking(finalStatus: MockLocationStatus) {
        pushJob?.cancel()
        pushJob = null
        target = null
        MockLocationStatusHolder.updateLastPushed(null)
        val cleanupFailure = stopSinks()
        sinks = emptyList()
        MockLocationStatusHolder.update(cleanupFailure ?: finalStatus)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** Stops every sink even if one fails, so no provider is left stuck on the fake location. */
    private fun stopSinks(): MockLocationStatus.Failed? {
        val failures = sinks.mapNotNull { sink ->
            try {
                sink.stop()
                null
            } catch (exception: RuntimeException) {
                "${sink.name}: ${exception.message ?: exception.javaClass.simpleName}"
            }
        }
        if (failures.isEmpty()) return null
        return MockLocationStatus.Failed(getString(R.string.error_cleanup_failed, failures.joinToString("; ")))
    }

    override fun onDestroy() {
        if (sinks.isNotEmpty()) stopMocking(MockLocationStatus.Idle)
        super.onDestroy()
    }

    private fun startForegroundWithNotification(coordinate: Coordinate) {
        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.createNotificationChannel(
            NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        val foregroundServiceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(coordinate), foregroundServiceType)
    }

    private fun buildNotification(coordinate: Coordinate): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this,
            0,
            Intent(this, MockLocationService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(coordinate.toText())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(0, getString(R.string.action_stop), stopIntent)
            .build()
    }

    companion object {
        private const val ACTION_START = "io.github.playgames0926.mocklocation.action.START"
        private const val ACTION_STOP = "io.github.playgames0926.mocklocation.action.STOP"
        private const val EXTRA_LATITUDE = "latitude"
        private const val EXTRA_LONGITUDE = "longitude"
        private const val NOTIFICATION_CHANNEL_ID = "mock_location"
        private const val NOTIFICATION_ID = 1
        private const val PUSH_INTERVAL_MILLISECONDS = 1_000L

        /**
         * Starts mocking, or moves the target if mocking is already running.
         * Requirements are checked before startForegroundService, so the service is never started
         * only to fail its foreground start.
         */
        fun start(context: Context, coordinate: Coordinate) {
            val missingRequirement = findMissingRequirement(context)
            if (missingRequirement != null) {
                MockLocationStatusHolder.update(MockLocationStatus.Failed(missingRequirement))
                return
            }
            val intent = Intent(context, MockLocationService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_LATITUDE, coordinate.latitude)
                .putExtra(EXTRA_LONGITUDE, coordinate.longitude)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, MockLocationService::class.java).setAction(ACTION_STOP))
        }

        private fun findMissingRequirement(context: Context): String? {
            val hasLocationPermission =
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED
            if (!hasLocationPermission) return context.getString(R.string.error_location_permission_missing)
            if (!MockLocationPermission.isSelectedAsMockApp(context)) return context.getString(R.string.error_not_mock_app)
            return null
        }
    }
}
