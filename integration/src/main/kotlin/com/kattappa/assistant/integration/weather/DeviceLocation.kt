package com.kattappa.assistant.integration.weather

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.annotation.RequiresPermission
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executor
import kotlin.coroutines.resume

/** One coarse reading, only when the owner asks "use my location" and has allowed it. Never kept running. */
fun interface DeviceLocation {
    /** latitude, longitude; null when permission is missing, the phone has no fix, or location is off. */
    suspend fun coarse(): Pair<Double, Double>?
}

class AndroidDeviceLocation(private val context: Context) : DeviceLocation {

    override suspend fun coarse(): Pair<Double, Double>? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            return null
        }
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        return try {
            withTimeoutOrNull(FIX_TIMEOUT_MILLIS) { currentFix(manager) }?.let { it.latitude to it.longitude }
        } catch (_: SecurityException) {
            null // permission revoked between the check and the call
        } catch (_: IllegalArgumentException) {
            null // no provider on this phone
        }
    }

    /** Only called after the permission was checked in [coarse]; a revoked permission surfaces as SecurityException there. */
    @RequiresPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
    private suspend fun currentFix(manager: LocationManager): Location? {
        val provider = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.FUSED_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .firstOrNull { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
            ?: return runCatching { manager.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER) }.getOrNull()
        return suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            val direct = Executor { it.run() }
            manager.getCurrentLocation(provider, signal, direct) { continuation.resume(it) }
        }
    }

    private companion object {
        const val FIX_TIMEOUT_MILLIS = 10_000L
    }
}
