package com.example.pogoda

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

sealed interface LocationResult {
    data class Success(val latitude: Double, val longitude: Double) : LocationResult
    data object ServicesDisabled : LocationResult
    data object Unavailable : LocationResult
}

object LocationHelper {
    private const val TAG = "WeatherLocation"

    val PERMISSIONS = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION
    )

    fun hasAnyLocationPermission(context: Context): Boolean =
        hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ||
                hasPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)

    private fun hasPermission(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(context: Context): LocationResult {
        val appContext = context.applicationContext
        val locationManager = appContext.getSystemService(LocationManager::class.java)

        if (!LocationManagerCompat.isLocationEnabled(locationManager)) {
            Log.d(TAG, "Uslugi lokalizacji sa wylaczone")
            return LocationResult.ServicesDisabled
        }
        if (!hasAnyLocationPermission(appContext)) {
            Log.d(TAG, "Brak uprawnienia do polozenia")
            return LocationResult.Unavailable
        }

        val provider = chooseProvider(appContext, locationManager)
        if (provider == null) {
            Log.d(TAG, "Brak wlaczonego dostawcy polozenia")
            return LocationResult.ServicesDisabled
        }
        Log.d(TAG, "Odczyt polozenia, dostawca: $provider")

        val location: Location? = try {
            suspendCancellableCoroutine { continuation ->
                val cancellationSignal = CancellationSignal()
                continuation.invokeOnCancellation { cancellationSignal.cancel() }
                LocationManagerCompat.getCurrentLocation(
                    locationManager,
                    provider,
                    cancellationSignal,
                    ContextCompat.getMainExecutor(appContext)
                ) { result -> continuation.resume(result) }
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "Odmowa dostepu do polozenia", e)
            null
        }

        return if (location == null) {
            Log.d(TAG, "Odczyt polozenia zwrocil wartosc pusta")
            LocationResult.Unavailable
        } else {
            Log.d(TAG, "Wspolrzedne: lat=${location.latitude}, lon=${location.longitude} (dokladnosc ${location.accuracy} m)")
            LocationResult.Success(location.latitude, location.longitude)
        }
    }

    private fun chooseProvider(context: Context, locationManager: LocationManager): String? {
        val hasFine = hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        val candidates = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            if (hasFine) add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }
        return candidates.firstOrNull { provider ->
            provider in locationManager.allProviders && locationManager.isProviderEnabled(provider)
        }
    }
}