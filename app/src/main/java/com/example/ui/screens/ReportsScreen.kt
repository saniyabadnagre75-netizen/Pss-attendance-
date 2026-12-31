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
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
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
import com.example.data.location.ShiftCalculator
import com.example.data.model.ATTENDANCE_STATUSES
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SimpleDropdownField
import com.example.ui.components.StatusBadge
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.viewmodel.PssViewModel

@Composable
fun ReportsScreen(viewModel: PssViewModel) {
    val context = LocalContext.current
    val records by viewModel.attendanceRecords.collectAsStateWithLifecycle()

    var tabIndex by remember { mutableIntStateOf(0) }
    var dailyDate by remember { mutableStateOf(ShiftCalculator.todayKey()) }
    var contractorFilter by remember { mutableStateOf("All") }
    var statusFilter by remember { mutableStateOf("All") }
    var designationFilter by remember { mutableStateOf("") }
    var monthKey by remember { mutableStateOf(ShiftCalculator.currentMonthKey()) }

    val contractors = remember(records) {
        listOf("All") + records.map { it.contractorName.ifBlank { "Unassigned" } }.distinct().sorted()
    }

    val dailyFiltered = remember(records, dailyDate, contractorFilter, statusFilter, designationFilter) {
        records.filter { r ->
            (dailyDate.isBlank() || r.dateKey == dailyDate) &&
                (contractorFilter == "All" || r.contractorName.ifBlank { "Unassigned" } == contractorFilter) &&
                (statusFilter == "All" || r.status == statusFilter) &&
                (designationFilter.isBlank() || r.designation.contains(designationFilter, ignoreCase = true))
        }
    }

    val monthlySummaries = remember(records, monthKey) {
        viewModel.computeMonthlySummaries(monthKey)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TabRow(selectedTabIndex = tabIndex) {
            Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Daily Manpower") })
            Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Monthly Report") })
        }

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (tabIndex == 0) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Daily Manpower Filters", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(dailyDate, { dailyDate = it }, label = { Text("Date") }, singleLine = true, modifier = Modifier.weight(1f))
                                    OutlinedTextField(designationFilter, { designationFilter = it }, label = { Text("Designation") }, singleLine = true, modifier = Modifier.weight(1f))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SimpleDropdownField("Contractor", contractors, contractorFilter, { contractorFilter = it }, Modifier.weight(1f))
                                    SimpleDropdownField("Status", listOf("All") + ATTENDANCE_STATUSES, statusFilter, { statusFilter = it }, Modifier.weight(1f))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            runCatching { ReportExporter.exportDailyCsvAndShare(context, dailyDate, dailyFiltered) }
                                                .onFailure { viewModel.showToast("Export error: ${it.localizedMessage}") }
                                        },
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("daily_csv_btn")
                                    ) {
                                        Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Excel CSV")
                                    }
                                    Button(
                                        onClick = {
                                            runCatching { ReportExporter.exportDailyPdfAndShare(context, dailyDate, dailyFiltered) }
                                                .onFailure { viewModel.showToast("PDF error: ${it.localizedMessage}") }
                                        },
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("daily_pdf_btn")
                                    ) {
                                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Export PDF")
                                    }
                                }
                            }
                        }
                    }

                    if (dailyFiltered.isEmpty()) {
                        item {
                            EmptyStateView(
                                title = "No daily manpower records",
                                subtitle = "Try another date or wait for employees to check in via GPS.",
                                icon = Icons.Rounded.Assessment
                            )
                        }
                    } else {
                        items(dailyFiltered, key = { it.id.ifBlank { "${it.userId}_${it.dateKey}" } }) { r ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${r.employeeName} (${r.employeeCode})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        StatusBadge(r.status)
                                    }
                                    Text("${r.contractorName.ifBlank { "PSS Staff" }}  •  ${r.designation.ifBlank { "Crew" }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        "In: ${ShiftCalculator.formatTime(r.checkInTime?.toDate())}  |  Out: ${ShiftCalculator.formatTime(r.checkOutTime?.toDate())}  |  Hrs: ${ShiftCalculator.formatDuration(r.workingMinutes)}",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                    Text("GPS: ${r.locationVerification} (${r.checkInDistanceM.toInt()} m)", style = MaterialTheme.typography.labelSmall, color = EmeraldPrimary)
                                }
                            }
                        }
                    }
                } else {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Monthly Employee Summary", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                OutlinedTextField(monthKey, { monthKey = it }, label = { Text("Month (YYYY-MM)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            runCatching { ReportExporter.exportMonthlyCsvAndShare(context, monthKey, monthlySummaries) }
                                                .onFailure { viewModel.showToast("Export error: ${it.localizedMessage}") }
                                        },
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("monthly_csv_btn")
                                    ) {
                                        Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Excel CSV")
                                    }
                                    Button(
                                        onClick = {
                                            runCatching { ReportExporter.exportMonthlyPdfAndShare(context, monthKey, monthlySummaries) }
                                                .onFailure { viewModel.showToast("PDF error: ${it.localizedMessage}") }
                                        },
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("monthly_pdf_btn")
                                    ) {
                                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Export PDF")
                                    }
                                }
                            }
                        }
                    }

                    if (monthlySummaries.isEmpty()) {
                        item {
                            EmptyStateView(
                                title = "No monthly summary data",
                                subtitle = "No attendance records exist for $monthKey yet.",
                                icon = Icons.Rounded.Assessment
                            )
                        }
                    } else {
                        items(monthlySummaries, key = { it.userId }) { s ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column {
                                            Text("${s.employeeName} (${s.employeeCode})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text("${s.contractorName} • ${s.designation}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Text("${"%.1f".format(s.attendancePercent)}%", style = MaterialTheme.typography.titleLarge, color = EmeraldPrimary, fontWeight = FontWeight.Bold)
                                    }
                                    LinearProgressIndicator(
                                        progress = { (s.attendancePercent / 100.0).toFloat().coerceIn(0f, 1f) },
                                        color = EmeraldPrimary,
                                        modifier = Modifier.fillMaxWidth().height(8.dp)
                                    )
                                    HorizontalDivider()
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Cal: ${s.calendarDays}d", style = MaterialTheme.typography.labelSmall)
                                        Text("Work: ${s.workingDays}d", style = MaterialTheme.typography.labelSmall)
                                        Text("Present: ${s.presentDays}", style = MaterialTheme.typography.labelSmall, color = EmeraldPrimary)
                                        Text("Half: ${s.halfDays}", style = MaterialTheme.typography.labelSmall)
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Abs: ${s.absentDays}", style = MaterialTheme.typography.labelSmall)
                                        Text("Paid L: ${s.paidLeaveDays}", style = MaterialTheme.typography.labelSmall)
                                        Text("Unpaid L: ${s.unpaidLeaveDays}", style = MaterialTheme.typography.labelSmall)
                                        Text("Hrs: ${ShiftCalculator.formatDuration(s.totalWorkingMinutes)}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}
