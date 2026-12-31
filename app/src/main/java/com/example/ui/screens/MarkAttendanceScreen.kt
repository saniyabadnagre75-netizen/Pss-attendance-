package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.location.LocationHelper
import com.example.data.location.ShiftCalculator
import com.example.ui.components.GeofenceRadarView
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.StatusAbsent
import com.example.ui.theme.StatusLate
import com.example.ui.viewmodel.PssViewModel

@Composable
fun MarkAttendanceScreen(viewModel: PssViewModel) {
    val context = LocalContext.current
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()
    val settings by viewModel.siteSettings.collectAsStateWithLifecycle()
    val attendance by viewModel.attendanceRecords.collectAsStateWithLifecycle()
    val reading by viewModel.gpsReading.collectAsStateWithLifecycle()
    val eval by viewModel.geofenceEval.collectAsStateWithLifecycle()
    val gpsMessage by viewModel.gpsStatusMessage.collectAsStateWithLifecycle()
    val isCapturing by viewModel.isCapturingGps.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val today = ShiftCalculator.todayKey()
    val myRecords = attendance.filter { it.userId == viewModel.currentUserId }
    val todayRec = myRecords.firstOrNull { it.dateKey == today }
    val assignedShift = viewModel.assignedShift()

    var pendingAction by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            when (pendingAction) {
                "CHECK_IN" -> viewModel.performCheckIn(context)
                "CHECK_OUT" -> todayRec?.let { viewModel.performCheckOut(context, it) }
                else -> viewModel.captureGpsLocation(context)
            }
        } else {
            viewModel.showToast("Location permission is compulsory for GPS-verified attendance.")
        }
        pendingAction = null
    }

    fun requestOrRun(action: String) {
        if (LocationHelper.hasLocationPermission(context)) {
            when (action) {
                "CHECK_IN" -> viewModel.performCheckIn(context)
                "CHECK_OUT" -> todayRec?.let { viewModel.performCheckOut(context, it) }
                else -> viewModel.captureGpsLocation(context)
            }
        } else {
            pendingAction = action
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live GPS Verification Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(22.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("GPS Attendance Gate", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "${settings.siteName} • Radius ${settings.geofenceRadiusMeters.toInt()} m",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusBadge(
                                status = when {
                                    !settings.geofenceConfigured -> "PENDING"
                                    eval == null -> "ACTIVE"
                                    eval!!.withinGeofence && eval!!.accuracyAcceptable -> "VERIFIED"
                                    else -> "OUTSIDE_GEOFENCE"
                                }
                            )
                        }

                        Spacer(Modifier.height(18.dp))

                        GeofenceRadarView(
                            distanceMeters = eval?.distanceMeters,
                            radiusMeters = settings.geofenceRadiusMeters,
                            verified = eval?.let { it.withinGeofence && it.accuracyAcceptable } == true,
                            configured = settings.geofenceConfigured
                        )

                        Spacer(Modifier.height(16.dp))

                        if (reading != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    GpsInfoRow("Latitude", "%.6f".format(reading!!.latitude))
                                    GpsInfoRow("Longitude", "%.6f".format(reading!!.longitude))
                                    GpsInfoRow("GPS Accuracy", "±${"%.1f".format(reading!!.accuracyMeters)} m (max ±${settings.maxGpsAccuracyMeters.toInt()} m)")
                                    if (settings.geofenceConfigured && eval != null) {
                                        GpsInfoRow("Distance from PSS", "${eval!!.distanceMeters.toInt()} m")
                                    }
                                    GpsInfoRow("Timestamp Source", "Server-generated on save")
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                        }

                        if (!gpsMessage.isNullOrBlank()) {
                            Surface(
                                color = when {
                                    eval?.withinGeofence == true && eval?.accuracyAcceptable == true -> EmeraldPrimary.copy(alpha = 0.12f)
                                    !settings.geofenceConfigured -> StatusLate.copy(alpha = 0.12f)
                                    else -> StatusAbsent.copy(alpha = 0.12f)
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = when {
                                            eval?.withinGeofence == true && eval?.accuracyAcceptable == true -> Icons.Rounded.CheckCircle
                                            !settings.geofenceConfigured -> Icons.Rounded.LocationOff
                                            else -> Icons.Rounded.ErrorOutline
                                        },
                                        contentDescription = null,
                                        tint = when {
                                            eval?.withinGeofence == true && eval?.accuracyAcceptable == true -> EmeraldPrimary
                                            !settings.geofenceConfigured -> StatusLate
                                            else -> StatusAbsent
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = gpsMessage ?: "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                        }

                        OutlinedButton(
                            onClick = { requestOrRun("REFRESH") },
                            enabled = !isCapturing && !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("verify_gps_button")
                        ) {
                            if (isCapturing) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Acquiring GPS...")
                            } else {
                                Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Verify Current GPS Location")
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { requestOrRun("CHECK_IN") },
                                enabled = !isBusy && !isCapturing && todayRec == null && settings.geofenceConfigured,
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .testTag("check_in_button")
                            ) {
                                Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Check-in", fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { requestOrRun("CHECK_OUT") },
                                enabled = !isBusy && !isCapturing && todayRec != null && todayRec.checkOutTime == null && settings.geofenceConfigured,
                                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .testTag("check_out_button")
                            ) {
                                Icon(Icons.Rounded.Logout, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Check-out", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Personal Profile & Today Status Summary
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader("Today's Status ($today)", profile?.contractorName?.ifBlank { "Assigned to Valsang PSS" })
                        HorizontalDivider()
                        GpsInfoRow("Employee", "${profile?.displayName ?: "--"} (${profile?.employeeCode?.ifBlank { "Pending" } ?: "--"})")
                        GpsInfoRow("Shift", assignedShift?.let { "${it.name} (${it.startTime}–${it.endTime})" } ?: "General (unconfigured)")
                        GpsInfoRow("Check-in Time", ShiftCalculator.formatTime(todayRec?.checkInTime?.toDate()))
                        GpsInfoRow("Check-out Time", ShiftCalculator.formatTime(todayRec?.checkOutTime?.toDate()))
                        GpsInfoRow("Working Hours", ShiftCalculator.formatDuration(todayRec?.workingMinutes ?: 0L))
                        if (todayRec != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Attendance Status", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                StatusBadge(todayRec.status)
                            }
                        }
                    }
                }
            }

            // Personal History
            item {
                SectionHeader("My Attendance History", "${myRecords.size} recorded shifts")
            }

            if (myRecords.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                "No attendance entries yet. Mark GPS check-in when inside Valsang PSS.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(myRecords.take(20), key = { it.id.ifBlank { it.dateKey } }) { rec ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(rec.dateKey, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "${ShiftCalculator.formatTime(rec.checkInTime?.toDate())} → ${ShiftCalculator.formatTime(rec.checkOutTime?.toDate())}  •  ${ShiftCalculator.formatDuration(rec.workingMinutes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "GPS: ${rec.checkInDistanceM.toInt()}m (±${rec.checkInAccuracyM.toInt()}m)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldPrimary
                                )
                            }
                            StatusBadge(rec.status)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun GpsInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
    }
}
