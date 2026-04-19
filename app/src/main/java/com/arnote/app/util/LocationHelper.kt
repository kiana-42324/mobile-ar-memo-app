package com.arnote.app.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

data class LatLng(val lat: Double, val lng: Double)

@Singleton
class LocationHelper @Inject constructor(
    @ApplicationContext private val appContext: Context,
) {
    private val fused = LocationServices.getFusedLocationProviderClient(appContext)

    fun hasFineLocation(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Returns current device location or null if unavailable. Caller is responsible
     * for requesting [Manifest.permission.ACCESS_FINE_LOCATION] first.
     */
    @SuppressLint("MissingPermission")
    suspend fun getCurrentLatLng(): LatLng? {
        if (!hasFineLocation()) return null
        val loc = fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).await()
            ?: fused.lastLocation.await()
            ?: return null
        return LatLng(loc.latitude, loc.longitude)
    }
}
