package com.example.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

import com.example.data.FormDropdownCatalogs
import com.example.data.IndiaLocationCatalog

data class CapturedGpsLocation(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val addressHint: String = "",
    val capturedAtMillis: Long = System.currentTimeMillis(),
    val country: String = "",
    val state: String = "",
    val district: String = "",
    val taluka: String = "",
    val village: String = "",
    val pinCode: String = ""
)

private data class ResolvedAddressParts(
    val hint: String = "",
    val country: String = "",
    val state: String = "",
    val district: String = "",
    val taluka: String = "",
    val village: String = "",
    val pinCode: String = ""
)

object LocationCaptureHelper {
    val LOCATION_PERMISSIONS: Array<String> = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION
    )

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun isLocationEnabled(context: Context): Boolean {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { manager.isLocationEnabled }.getOrDefault(false)
        } else {
            runCatching {
                manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                    manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            }.getOrDefault(false)
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun captureCurrentLocation(
        context: Context,
        timeoutMs: Long = 6_500L
    ): Result<CapturedGpsLocation> {
        if (!hasLocationPermission(context)) {
            return Result.failure(SecurityException("Location permission not granted. Allow GPS permission first."))
        }
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return Result.failure(IllegalStateException("Location service unavailable on this device"))

        if (!isLocationEnabled(context)) {
            return Result.failure(IllegalStateException("GPS / Device Location is turned OFF. Please enable Location in phone settings."))
        }

        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        ).filter { provider -> runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false) }

        var bestLastKnown: Location? = null
        for (provider in providers) {
            val loc = runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
            if (loc != null && (bestLastKnown == null || loc.time > bestLastKnown.time)) {
                bestLastKnown = loc
            }
        }

        val now = System.currentTimeMillis()
        val isRecentGoodFix = bestLastKnown != null &&
            (now - bestLastKnown.time) <= 25_000L &&
            bestLastKnown.accuracy <= 65f

        val resolvedLocation = if (isRecentGoodFix) {
            bestLastKnown
        } else {
            val activeProvider = when {
                LocationManager.GPS_PROVIDER in providers -> LocationManager.GPS_PROVIDER
                LocationManager.NETWORK_PROVIDER in providers -> LocationManager.NETWORK_PROVIDER
                else -> providers.firstOrNull()
            }
            val fresh = if (activeProvider != null) {
                withTimeoutOrNull(timeoutMs) {
                    requestSingleUpdate(manager, activeProvider)
                }
            } else null
            fresh ?: bestLastKnown
        } ?: return Result.failure(
            IllegalStateException("Unable to detect GPS coordinates yet. Move to an open area or ensure GPS/Internet is active.")
        )

        val parts = withContext(Dispatchers.IO) {
            resolveAddressParts(context, resolvedLocation.latitude, resolvedLocation.longitude)
        }

        return Result.success(
            CapturedGpsLocation(
                latitude = resolvedLocation.latitude,
                longitude = resolvedLocation.longitude,
                accuracyMeters = resolvedLocation.accuracy,
                addressHint = parts.hint,
                capturedAtMillis = resolvedLocation.time.takeIf { it > 0L } ?: System.currentTimeMillis(),
                country = parts.country,
                state = parts.state,
                district = parts.district,
                taluka = parts.taluka,
                village = parts.village,
                pinCode = parts.pinCode
            )
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestSingleUpdate(
        manager: LocationManager,
        provider: String
    ): Location? = suspendCancellableCoroutine { cont ->
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                runCatching { manager.removeUpdates(this) }
                if (cont.isActive) cont.resume(location)
            }

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }

        runCatching {
            manager.requestLocationUpdates(
                provider,
                0L,
                0f,
                listener,
                Looper.getMainLooper()
            )
        }.onFailure {
            if (cont.isActive) cont.resume(null)
        }

        cont.invokeOnCancellation {
            runCatching { manager.removeUpdates(listener) }
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveAddressParts(context: Context, lat: Double, lng: Double): ResolvedAddressParts {
        return runCatching {
            if (!Geocoder.isPresent()) return@runCatching ResolvedAddressParts()
            val geocoder = Geocoder(context, Locale.getDefault())
            val list = geocoder.getFromLocation(lat, lng, 1)
            val addr = list?.firstOrNull() ?: return@runCatching ResolvedAddressParts()

            val country = addr.countryName.orEmpty().trim().ifBlank { "India" }
            val rawState = addr.adminArea.orEmpty().trim()
            val normalizedState = FormDropdownCatalogs.toEnglishState(rawState).ifBlank { rawState }

            val rawSubAdmin = addr.subAdminArea.orEmpty()
                .replace(Regex("\\s*(District|Dist\\.?)$", RegexOption.IGNORE_CASE), "")
                .trim()
            val stateDistricts = IndiaLocationCatalog.districtsFor(normalizedState)
            val district = stateDistricts.firstOrNull {
                it.equals(rawSubAdmin, ignoreCase = true)
            } ?: rawSubAdmin

            val tehsils = IndiaLocationCatalog.tehsilsFor(district)
            val tehsilCandidates = listOfNotNull(
                addr.subLocality,
                addr.locality,
                addr.subAdminArea,
                addr.thoroughfare,
                addr.featureName
            ).map { it.trim() }.filter { it.isNotEmpty() }

            val matchedTaluka = tehsils.firstOrNull { tehsil ->
                tehsilCandidates.any { cand ->
                    cand.equals(tehsil, ignoreCase = true) || cand.contains(tehsil, ignoreCase = true)
                }
            }
            val taluka = (matchedTaluka ?: addr.subLocality.orEmpty().ifBlank { addr.locality.orEmpty() }).trim()
            val village = addr.locality.orEmpty()
                .ifBlank { addr.subLocality.orEmpty() }
                .ifBlank { addr.featureName.orEmpty() }
                .trim()
            val pinCode = addr.postalCode.orEmpty().filter { it.isDigit() }.take(6)

            val hint = listOfNotNull(
                addr.subLocality?.takeIf { it.isNotBlank() },
                addr.locality?.takeIf { it.isNotBlank() },
                addr.subAdminArea?.takeIf { it.isNotBlank() },
                addr.adminArea?.takeIf { it.isNotBlank() }
            ).distinct().joinToString(", ")

            ResolvedAddressParts(
                hint = hint,
                country = country,
                state = normalizedState,
                district = district,
                taluka = taluka,
                village = village,
                pinCode = pinCode
            )
        }.getOrDefault(ResolvedAddressParts())
    }
}
