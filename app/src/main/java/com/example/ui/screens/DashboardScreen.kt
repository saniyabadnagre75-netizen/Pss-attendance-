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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.location.ShiftCalculator
import com.example.data.model.UserRole
import com.example.ui.components.BarChartCard
import com.example.ui.components.ContractorManpowerCard
import com.example.ui.components.KpiCard
import com.example.ui.components.LiveSiteClock
import com.example.ui.components.PresentAbsentDonutCard
import com.example.ui.components.RoleBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.StatusAbsent
import com.example.ui.theme.StatusHalfDay
import com.example.ui.theme.StatusLate
import com.example.ui.viewmodel.PssViewModel

@Composable
fun DashboardScreen(
    viewModel: PssViewModel,
    onNavigate: (String) -> Unit
) {
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()
    val settings by viewModel.siteSettings.collectAsStateWithLifecycle()
    val employees by viewModel.employees.collectAsStateWithLifecycle()
    val users by viewModel.users.collectAsStateWithLifecycle()
    val attendance by viewModel.attendanceRecords.collectAsStateWithLifecycle()
    val attempts by viewModel.failedAttempts.collectAsStateWithLifecycle()
    val role = profile?.roleEnum() ?: UserRole.EMPLOYEE

    val metrics = viewModel.computeDashboardMetrics(attendance, employees, attempts, users)
    val today = ShiftCalculator.todayKey()
    val myToday = attendance.firstOrNull { it.userId == viewModel.currentUserId && it.dateKey == today }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_pss_banner_bg_1798699108864)
    } else null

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Executive Hero Banner
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(178.dp)
                    ) {
                        AsyncImage(
                            model = R.drawable.img_pss_banner_bg_1798699108864,
                            contentDescription = "Valsang PSS Renewable Energy Banner",
                            placeholder = previewPainter,
                            error = previewPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            NavyDeep.copy(alpha = 0.92f),
                                            NavyDeep.copy(alpha = 0.55f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LiveSiteClock()
                                RoleBadge(role)
                            }
                            Column {
                                Text(
                                    text = "VALSANG PULL-IN SUBSTATION",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${settings.operatorName}  •  ${settings.substationLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EmeraldBright
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { onNavigate("mark_attendance") },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("dashboard_mark_attendance_btn")
                                ) {
                                    Icon(Icons.Rounded.GpsFixed, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        when {
                                            myToday == null -> "GPS Check-in"
                                            myToday.checkOutTime == null -> "GPS Check-out"
                                            else -> "View Today"
                                        }
                                    )
                                }
                                if (myToday != null) {
                                    StatusBadge(myToday.status)
                                }
                            }
                        }
                    }
                }
            }

            // Geofence setup warning banner if not configured yet
            if (!settings.geofenceConfigured) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Warning, contentDescription = "Configuration required", tint = StatusAbsent)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "PSS Geofence Coordinates Pending",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (role == UserRole.ADMIN) {
                                        "Tap Settings to configure real Valsang PSS latitude/longitude and radius (default 200m)."
                                    } else {
                                        "Ask the Junior Engineer to configure Valsang PSS GPS coordinates before checking in."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            if (role == UserRole.ADMIN) {
                                Spacer(Modifier.width(8.dp))
                                OutlinedButton(
                                    onClick = { onNavigate("settings") },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Setup")
                                }
                            }
                        }
                    }
                }
            }

            // Live KPI Grid
            item {
                SectionHeader(
                    title = if (role == UserRole.EMPLOYEE) "My Attendance Snapshot" else "Today's PSS Manpower",
                    subtitle = "Live server-verified Firestore records ($today)"
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiCard(
                        title = "Registered",
                        value = metrics.totalRegistered.toString(),
                        subtitle = "Active workforce",
                        icon = Icons.Rounded.Group,
                        accent = NavyPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "Present Today",
                        value = metrics.presentToday.toString(),
                        subtitle = "${"%.0f".format(metrics.presentPercent)}% turnout",
                        icon = Icons.Rounded.CheckCircle,
                        accent = EmeraldPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiCard(
                        title = "Absent",
                        value = metrics.absentToday.toString(),
                        subtitle = "Unmarked / absent",
                        icon = Icons.Rounded.ErrorOutline,
                        accent = StatusAbsent,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "Late Entry",
                        value = metrics.lateToday.toString(),
                        subtitle = "Past grace period",
                        icon = Icons.Rounded.Schedule,
                        accent = StatusLate,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiCard(
                        title = "Checked-In",
                        value = metrics.checkedInNow.toString(),
                        subtitle = "On-site right now",
                        icon = Icons.Rounded.Login,
                        accent = StatusHalfDay,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "Checked-Out",
                        value = metrics.checkedOutToday.toString(),
                        subtitle = "Shift completed",
                        icon = Icons.Rounded.Logout,
                        accent = EmeraldPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                KpiCard(
                    title = "Outside Geofence / Failed Attempts",
                    value = metrics.outsideGeofenceAttempts.toString(),
                    subtitle = "Logged GPS rejections & accuracy warnings today",
                    icon = Icons.Rounded.Warning,
                    accent = StatusAbsent,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Quick Actions Row
            item {
                SectionHeader("Quick Modules", "One-tap access to PSS workflows")
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickTile(Icons.Rounded.Badge, "Register", Modifier.weight(1f)) { onNavigate("register") }
                    QuickTile(Icons.Rounded.Assessment, "Reports", Modifier.weight(1f)) { onNavigate("reports") }
                    QuickTile(Icons.Rounded.Business, if (role == UserRole.EMPLOYEE) "Leaves" else "Vendors", Modifier.weight(1f)) {
                        onNavigate(if (role == UserRole.EMPLOYEE) "leaves" else "contractors")
                    }
                    QuickTile(Icons.Rounded.Settings, if (role == UserRole.ADMIN) "Settings" else "Shifts", Modifier.weight(1f)) {
                        onNavigate(if (role == UserRole.ADMIN) "settings" else "shifts")
                    }
                }
            }

            // Charts
            item {
                SectionHeader("Analytics & Trends", "Calculated strictly from live Firestore data")
            }

            item {
                PresentAbsentDonutCard(
                    present = metrics.presentToday,
                    absent = metrics.absentToday,
                    late = metrics.lateToday,
                    percent = metrics.presentPercent
                )
            }

            item {
                BarChartCard(
                    title = "Daily Attendance Trend (Last 7 Days)",
                    subtitle = "Number of verified present staff per day",
                    data = metrics.dailyTrend.map { it.first to it.second.toFloat() },
                    barColor = EmeraldPrimary
                )
            }

            item {
                BarChartCard(
                    title = "Working Hours Summary",
                    subtitle = "Total logged man-hours by recent date",
                    data = metrics.monthlyWorkingHours,
                    barColor = NavyPrimary,
                    unitSuffix = "h"
                )
            }

            item {
                ContractorManpowerCard(metrics.contractorManpower)
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun QuickTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 1.dp,
        modifier = modifier
            .height(74.dp)
            .clip(RoundedCornerShape(14.dp))
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(6.dp)
        ) {
            Icon(icon, contentDescription = label, tint = NavyPrimary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(4.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}
