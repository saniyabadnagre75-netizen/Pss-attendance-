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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.export.ReportExporter
import com.example.data.location.LocationHelper
import com.example.data.location.ShiftCalculator
import com.example.data.model.LEAVE_TYPES
import com.example.data.model.Shift
import com.example.data.model.SiteSettings
import com.example.data.model.UserRole
import com.example.data.model.WEEK_DAYS
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionHeader
import com.example.ui.components.SimpleDropdownField
import com.example.ui.components.StatusBadge
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.StatusAbsent
import com.example.ui.viewmodel.PssViewModel

// --- 1. SHIFT MANAGEMENT ---
@Composable
fun ShiftsScreen(viewModel: PssViewModel) {
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()
    val shifts by viewModel.shifts.collectAsStateWithLifecycle()
    val isAdmin = profile?.roleEnum() == UserRole.ADMIN
    var editing by remember { mutableStateOf<Shift?>(null) }
    var showAdd by remember { mutableStateOf(false) }

    Scaffold(
        floatingActionButton = {
            if (isAdmin) {
                FloatingActionButton(
                    onClick = { showAdd = true },
                    containerColor = EmeraldPrimary,
                    modifier = Modifier.testTag("add_shift_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add Shift")
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    SectionHeader(
                        title = "Shift Management",
                        subtitle = "Supports General, Day, and Night shifts crossing midnight",
                        trailing = if (isAdmin && shifts.isEmpty()) {
                            {
                                OutlinedButton(onClick = { viewModel.seedDefaultShifts() }) {
                                    Text("Add Defaults")
                                }
                            }
                        } else null
                    )
                }
                if (shifts.isEmpty()) {
                    item {
                        EmptyStateView(
                            title = "No shifts configured",
                            subtitle = if (isAdmin) "Tap 'Add Defaults' to create General, Day, and Night shifts." else "Site admin will configure active shifts.",
                            icon = Icons.Rounded.Schedule
                        )
                    }
                } else {
                    items(shifts, key = { it.id.ifBlank { it.code } }) { s ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("${s.name} (${s.code})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text("${s.startTime} → ${s.endTime}${if (s.crossesMidnight) "  (Crosses Midnight)" else ""}", style = MaterialTheme.typography.bodySmall, color = EmeraldPrimary)
                                    Text("Grace: ${s.graceMinutes}m  •  Break: ${s.breakMinutes}m  •  Off: ${s.weeklyOffDay}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatusBadge(if (s.active) "ACTIVE" else "INACTIVE")
                                if (isAdmin) {
                                    IconButton(onClick = { editing = s }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit Shift")
                                    }
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(72.dp)) }
            }
        }
    }

    if (showAdd || editing != null) {
        val init = editing ?: Shift()
        var name by remember { mutableStateOf(init.name) }
        var code by remember { mutableStateOf(init.code) }
        var start by remember { mutableStateOf(init.startTime) }
        var end by remember { mutableStateOf(init.endTime) }
        var grace by remember { mutableStateOf(init.graceMinutes.toString()) }
        var brk by remember { mutableStateOf(init.breakMinutes.toString()) }
        var offDay by remember { mutableStateOf(init.weeklyOffDay) }
        var crosses by remember { mutableStateOf(init.crossesMidnight) }
        var active by remember { mutableStateOf(init.active) }

        AlertDialog(
            onDismissRequest = { showAdd = false; editing = null },
            title = { Text(if (init.id.isBlank()) "Create Shift" else "Edit Shift") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Shift Name") }, singleLine = true)
                    OutlinedTextField(code, { code = it }, label = { Text("Code (GEN/DAY/NGT)") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(start, { start = it }, label = { Text("Start HH:mm") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(end, { end = it }, label = { Text("End HH:mm") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(grace, { grace = it.filter(Char::isDigit) }, label = { Text("Grace (min)") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(brk, { brk = it.filter(Char::isDigit) }, label = { Text("Break (min)") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    SimpleDropdownField("Weekly Off", WEEK_DAYS, offDay, { offDay = it })
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Crosses Midnight (Night Shift)")
                        Switch(checked = crosses, onCheckedChange = { crosses = it })
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Active")
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.saveShift(
                        init.copy(
                            name = name.trim(), code = code.trim(), startTime = start.trim(), endTime = end.trim(),
                            graceMinutes = grace.toLongOrNull() ?: 15L, breakMinutes = brk.toLongOrNull() ?: 30L,
                            weeklyOffDay = offDay, crossesMidnight = crosses, active = active
                        )
                    )
                    showAdd = false; editing = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false; editing = null }) { Text("Cancel") } }
        )
    }
}

// --- 2. LEAVE & CORRECTION MANAGEMENT ---
@Composable
fun LeavesScreen(viewModel: PssViewModel) {
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()
    val leaves by viewModel.leaveRequests.collectAsStateWithLifecycle()
    val corrections by viewModel.corrections.collectAsStateWithLifecycle()
    val role = profile?.roleEnum() ?: UserRole.EMPLOYEE

    var tab by remember { mutableIntStateOf(0) }
    var showApply by remember { mutableStateOf(false) }

    Scaffold(
        floatingActionButton = {
            if (tab == 0) {
                FloatingActionButton(
                    onClick = { showApply = true },
                    containerColor = EmeraldPrimary,
                    modifier = Modifier.testTag("apply_leave_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Apply Leave")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(innerPadding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Leave Requests (${leaves.size})") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Corrections (${corrections.size})") })
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (tab == 0) {
                    if (leaves.isEmpty()) {
                        item { EmptyStateView("No leave requests", "Tap + to submit a leave or On Duty request.") }
                    } else {
                        items(leaves, key = { it.id }) { req ->
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${req.employeeName} — ${req.leaveType}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        StatusBadge(req.status)
                                    }
                                    Text("${req.fromDate} → ${req.toDate}", style = MaterialTheme.typography.labelMedium, color = NavyPrimary)
                                    Text(req.reason, style = MaterialTheme.typography.bodySmall)
                                    if (req.supervisorRemarks.isNotBlank()) Text("Sup: ${req.supervisorRemarks}", style = MaterialTheme.typography.bodySmall, color = EmeraldPrimary)
                                    if (req.adminRemarks.isNotBlank()) Text("JE: ${req.adminRemarks}", style = MaterialTheme.typography.bodySmall, color = NavyPrimary)

                                    if (role == UserRole.SUPERVISOR && req.status == "PENDING") {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(onClick = { viewModel.reviewLeave(req, "REJECTED", "Rejected by Supervisor") }, modifier = Modifier.weight(1f).height(48.dp)) { Text("Reject") }
                                            Button(onClick = { viewModel.reviewLeave(req, "RECOMMENDED", "Recommended by Supervisor") }, modifier = Modifier.weight(1f).height(48.dp)) { Text("Recommend") }
                                        }
                                    } else if (role == UserRole.ADMIN && req.status in listOf("PENDING", "RECOMMENDED")) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(onClick = { viewModel.reviewLeave(req, "REJECTED", "Rejected by JE/Admin") }, modifier = Modifier.weight(1f).height(48.dp)) { Text("Reject") }
                                            Button(onClick = { viewModel.reviewLeave(req, "APPROVED", "Approved by JE/Admin") }, colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary), modifier = Modifier.weight(1f).height(48.dp)) { Text("Approve") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (corrections.isEmpty()) {
                        item { EmptyStateView("No correction requests", "Submit corrections from the Attendance Register.") }
                    } else {
                        items(corrections, key = { it.id }) { req ->
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${req.employeeName} — ${req.dateKey}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        StatusBadge(req.status)
                                    }
                                    Text("Requested: ${req.requestedStatus}", style = MaterialTheme.typography.labelMedium, color = NavyPrimary)
                                    Text("Reason: ${req.reason}", style = MaterialTheme.typography.bodySmall)
                                    if ((role == UserRole.ADMIN || role == UserRole.SUPERVISOR) && req.status == "PENDING") {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(onClick = { viewModel.reviewCorrection(req, "REJECTED", "Rejected after review") }, modifier = Modifier.weight(1f).height(48.dp)) { Text("Reject") }
                                            Button(onClick = { viewModel.reviewCorrection(req, "APPROVED", "Approved & register updated") }, colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary), modifier = Modifier.weight(1f).height(48.dp)) { Text("Approve") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(72.dp)) }
            }
        }
    }

    if (showApply) {
        var leaveType by remember { mutableStateOf(LEAVE_TYPES.first()) }
        var fromDate by remember { mutableStateOf(ShiftCalculator.todayKey()) }
        var toDate by remember { mutableStateOf(ShiftCalculator.todayKey()) }
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showApply = false },
            title = { Text("Submit Leave Request") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SimpleDropdownField("Leave Type", LEAVE_TYPES, leaveType, { leaveType = it })
                    OutlinedTextField(fromDate, { fromDate = it }, label = { Text("From Date (YYYY-MM-DD)") }, singleLine = true)
                    OutlinedTextField(toDate, { toDate = it }, label = { Text("To Date (YYYY-MM-DD)") }, singleLine = true)
                    OutlinedTextField(reason, { reason = it }, label = { Text("Reason") }, minLines = 2)
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.submitLeave(leaveType, fromDate.trim(), toDate.trim(), reason.trim())
                    showApply = false
                }) { Text("Submit") }
            },
            dismissButton = { TextButton(onClick = { showApply = false }) { Text("Cancel") } }
        )
    }
}

// --- 3. NOTIFICATIONS ---
@Composable
fun NotificationsScreen(viewModel: PssViewModel) {
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { SectionHeader("Notifications & Alerts", "${notifications.count { !it.readFlag }} unread alerts") }
            if (notifications.isEmpty()) {
                item { EmptyStateView("All caught up", "Check-in confirmations, GPS alerts, and leave updates appear here.", Icons.Rounded.Notifications) }
            } else {
                items(notifications, key = { it.id }) { n ->
                    Card(
                        onClick = { if (!n.readFlag) viewModel.markNotificationRead(n.id) },
                        colors = CardDefaults.cardColors(
                            containerColor = if (n.readFlag) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(n.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                StatusBadge(n.type)
                            }
                            Text(n.message, style = MaterialTheme.typography.bodySmall)
                            Text(
                                "${ShiftCalculator.formatDate(n.createdAt?.toDate())}  ${ShiftCalculator.formatTime(n.createdAt?.toDate())}" + if (!n.readFlag) "  • Tap to mark read" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

// --- 4. SITE SETTINGS & GEOFENCE CONFIG ---
@Composable
fun SettingsScreen(viewModel: PssViewModel) {
    val context = LocalContext.current
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()
    val settings by viewModel.siteSettings.collectAsStateWithLifecycle()
    val isAdmin = profile?.roleEnum() == UserRole.ADMIN

    var siteName by remember(settings) { mutableStateOf(settings.siteName) }
    var subLabel by remember(settings) { mutableStateOf(settings.substationLabel) }
    var operator by remember(settings) { mutableStateOf(settings.operatorName) }
    var latStr by remember(settings) { mutableStateOf(if (settings.geofenceConfigured) "%.6f".format(settings.latitude) else "") }
    var lngStr by remember(settings) { mutableStateOf(if (settings.geofenceConfigured) "%.6f".format(settings.longitude) else "") }
    var radiusStr by remember(settings) { mutableStateOf(settings.geofenceRadiusMeters.toInt().toString()) }
    var maxAccStr by remember(settings) { mutableStateOf(settings.maxGpsAccuracyMeters.toInt().toString()) }
    var workDaysStr by remember(settings) { mutableStateOf(settings.workingDaysPerWeek.toString()) }

    val locPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true || grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true) {
            viewModel.captureGpsLocation(context) { reading, _ ->
                latStr = "%.6f".format(reading.latitude)
                lngStr = "%.6f".format(reading.longitude)
                viewModel.showToast("Captured current GPS coordinates as PSS center.")
            }
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionHeader("Site & Geofence Settings", "Configure Valsang PSS coordinates without hardcoding values")
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Substation Configuration", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            StatusBadge(if (settings.geofenceConfigured) "ACTIVE" else "PENDING")
                        }
                        OutlinedTextField(siteName, { siteName = it }, label = { Text("Site Name") }, enabled = isAdmin, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(subLabel, { subLabel = it }, label = { Text("Substation Voltage Label") }, enabled = isAdmin, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(operator, { operator = it }, label = { Text("Operator Company") }, enabled = isAdmin, singleLine = true, modifier = Modifier.fillMaxWidth())

                        HorizontalDivider()
                        Text("GPS Geofence Boundary", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(latStr, { latStr = it }, label = { Text("Latitude") }, enabled = isAdmin, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(lngStr, { lngStr = it }, label = { Text("Longitude") }, enabled = isAdmin, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        if (isAdmin) {
                            OutlinedButton(
                                onClick = {
                                    if (LocationHelper.hasLocationPermission(context)) {
                                        viewModel.captureGpsLocation(context) { reading, _ ->
                                            latStr = "%.6f".format(reading.latitude)
                                            lngStr = "%.6f".format(reading.longitude)
                                            viewModel.showToast("Loaded your live GPS as Valsang PSS site coordinates.")
                                        }
                                    } else {
                                        locPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("capture_pss_gps_btn")
                            ) {
                                Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Use Current GPS as PSS Location")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(radiusStr, { radiusStr = it.filter(Char::isDigit) }, label = { Text("Radius (metres)") }, enabled = isAdmin, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(maxAccStr, { maxAccStr = it.filter(Char::isDigit) }, label = { Text("Max Accuracy (m)") }, enabled = isAdmin, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        OutlinedTextField(workDaysStr, { workDaysStr = it.filter(Char::isDigit) }, label = { Text("Working Days / Week (1–7)") }, enabled = isAdmin, singleLine = true, modifier = Modifier.fillMaxWidth())

                        if (isAdmin) {
                            Button(
                                onClick = {
                                    val lat = latStr.toDoubleOrNull()
                                    val lng = lngStr.toDoubleOrNull()
                                    if (lat == null || lng == null) {
                                        viewModel.showToast("Enter valid numeric latitude and longitude.")
                                        return@Button
                                    }
                                    viewModel.saveSiteSettings(
                                        SiteSettings(
                                            siteName = siteName,
                                            substationLabel = subLabel,
                                            operatorName = operator,
                                            latitude = lat,
                                            longitude = lng,
                                            geofenceRadiusMeters = radiusStr.toDoubleOrNull() ?: 200.0,
                                            maxGpsAccuracyMeters = maxAccStr.toDoubleOrNull() ?: 100.0,
                                            geofenceConfigured = true,
                                            workingDaysPerWeek = workDaysStr.toLongOrNull() ?: 6L
                                        )
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_site_settings_btn")
                            ) {
                                Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Save Geofence Settings")
                            }
                        } else {
                            Text("Only the Junior Engineer / Admin can modify site geofence coordinates.", style = MaterialTheme.typography.bodySmall, color = StatusAbsent)
                        }
                    }
                }
            }
            if (isAdmin) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Backup & Recovery Export", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Download a complete JSON snapshot of attendance logs for off-site archival.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedButton(
                                onClick = {
                                    runCatching { ReportExporter.exportBackupJsonAndShare(context, viewModel.buildBackupJson()) }
                                        .onFailure { viewModel.showToast("Backup failed: ${it.localizedMessage}") }
                                },
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("export_backup_btn")
                            ) {
                                Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Export JSON Backup")
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

// --- 5. AUDIT LOGS ---
@Composable
fun AuditLogsScreen(viewModel: PssViewModel) {
    val logs by viewModel.auditLogs.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { SectionHeader("Audit Logs", "Immutable trail of attendance, corrections, and admin actions") }
            if (logs.isEmpty()) {
                item { EmptyStateView("No audit logs available", "Visible to JE / Admin only. Every check-in, edit, and approval is logged here.", Icons.Rounded.History) }
            } else {
                items(logs, key = { it.id }) { log ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(log.action.replace("_", " "), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = NavyPrimary)
                                StatusBadge(log.actorRole)
                            }
                            Text(log.reason, style = MaterialTheme.typography.bodySmall)
                            Text("By ${log.actorName}  •  ${log.targetType}: ${log.targetId.take(18)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${ShiftCalculator.formatDate(log.createdAt?.toDate())}  ${ShiftCalculator.formatTime(log.createdAt?.toDate())}", style = MaterialTheme.typography.labelSmall, color = EmeraldPrimary)
                        }
                    }
                }
            }
        }
    }
}
