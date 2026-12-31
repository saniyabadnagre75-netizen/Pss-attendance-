package com.example.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.model.UserRole
import com.example.data.repository.PssRepository
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.components.RoleBadge
import com.example.ui.screens.AttendanceRegisterScreen
import com.example.ui.screens.AuditLogsScreen
import com.example.ui.screens.ContractorsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.EmployeesScreen
import com.example.ui.screens.LeavesScreen
import com.example.ui.screens.MarkAttendanceScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ShiftsScreen
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyPrimary
import com.example.ui.viewmodel.PssViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private data class NavDest(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val primaryDestinations = listOf(
    NavDest("dashboard", "Home", Icons.Rounded.Dashboard),
    NavDest("mark_attendance", "Attend", Icons.Rounded.GpsFixed),
    NavDest("register", "Register", Icons.Rounded.Badge),
    NavDest("reports", "Reports", Icons.Rounded.Assessment),
    NavDest("more", "More", Icons.Rounded.GridView),
)

@Composable
fun PssApp() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedPssShell(user = user)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedPssShell(user: FirebaseUser) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: PssViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) { "APPLICATION_KEY missing" }
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                PssViewModel(PssRepository(db), user.uid, user)
            }
        }
    )

    val profile by viewModel.userProfile.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val toast by viewModel.toastMessage.collectAsStateWithLifecycle()
    val unreadCount = notifications.count { !it.readFlag }
    val role = profile?.roleEnum() ?: UserRole.EMPLOYEE

    var route by remember { mutableStateOf("dashboard") }
    var showProfileDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(toast) {
        toast?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearToast()
        }
    }

    val isPrimary = primaryDestinations.any { it.route == route }
    if (!isPrimary) {
        BackHandler { route = "more" }
    } else if (route != "dashboard") {
        BackHandler { route = "dashboard" }
    }

    val screenTitle = when (route) {
        "dashboard" -> "PSS WORKFORCE"
        "mark_attendance" -> "Mark Attendance"
        "register" -> "Attendance Register"
        "reports" -> "Reports & Exports"
        "employees" -> "Employee Management"
        "contractors" -> "Contractor Management"
        "shifts" -> "Shift Management"
        "leaves" -> "Leave & Corrections"
        "notifications" -> "Notifications"
        "settings" -> "Settings & Geofence"
        "audit_logs" -> "Audit Logs"
        "more" -> "All Modules"
        else -> "PSS WORKFORCE"
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            contentWindowInsets = WindowInsets.navigationBars,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = NavyDeep,
                        titleContentColor = Color.White,
                        actionIconContentColor = Color.White,
                        navigationIconContentColor = Color.White
                    ),
                    navigationIcon = {
                        if (!isPrimary) {
                            IconButton(onClick = { route = "more" }) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .padding(start = 12.dp)
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(EmeraldPrimary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Bolt, contentDescription = "PSS Logo", tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                        }
                    },
                    title = {
                        Column {
                            Text(screenTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            if (route == "dashboard") {
                                Text(
                                    "Valsang PSS • Contractor Attendance",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { route = "notifications" },
                            modifier = Modifier.testTag("topbar_notifications_btn")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (unreadCount > 0) {
                                        Badge { Text(unreadCount.toString()) }
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.Notifications, contentDescription = "Notifications")
                            }
                        }
                        IconButton(
                            onClick = { showProfileDialog = true },
                            modifier = Modifier.testTag("topbar_profile_btn")
                        ) {
                            Icon(Icons.Rounded.Person, contentDescription = "My Profile")
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        primaryDestinations.forEach { dest ->
                            val selected = route == dest.route || (dest.route == "more" && !isPrimary)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { route = dest.route },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        Spacer(Modifier.height(8.dp))
                        primaryDestinations.forEach { dest ->
                            val selected = route == dest.route || (dest.route == "more" && !isPrimary)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { route = dest.route },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (route) {
                        "dashboard" -> DashboardScreen(viewModel = viewModel, onNavigate = { route = it })
                        "mark_attendance" -> MarkAttendanceScreen(viewModel = viewModel)
                        "register" -> AttendanceRegisterScreen(viewModel = viewModel)
                        "reports" -> ReportsScreen(viewModel = viewModel)
                        "employees" -> EmployeesScreen(viewModel = viewModel)
                        "contractors" -> ContractorsScreen(viewModel = viewModel)
                        "shifts" -> ShiftsScreen(viewModel = viewModel)
                        "leaves" -> LeavesScreen(viewModel = viewModel)
                        "notifications" -> NotificationsScreen(viewModel = viewModel)
                        "settings" -> SettingsScreen(viewModel = viewModel)
                        "audit_logs" -> AuditLogsScreen(viewModel = viewModel)
                        "more" -> MoreHubScreen(
                            role = role,
                            displayName = profile?.displayName ?: user.displayName ?: "PSS Member",
                            email = profile?.email ?: user.email ?: "",
                            unreadCount = unreadCount,
                            onNavigate = { route = it },
                            onSignOut = { signOutUser(credentialManager, scope) }
                        )
                    }
                }
            }
        }
    }

    if (showProfileDialog) {
        var name by remember { mutableStateOf(profile?.displayName ?: user.displayName ?: "") }
        var mobile by remember { mutableStateOf(profile?.mobile ?: "") }
        AlertDialog(
            onDismissRequest = { showProfileDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("My Profile")
                    RoleBadge(role)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(user.email ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Employee ID: ${profile?.employeeCode?.ifBlank { "Pending JE Assignment" } ?: "--"}", style = MaterialTheme.typography.labelMedium)
                    Text("Contractor: ${profile?.contractorName?.ifBlank { "Unassigned" } ?: "--"}", style = MaterialTheme.typography.labelMedium)
                    Text("Shift: ${profile?.shiftName?.ifBlank { "General" } ?: "--"}", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(name, { name = it }, label = { Text("Display Name") }, singleLine = true)
                    OutlinedTextField(mobile, { mobile = it }, label = { Text("Mobile Number") }, singleLine = true)
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = {
                            showProfileDialog = false
                            signOutUser(credentialManager, scope)
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sign_out_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sign Out")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.updateOwnProfile(name, mobile)
                    showProfileDialog = false
                }) { Text("Save Profile") }
            },
            dismissButton = { TextButton(onClick = { showProfileDialog = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun MoreHubScreen(
    role: UserRole,
    displayName: String,
    email: String,
    unreadCount: Int,
    onNavigate: (String) -> Unit,
    onSignOut: () -> Unit
) {
    val modules = buildList {
        add(Triple("employees", "Employee Management", Icons.Rounded.Group) to "Roster, assignments & roles")
        if (role != UserRole.EMPLOYEE) {
            add(Triple("contractors", "Contractor Management", Icons.Rounded.Business) to "Vendor master & categories")
        }
        add(Triple("shifts", "Shift Management", Icons.Rounded.Schedule) to "General, Day & Night shifts")
        add(Triple("leaves", "Leave & Corrections", Icons.Rounded.EventNote) to "Requests, recommendations & approvals")
        add(Triple("notifications", "Notifications ($unreadCount)", Icons.Rounded.Notifications) to "GPS alerts & workflow updates")
        add(Triple("settings", "Settings & Geofence", Icons.Rounded.Settings) to "PSS coordinates, radius & backup")
        if (role == UserRole.ADMIN) {
            add(Triple("audit_logs", "Audit Logs", Icons.Rounded.History) to "Immutable security activity trail")
        }
    }

    Box(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = NavyPrimary),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(color = EmeraldPrimary, shape = CircleShape, modifier = Modifier.size(48.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(displayName.take(1).uppercase(), color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(displayName, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                            Text(email, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.78f))
                        }
                        RoleBadge(role)
                    }
                }
            }

            items(modules.size) { index ->
                val (triple, subtitle) = modules[index]
                val (routeKey, label, icon) = triple
                Card(
                    onClick = { onNavigate(routeKey) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("module_$routeKey")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.size(42.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(icon, contentDescription = label, tint = NavyPrimary, modifier = Modifier.size(22.dp))
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("more_sign_out_btn")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sign Out of PSS Workforce")
                }
            }
        }
    }
}
