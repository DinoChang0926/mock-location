package io.github.playgames0926.mocklocation.mock

import android.annotation.SuppressLint
import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Build
import android.os.SystemClock
import com.google.android.gms.location.FusedLocationProviderClient
import io.github.playgames0926.mocklocation.coordinate.Coordinate
import kotlinx.coroutines.tasks.await

/** One place the system reads locations from; the service feeds the same target to every sink. */
interface MockLocationSink {
    val name: String

    suspend fun start()

    suspend fun push(coordinate: Coordinate)

    /** Synchronous so it can run from Service.onDestroy, after coroutines are gone. */
    fun stop()
}

private const val MOCK_ACCURACY_METERS = 3f

/** time and elapsedRealtimeNanos are set because Location.isComplete() requires them; [推論] the system drops incomplete mock locations, to confirm on a device. */
private fun createLocation(provider: String, coordinate: Coordinate): Location =
    Location(provider).apply {
        latitude = coordinate.latitude
        longitude = coordinate.longitude
        accuracy = MOCK_ACCURACY_METERS
        time = System.currentTimeMillis()
        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
    }

class LocationManagerSink(
    private val locationManager: LocationManager,
    private val provider: String,
) : MockLocationSink {

    override val name: String = provider

    private var isProviderAdded = false

    override suspend fun start() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val properties = ProviderProperties.Builder()
                .setHasAltitudeSupport(true)
                .setHasSpeedSupport(true)
                .setHasBearingSupport(true)
                .setPowerUsage(ProviderProperties.POWER_USAGE_LOW)
                .setAccuracy(ProviderProperties.ACCURACY_FINE)
                .build()
            locationManager.addTestProvider(provider, properties)
        } else {
            addTestProviderBeforeAndroid12()
        }
        isProviderAdded = true
        locationManager.setTestProviderEnabled(provider, true)
    }

    // ProviderProperties does not exist before Android 12. The newer SDK annotates this old signature with
    // ProviderProperties constants; Criteria.POWER_LOW and Criteria.ACCURACY_FINE are what this signature took originally.
    @SuppressLint("WrongConstant")
    @Suppress("DEPRECATION")
    private fun addTestProviderBeforeAndroid12() {
        locationManager.addTestProvider(
            provider,
            false, // requiresNetwork
            false, // requiresSatellite
            false, // requiresCell
            false, // hasMonetaryCost
            true, // supportsAltitude
            true, // supportsSpeed
            true, // supportsBearing
            Criteria.POWER_LOW,
            Criteria.ACCURACY_FINE,
        )
    }

    override suspend fun push(coordinate: Coordinate) {
        locationManager.setTestProviderLocation(provider, createLocation(provider, coordinate))
    }

    override fun stop() {
        if (!isProviderAdded) return
        // Removing the test provider is meant to hand the provider back to real positioning ([推論] to confirm on a device).
        locationManager.removeTestProvider(provider)
        isProviderAdded = false
    }
}

@SuppressLint("MissingPermission") // MockLocationService checks location permission before starting sinks.
class FusedLocationSink(
    private val client: FusedLocationProviderClient,
) : MockLocationSink {

    override val name: String = FUSED_PROVIDER

    private var isMockModeEnabled = false

    override suspend fun start() {
        // Set before awaiting: if stop() runs while this is still pending, it must still switch mock mode off.
        isMockModeEnabled = true
        client.setMockMode(true).await()
    }

    override suspend fun push(coordinate: Coordinate) {
        client.setMockLocation(createLocation(FUSED_PROVIDER, coordinate)).await()
    }

    override fun stop() {
        if (!isMockModeEnabled) return
        // Not awaited so it can run from onDestroy. [推論] Play services still applies it after the service is gone, to confirm on a device.
        client.setMockMode(false)
        isMockModeEnabled = false
    }

    private companion object {
        const val FUSED_PROVIDER = "fused"
    }
}
