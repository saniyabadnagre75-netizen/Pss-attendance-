package com.example.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.model.Shift
import com.example.data.model.SiteSettings
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class GpsReading(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double,
    val isMocked: Boolean,
    val capturedAtMillis: Long
)

sealed interface GpsCaptureResult {
    data class Success(val reading: GpsReading) : GpsCaptureResult
    data class Error(val message: String, val permissionMissing: Boolean = false) : GpsCaptureResult
}

data class GeofenceEvaluation(
    val withinGeofence: Boolean,
    val accuracyAcceptable: Boolean,
    val distanceMeters: Double,
    val statusCode: String,
    val message: String
)

object LocationHelper {

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun isLocationEnabled(context: Context): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }

    @SuppressLint("MissingPermission")
    suspend fun captureCurrentLocation(context: Context): GpsCaptureResult {
        if (!hasLocationPermission(context)) {
            return GpsCaptureResult.Error(
                "GPS location permission is required to verify your presence at Valsang PSS.",
                permissionMissing = true
            )
        }
        if (!isLocationEnabled(context)) {
            return GpsCaptureResult.Error(
                "Device GPS is turned off. Please enable Location Services and try again."
            )
        }

        val fusedClient = LocationServices.getFusedLocationProviderClient(context)
        val cts = CancellationTokenSource()

        return suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { cts.cancel() }
            try {
                fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                    .addOnSuccessListener { loc: Location? ->
                        if (loc != null) {
                            val mocked = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                loc.isMock
                            } else {
                                @Suppress("DEPRECATION")
                                loc.isFromMockProvider
                            }
                            cont.resume(
                                GpsCaptureResult.Success(
                                    GpsReading(
                                        latitude = loc.latitude,
                                        longitude = loc.longitude,
                                        accuracyMeters = loc.accuracy.toDouble(),
                                        isMocked = mocked,
                                        capturedAtMillis = loc.time
                                    )
                                )
                            )
                        } else {
                            // Try lastLocation only as a clear diagnostic check
                            cont.resume(
                                GpsCaptureResult.Error(
                                    "Unable to obtain a fresh GPS fix. Move to an open area with clear sky view and retry."
                                )
                            )
                        }
                    }
                    .addOnFailureListener { e ->
                        cont.resume(
                            GpsCaptureResult.Error(
                                "GPS capture failed: ${e.localizedMessage ?: "Unknown location error"}"
                            )
                        )
                    }
            } catch (se: SecurityException) {
                cont.resume(
                    GpsCaptureResult.Error(
                        "Location permission denied. Grant precise location permission in Settings.",
                        permissionMissing = true
                    )
                )
            }
        }
    }

    /** Haversine great-circle distance in metres */
    fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val earthRadiusM = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2.0) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2.0)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return earthRadiusM * c
    }

    fun evaluateGeofence(reading: GpsReading, settings: SiteSettings): GeofenceEvaluation {
        if (!settings.geofenceConfigured) {
            return GeofenceEvaluation(
                withinGeofence = false,
                accuracyAcceptable = false,
                distanceMeters = 0.0,
                statusCode = "UNCONFIGURED",
                message = "Valsang PSS GPS coordinates have not been configured yet by the JE/Admin."
            )
        }
        val dist = distanceMeters(
            reading.latitude, reading.longitude,
            settings.latitude, settings.longitude
        )
        if (reading.isMocked) {
            return GeofenceEvaluation(
                withinGeofence = false,
                accuracyAcceptable = false,
                distanceMeters = dist,
                statusCode = "OUTSIDE_GEOFENCE",
                message = "Mock/spoofed GPS location detected. Disable mock location apps to mark attendance."
            )
        }
        if (reading.accuracyMeters > settings.maxGpsAccuracyMeters) {
            return GeofenceEvaluation(
                withinGeofence = dist <= settings.geofenceRadiusMeters,
                accuracyAcceptable = false,
                distanceMeters = dist,
                statusCode = "LOW_ACCURACY",
                message = "GPS accuracy (±${reading.accuracyMeters.toInt()} m) exceeds safe limit (±${settings.maxGpsAccuracyMeters.toInt()} m). Wait for a stronger fix."
            )
        }
        if (dist > settings.geofenceRadiusMeters) {
            return GeofenceEvaluation(
                withinGeofence = false,
                accuracyAcceptable = true,
                distanceMeters = dist,
                statusCode = "OUTSIDE_GEOFENCE",
                message = "Outside authorised PSS boundary: ${dist.toInt()} m away (limit ${settings.geofenceRadiusMeters.toInt()} m)."
            )
        }
        return GeofenceEvaluation(
            withinGeofence = true,
            accuracyAcceptable = true,
            distanceMeters = dist,
            statusCode = "VERIFIED",
            message = "Verified inside Valsang PSS geofence (${dist.toInt()} m from site center, ±${reading.accuracyMeters.toInt()} m)."
        )
    }
}

object ShiftCalculator {
    private val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val timeFmt = SimpleDateFormat("HH:mm", Locale.US)
    private val displayTimeFmt = SimpleDateFormat("hh:mm a", Locale.US)
    private val displayDateFmt = SimpleDateFormat("dd MMM yyyy", Locale.US)
    private val monthKeyFmt = SimpleDateFormat("yyyy-MM", Locale.US)

    fun todayKey(date: Date = Date()): String = dateFmt.format(date)
    fun currentMonthKey(date: Date = Date()): String = monthKeyFmt.format(date)
    fun formatTime(date: Date?): String = date?.let { displayTimeFmt.format(it) } ?: "--:--"
    fun formatDate(date: Date?): String = date?.let { displayDateFmt.format(it) } ?: "--"

    fun parseMinutesOfDay(hhMm: String): Int {
        val parts = hhMm.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 9
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return h * 60 + m
    }

    fun isLateEntry(checkInDate: Date, shift: Shift?): Boolean {
        if (shift == null) return false
        val cal = Calendar.getInstance().apply { time = checkInDate }
        val actualMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val startMin = parseMinutesOfDay(shift.startTime)
        val grace = shift.graceMinutes.toInt()
        return if (shift.crossesMidnight) {
            // Night shift e.g. 22:00 -> 06:00: late if after start+grace and before midnight, or early morning past midpoint
            if (actualMin >= startMin - 180) {
                actualMin > startMin + grace
            } else {
                actualMin < parseMinutesOfDay(shift.endTime)
            }
        } else {
            actualMin > startMin + grace
        }
    }

    fun calculateWorkingMinutes(checkInDate: Date, checkOutDate: Date, shift: Shift?): Long {
        val rawMinutes = ((checkOutDate.time - checkInDate.time) / 60_000L).coerceIn(0L, 1440L)
        val breakDeduction = if (shift != null && rawMinutes > shift.breakMinutes + 60) {
            shift.breakMinutes
        } else {
            0L
        }
        return (rawMinutes - breakDeduction).coerceAtLeast(0L)
    }

    fun determineCheckOutStatus(
        existingStatus: String,
        checkOutDate: Date,
        workingMinutes: Long,
        shift: Shift?
    ): String {
        if (workingMinutes < 240L) return "Half Day"
        if (shift != null) {
            val cal = Calendar.getInstance().apply { time = checkOutDate }
            val actualMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            val endMin = parseMinutesOfDay(shift.endTime)
            val early = if (shift.crossesMidnight) {
                actualMin < endMin - 15
            } else {
                actualMin < endMin - 15
            }
            if (early) return "Early Exit"
        }
        return if (existingStatus == "Late Entry") "Late Entry" else "Present"
    }

    fun formatDuration(minutes: Long): String {
        val h = minutes / 60
        val m = minutes % 60
        return "${h}h ${m.toString().padStart(2, '0')}m"
    }

    fun daysInMonth(monthKey: String): Int {
        val parts = monthKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val month = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }
}
