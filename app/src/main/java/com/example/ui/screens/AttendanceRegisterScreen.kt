package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.location.ShiftCalculator
import com.example.data.model.ATTENDANCE_STATUSES
import com.example.data.model.AttendanceRecord
import com.example.data.model.UserRole
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionHeader
import com.example.ui.components.SimpleDropdownField
import com.example.ui.components.StatusBadge
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.viewmodel.PssViewModel

@Composable
fun AttendanceRegisterScreen(viewModel: PssViewModel) {
    val context = LocalContext.current
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()
    val records by viewModel.attendanceRecords.collectAsStateWithLifecycle()
    val role = profile?.roleEnum() ?: UserRole.EMPLOYEE

    var query by remember { mutableStateOf("") }
    var dateFilter by remember { mutableStateOf("") }
    var contractorFilter by remember { mutableStateOf("All Contractors") }
    var statusFilter by remember { mutableStateOf("All Statuses") }
    var editingRecord by remember { mutableStateOf<AttendanceRecord?>(null) }

    val contractorOptions = remember(records) {
        listOf("All Contractors") + records.map { it.contractorName.ifBlank { "Unassigned" } }.distinct().sorted()
    }
    val statusOptions = remember { listOf("All Statuses") + ATTENDANCE_STATUSES }

    val filtered = remember(records, query, dateFilter, contractorFilter, statusFilter) {
        records.filter { r ->
            val qMatch = query.isBlank() ||
                r.employeeName.contains(query, ignoreCase = true) ||
                r.employeeCode.contains(query, ignoreCase = true)
            val dMatch = dateFilter.isBlank() || r.dateKey.contains(dateFilter)
            val cMatch = contractorFilter == "All Contractors" || r.contractorName.ifBlank { "Unassigned" } == contractorFilter
            val sMatch = statusFilter == "All Statuses" || r.status == statusFilter
            qMatch && dMatch && cMatch && sMatch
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
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionHeader(
                    title = "Attendance Register",
                    subtitle = "${filtered.size} records matching current filters"
                )
            }

            // Filter & Export Controls Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            label = { Text("Search Employee Name or ID") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("register_search_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = dateFilter,
                                onValueChange = { dateFilter = it },
                                label = { Text("Date (YYYY-MM-DD)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            SimpleDropdownField(
                                label = "Status",
                                options = statusOptions,
                                selected = statusFilter,
                                onSelect = { statusFilter = it },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        SimpleDropdownField(
                            label = "Contractor",
                            options = contractorOptions,
                            selected = contractorFilter,
                            onSelect = { contractorFilter = it },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        ReportExporter.exportDailyCsvAndShare(context, dateFilter.ifBlank { ShiftCalculator.todayKey() }, filtered)
                                    }.onFailure { viewModel.showToast("Export failed: ${it.localizedMessage}") }
                                },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("export_csv_btn")
                            ) {
                                Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Excel CSV")
                            }
                            Button(
                                onClick = {
                                    runCatching {
                                        ReportExporter.exportDailyPdfAndShare(context, dateFilter.ifBlank { ShiftCalculator.todayKey() }, filtered)
                                    }.onFailure { viewModel.showToast("PDF export failed: ${it.localizedMessage}") }
                                },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("export_pdf_btn")
                            ) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("PDF Report")
                            }
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyStateView(
                        title = "No matching attendance records",
                        subtitle = "Adjust your search or date filter, or mark GPS check-in from the Attend tab."
                    )
                }
            } else {
                items(filtered, key = { it.id.ifBlank { "${it.userId}_${it.dateKey}" } }) { rec ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${rec.employeeName}  •  ${rec.employeeCode}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "${rec.contractorName.ifBlank { "PSS Staff" }}  •  ${rec.dateKey}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusBadge(rec.status)
                                IconButton(
                                    onClick = { editingRecord = rec },
                                    modifier = Modifier.testTag("edit_attendance_${rec.id}")
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Correct or Request Correction")
                                }
                            }
                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("In: ${ShiftCalculator.formatTime(rec.checkInTime?.toDate())}", style = MaterialTheme.typography.labelMedium)
                                Text("Out: ${ShiftCalculator.formatTime(rec.checkOutTime?.toDate())}", style = MaterialTheme.typography.labelMedium)
                                Text("Hrs: ${ShiftCalculator.formatDuration(rec.workingMinutes)}", style = MaterialTheme.typography.labelMedium, color = EmeraldPrimary, fontWeight = FontWeight.Bold)
                            }
                            Text(
                                "GPS: ${"%.5f".format(rec.checkInLat)}, ${"%.5f".format(rec.checkInLng)}  (${rec.checkInDistanceM.toInt()}m, ±${rec.checkInAccuracyM.toInt()}m)  •  ${rec.locationVerification}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (rec.remarks.isNotBlank()) {
                                Text("Remarks: ${rec.remarks}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    editingRecord?.let { rec ->
        var newStatus by remember { mutableStateOf(rec.status) }
        var reason by remember { mutableStateOf(rec.remarks) }
        val isReviewer = role == UserRole.ADMIN || role == UserRole.SUPERVISOR
        AlertDialog(
            onDismissRequest = { editingRecord = null },
            title = { Text(if (isReviewer) "Update Attendance (Audit Logged)" else "Request Correction") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${rec.employeeName} — ${rec.dateKey}", style = MaterialTheme.typography.bodySmall)
                    SimpleDropdownField(
                        label = "Status",
                        options = ATTENDANCE_STATUSES,
                        selected = newStatus,
                        onSelect = { newStatus = it }
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Mandatory Reason / Remarks") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (reason.isBlank()) {
                            viewModel.showToast("A reason is mandatory.")
                            return@Button
                        }
                        if (isReviewer) {
                            viewModel.updateAttendanceRemarks(rec.id, newStatus, reason)
                        } else {
                            viewModel.submitCorrection(rec, newStatus, "", "", reason)
                        }
                        editingRecord = null
                    }
                ) {
                    Text(if (isReviewer) "Save & Audit Log" else "Submit Request")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingRecord = null }) { Text("Cancel") }
            }
        )
    }
}
