package com.chatnova.app.util

import android.annotation.SuppressLint
import android.content.Context
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

data class LatLng(val lat: Double, val lng: Double)

/**
 * One current-location reading from the phone. The caller must already hold the
 * location permission; without it the read fails with a message, nothing is sent.
 */
object DeviceLocation {

    @SuppressLint("MissingPermission")
    suspend fun current(context: Context): Result<LatLng> = try {
        val client = LocationServices.getFusedLocationProviderClient(context)
        val fix = client
            .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, CancellationTokenSource().token)
            .await()
        if (fix == null) {
            Result.failure(IllegalStateException("Location abhi nahi mili. GPS on karke dobara try karein."))
        } else {
            Result.success(LatLng(fix.latitude, fix.longitude))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: SecurityException) {
        Result.failure(IllegalStateException("Location ki permission chahiye."))
    } catch (e: Exception) {
        Result.failure(IllegalStateException("Location nahi mil paayi. Dobara try karein."))
    }
}
