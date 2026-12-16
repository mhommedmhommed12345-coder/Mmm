package com.example.system.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.domain.model.LocationConfig
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class CitySearchResult(
    val cityName: String,
    val countryName: String,
    val countryCode: String,
    val latitude: Double,
    val longitude: Double,
)

class LocationTracker(private val context: Context) {

    fun hasLocationPermission(): Boolean {
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        return coarse || fine
    }

    /**
     * Detects the user's current geographic coordinates using low-battery balanced accuracy,
     * falling back cleanly to last known Fused/LocationManager locations when indoors or offline.
     */
    @SuppressLint("MissingPermission")
    suspend fun detectCurrentLocation(): Result<LocationConfig> {
        if (!hasLocationPermission()) {
            return Result.failure(SecurityException("صلاحية الموقع الجغرافي غير ممنوحة"))
        }

        val androidLocation = fetchFreshFusedLocation()
            ?: fetchLastFusedLocation()
            ?: fetchLocationManagerFallback()
            ?: return Result.failure(
                IllegalStateException("تعذر تحديد موقعك حالياً. تأكد من تفعيل خدمة الموقع (GPS) أو ابحث عن مدينتك يدوياً."),
            )

        val resolved = reverseGeocode(androidLocation.latitude, androidLocation.longitude)
        val config = LocationConfig(
            latitude = androidLocation.latitude,
            longitude = androidLocation.longitude,
            cityName = resolved.first,
            countryName = resolved.second,
            countryCode = resolved.third,
            timeZoneId = TimeZone.getDefault().id,
            isAutoDetected = true,
            lastUpdatedMillis = System.currentTimeMillis(),
        )
        return Result.success(config)
    }

    /**
     * Checks whether the device moved significantly (> 5 km) from [previous] location, indicating
     * the user traveled to another city.
     */
    fun hasMovedToNewCity(previous: LocationConfig, current: LocationConfig): Boolean {
        val prevLat = previous.latitude ?: return true
        val prevLon = previous.longitude ?: return true
        val curLat = current.latitude ?: return false
        val curLon = current.longitude ?: return false

        val results = FloatArray(1)
        Location.distanceBetween(prevLat, prevLon, curLat, curLon, results)
        return results[0] >= CITY_CHANGE_DISTANCE_METERS
    }

    /**
     * Searches any city worldwide using Android Geocoder (requires internet when querying new names).
     */
    suspend fun searchCities(query: String): Result<List<CitySearchResult>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext Result.success(emptyList())
        if (!Geocoder.isPresent()) {
            return@withContext Result.failure(IllegalStateException("خدمة البحث عن المدن غير متوفرة على هذا الجهاز"))
        }

        try {
            val geocoder = Geocoder(context, Locale("ar"))
            val addresses = queryFromLocationName(geocoder, trimmed, 6)
            val mapped = addresses.mapNotNull { addr ->
                if (!addr.hasLatitude() || !addr.hasLongitude()) return@mapNotNull null
                val city = addr.locality
                    ?: addr.subAdminArea
                    ?: addr.adminArea
                    ?: addr.featureName
                    ?: trimmed
                CitySearchResult(
                    cityName = city,
                    countryName = addr.countryName ?: "",
                    countryCode = addr.countryCode ?: "",
                    latitude = addr.latitude,
                    longitude = addr.longitude,
                )
            }.distinctBy { "${it.cityName}_${it.countryName}" }
            Result.success(mapped)
        } catch (e: Exception) {
            Result.failure(IllegalStateException("تعذر البحث عن المدينة. تحقق من الاتصال بالإنترنت أو أدخل الإحداثيات."))
        }
    }

    suspend fun reverseGeocode(lat: Double, lon: Double): Triple<String, String, String> =
        withContext(Dispatchers.IO) {
            if (!Geocoder.isPresent()) return@withContext Triple("", "", "")
            try {
                val geocoder = Geocoder(context, Locale("ar"))
                val addresses = queryFromCoordinates(geocoder, lat, lon)
                val addr = addresses.firstOrNull() ?: return@withContext Triple("", "", "")
                val city = addr.locality
                    ?: addr.subAdminArea
                    ?: addr.adminArea
                    ?: addr.featureName
                    ?: ""
                val country = addr.countryName ?: ""
                val countryCode = addr.countryCode ?: ""
                Triple(city, country, countryCode)
            } catch (_: Exception) {
                Triple("", "", "")
            }
        }

    @SuppressLint("MissingPermission")
    private suspend fun fetchFreshFusedLocation(): Location? = withTimeoutOrNull(8_000L) {
        suspendCancellableCoroutine { cont ->
            val client = LocationServices.getFusedLocationProviderClient(context)
            val tokenSource = CancellationTokenSource()
            cont.invokeOnCancellation { tokenSource.cancel() }
            client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, tokenSource.token)
                .addOnSuccessListener { location -> if (cont.isActive) cont.resume(location) }
                .addOnFailureListener { if (cont.isActive) cont.resume(null) }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchLastFusedLocation(): Location? = withTimeoutOrNull(3_000L) {
        suspendCancellableCoroutine { cont ->
            val client = LocationServices.getFusedLocationProviderClient(context)
            client.lastLocation
                .addOnSuccessListener { location -> if (cont.isActive) cont.resume(location) }
                .addOnFailureListener { if (cont.isActive) cont.resume(null) }
        }
    }

    @SuppressLint("MissingPermission")
    private fun fetchLocationManagerFallback(): Location? {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = listOf(
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
        )
        return providers.mapNotNull { provider ->
            runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        }.maxByOrNull { it.time }
    }

    private suspend fun queryFromCoordinates(
        geocoder: Geocoder,
        lat: Double,
        lon: Double,
    ): List<Address> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            withTimeoutOrNull(4_000L) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(
                        lat,
                        lon,
                        1,
                        object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<Address>) {
                                if (cont.isActive) cont.resume(addresses)
                            }

                            override fun onError(errorMessage: String?) {
                                if (cont.isActive) cont.resume(emptyList())
                            }
                        },
                    )
                }
            } ?: emptyList()
        } else {
            @Suppress("DEPRECATION")
            geocoder.getFromLocation(lat, lon, 1) ?: emptyList()
        }
    }

    private suspend fun queryFromLocationName(
        geocoder: Geocoder,
        query: String,
        maxResults: Int,
    ): List<Address> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            withTimeoutOrNull(5_000L) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocationName(
                        query,
                        maxResults,
                        object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<Address>) {
                                if (cont.isActive) cont.resume(addresses)
                            }

                            override fun onError(errorMessage: String?) {
                                if (cont.isActive) cont.resume(emptyList())
                            }
                        },
                    )
                }
            } ?: emptyList()
        } else {
            @Suppress("DEPRECATION")
            geocoder.getFromLocationName(query, maxResults) ?: emptyList()
        }
    }

    companion object {
        const val CITY_CHANGE_DISTANCE_METERS = 5_000f
    }
}
