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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.location.ShiftCalculator
import com.example.data.model.Contractor
import com.example.data.model.Employee
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.WORK_CATEGORIES
import com.example.ui.components.EmptyStateView
import com.example.ui.components.RoleBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.SimpleDropdownField
import com.example.ui.components.StatusBadge
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.viewmodel.PssViewModel

@Composable
fun ContractorsScreen(viewModel: PssViewModel) {
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()
    val contractors by viewModel.contractors.collectAsStateWithLifecycle()
    val isAdmin = profile?.roleEnum() == UserRole.ADMIN
    var editing by remember { mutableStateOf<Contractor?>(null) }
    var showAdd by remember { mutableStateOf(false) }

    Scaffold(
        floatingActionButton = {
            if (isAdmin) {
                FloatingActionButton(
                    onClick = { showAdd = true },
                    containerColor = EmeraldPrimary,
                    modifier = Modifier.testTag("add_contractor_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add Contractor")
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    SectionHeader(
                        title = "Contractor Management",
                        subtitle = "${contractors.size} vendor companies registered at Valsang PSS"
                    )
                }
                if (contractors.isEmpty()) {
                    item {
                        EmptyStateView(
                            title = "No contractor companies yet",
                            subtitle = if (isAdmin) "Tap + to add your first contractor vendor." else "Your JE/Admin will register active site contractors.",
                            icon = Icons.Rounded.Business
                        )
                    }
                } else {
                    items(contractors, key = { it.id.ifBlank { it.contractorCode } }) { c ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("${c.companyName} (${c.contractorCode})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(c.workCategory, style = MaterialTheme.typography.bodySmall, color = EmeraldPrimary, fontWeight = FontWeight.Medium)
                                    Text("Contact: ${c.contactPerson} • ${c.mobile}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("Registered manpower: ${c.employeeCount}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatusBadge(if (c.active) "ACTIVE" else "INACTIVE")
                                if (isAdmin) {
                                    IconButton(onClick = { editing = c }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit Contractor")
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
        val initial = editing ?: Contractor()
        ContractorFormDialog(
            initial = initial,
            onDismiss = { showAdd = false; editing = null },
            onSave = { updated ->
                viewModel.saveContractor(updated)
                showAdd = false
                editing = null
            }
        )
    }
}

@Composable
private fun ContractorFormDialog(
    initial: Contractor,
    onDismiss: () -> Unit,
    onSave: (Contractor) -> Unit
) {
    var code by remember { mutableStateOf(initial.contractorCode) }
    var name by remember { mutableStateOf(initial.companyName) }
    var contact by remember { mutableStateOf(initial.contactPerson) }
    var mobile by remember { mutableStateOf(initial.mobile) }
    var category by remember { mutableStateOf(initial.workCategory) }
    var empCount by remember { mutableStateOf(initial.employeeCount.toString()) }
    var active by remember { mutableStateOf(initial.active) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id.isBlank()) "Add Contractor Company" else "Edit Contractor") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(code, { code = it }, label = { Text("Contractor ID (e.g. CTR-01)") }, singleLine = true)
                OutlinedTextField(name, { name = it }, label = { Text("Company Name") }, singleLine = true)
                OutlinedTextField(contact, { contact = it }, label = { Text("Contact Person") }, singleLine = true)
                OutlinedTextField(mobile, { mobile = it }, label = { Text("Mobile Number") }, singleLine = true)
                SimpleDropdownField("Work Category", WORK_CATEGORIES, category, { category = it })
                OutlinedTextField(empCount, { empCount = it.filter { ch -> ch.isDigit() } }, label = { Text("Headcount") }, singleLine = true)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Active Status")
                    Switch(checked = active, onCheckedChange = { active = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initial.copy(
                            contractorCode = code.trim(),
                            companyName = name.trim(),
                            contactPerson = contact.trim(),
                            mobile = mobile.trim(),
                            workCategory = category,
                            employeeCount = empCount.toLongOrNull() ?: 0L,
                            active = active
                        )
                    )
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun EmployeesScreen(viewModel: PssViewModel) {
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()
    val employees by viewModel.employees.collectAsStateWithLifecycle()
    val users by viewModel.users.collectAsStateWithLifecycle()
    val contractors by viewModel.contractors.collectAsStateWithLifecycle()
    val shifts by viewModel.shifts.collectAsStateWithLifecycle()

    val isAdmin = profile?.roleEnum() == UserRole.ADMIN
    var selectedTab by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var editingEmployee by remember { mutableStateOf<Employee?>(null) }
    var showAddEmployee by remember { mutableStateOf(false) }
    var editingUser by remember { mutableStateOf<UserProfile?>(null) }

    val supervisors = remember(users) { users.filter { it.roleEnum() == UserRole.SUPERVISOR || it.roleEnum() == UserRole.ADMIN } }

    Scaffold(
        floatingActionButton = {
            if (isAdmin && selectedTab == 0) {
                FloatingActionButton(
                    onClick = { showAddEmployee = true },
                    containerColor = EmeraldPrimary,
                    modifier = Modifier.testTag("add_employee_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add Employee")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (isAdmin) {
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Employee Master (${employees.size})") })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("App Accounts & Roles (${users.size})") })
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        label = { Text("Search by Name or ID") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (selectedTab == 0) {
                    val filtered = employees.filter {
                        search.isBlank() || it.fullName.contains(search, true) || it.employeeCode.contains(search, true)
                    }
                    if (filtered.isEmpty()) {
                        item {
                            EmptyStateView(
                                title = "No employee records",
                                subtitle = if (isAdmin) "Tap + to register contractor personnel." else "Assigned employees will appear here.",
                                icon = Icons.Rounded.Person
                            )
                        }
                    } else {
                        items(filtered, key = { it.id.ifBlank { it.employeeCode } }) { emp ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text("${emp.fullName} (${emp.employeeCode})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text("${emp.designation}  •  ${emp.contractorName}", style = MaterialTheme.typography.bodySmall, color = EmeraldPrimary)
                                        Text("${emp.workCategory}  •  ${emp.mobile}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (emp.shiftName.isNotBlank() || emp.supervisorName.isNotBlank()) {
                                            Text("Shift: ${emp.shiftName.ifBlank { "--" }}  |  Sup: ${emp.supervisorName.ifBlank { "--" }}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    StatusBadge(emp.status)
                                    if (isAdmin) {
                                        IconButton(onClick = { editingEmployee = emp }) {
                                            Icon(Icons.Rounded.Edit, contentDescription = "Edit Employee")
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val filteredUsers = users.filter {
                        search.isBlank() || it.displayName.contains(search, true) || it.email.contains(search, true)
                    }
                    items(filteredUsers, key = { it.id.ifBlank { it.userId } }) { u ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(u.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(u.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("ID: ${u.employeeCode.ifBlank { "--" }} • ${u.contractorName.ifBlank { "Unassigned" }}", style = MaterialTheme.typography.labelSmall)
                                }
                                RoleBadge(u.roleEnum())
                                IconButton(onClick = { editingUser = u }) {
                                    Icon(Icons.Rounded.AdminPanelSettings, contentDescription = "Manage Role")
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(72.dp)) }
            }
        }
    }

    if (showAddEmployee || editingEmployee != null) {
        EmployeeFormDialog(
            initial = editingEmployee ?: Employee(joiningDate = ShiftCalculator.todayKey()),
            contractors = contractors,
            shifts = shifts,
            supervisors = supervisors,
            onDismiss = { showAddEmployee = false; editingEmployee = null },
            onSave = { updated ->
                viewModel.saveEmployee(updated)
                showAddEmployee = false
                editingEmployee = null
            }
        )
    }

    editingUser?.let { target ->
        UserAssignmentDialog(
            target = target,
            contractors = contractors,
            shifts = shifts,
            supervisors = supervisors,
            onDismiss = { editingUser = null },
            onSave = { role, status, cId, cName, supUid, desig, sId, sName, empCode ->
                viewModel.updateUserAssignment(target.userId, role, status, cId, cName, supUid, desig, sId, sName, empCode)
                editingUser = null
            }
        )
    }
}

@Composable
private fun EmployeeFormDialog(
    initial: Employee,
    contractors: List<Contractor>,
    shifts: List<com.example.data.model.Shift>,
    supervisors: List<UserProfile>,
    onDismiss: () -> Unit,
    onSave: (Employee) -> Unit
) {
    var code by remember { mutableStateOf(initial.employeeCode) }
    var name by remember { mutableStateOf(initial.fullName) }
    var mobile by remember { mutableStateOf(initial.mobile) }
    var email by remember { mutableStateOf(initial.email) }
    var designation by remember { mutableStateOf(initial.designation.ifBlank { "Technician" }) }
    var department by remember { mutableStateOf(initial.department.ifBlank { "O&M" }) }
    var category by remember { mutableStateOf(initial.workCategory) }
    var joinDate by remember { mutableStateOf(initial.joiningDate.ifBlank { ShiftCalculator.todayKey() }) }
    var active by remember { mutableStateOf(initial.status == "ACTIVE") }
    var selectedContractor by remember {
        mutableStateOf(contractors.firstOrNull { it.id == initial.contractorId } ?: contractors.firstOrNull())
    }
    var selectedShift by remember {
        mutableStateOf(shifts.firstOrNull { it.id == initial.shiftId } ?: shifts.firstOrNull())
    }
    var selectedSup by remember {
        mutableStateOf(supervisors.firstOrNull { it.userId == initial.supervisorUid })
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id.isBlank()) "Add Employee" else "Edit Employee") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(code, { code = it }, label = { Text("Employee ID (e.g. PSS-101)") }, singleLine = true)
                OutlinedTextField(name, { name = it }, label = { Text("Full Name") }, singleLine = true)
                OutlinedTextField(mobile, { mobile = it }, label = { Text("Mobile Number") }, singleLine = true)
                OutlinedTextField(email, { email = it }, label = { Text("Email (optional)") }, singleLine = true)
                if (contractors.isNotEmpty()) {
                    SimpleDropdownField(
                        label = "Contractor Company",
                        options = contractors.map { it.companyName },
                        selected = selectedContractor?.companyName ?: "",
                        onSelect = { sel -> selectedContractor = contractors.firstOrNull { it.companyName == sel } }
                    )
                } else {
                    Text("Tip: Add a contractor company first.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                OutlinedTextField(designation, { designation = it }, label = { Text("Designation") }, singleLine = true)
                OutlinedTextField(department, { department = it }, label = { Text("Department") }, singleLine = true)
                SimpleDropdownField("Work Category", WORK_CATEGORIES, category, { category = it })
                if (shifts.isNotEmpty()) {
                    SimpleDropdownField(
                        label = "Shift",
                        options = shifts.map { it.name },
                        selected = selectedShift?.name ?: "",
                        onSelect = { sel -> selectedShift = shifts.firstOrNull { it.name == sel } }
                    )
                }
                if (supervisors.isNotEmpty()) {
                    SimpleDropdownField(
                        label = "Supervisor",
                        options = listOf("None") + supervisors.map { it.displayName },
                        selected = selectedSup?.displayName ?: "None",
                        onSelect = { sel -> selectedSup = supervisors.firstOrNull { it.displayName == sel } }
                    )
                }
                OutlinedTextField(joinDate, { joinDate = it }, label = { Text("Joining Date (YYYY-MM-DD)") }, singleLine = true)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Active Employee")
                    Switch(checked = active, onCheckedChange = { active = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selectedContractor != null,
                onClick = {
                    val ctr = selectedContractor ?: return@Button
                    onSave(
                        initial.copy(
                            employeeCode = code.trim(),
                            fullName = name.trim(),
                            mobile = mobile.trim(),
                            email = email.trim(),
                            contractorId = ctr.id,
                            contractorName = ctr.companyName,
                            designation = designation.trim(),
                            department = department.trim(),
                            workCategory = category,
                            joiningDate = joinDate.trim(),
                            shiftId = selectedShift?.id ?: "",
                            shiftName = selectedShift?.name ?: "",
                            supervisorUid = selectedSup?.userId ?: "",
                            supervisorName = selectedSup?.displayName ?: "",
                            status = if (active) "ACTIVE" else "INACTIVE"
                        )
                    )
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun UserAssignmentDialog(
    target: UserProfile,
    contractors: List<Contractor>,
    shifts: List<com.example.data.model.Shift>,
    supervisors: List<UserProfile>,
    onDismiss: () -> Unit,
    onSave: (UserRole, String, String, String, String, String, String, String, String) -> Unit
) {
    var role by remember { mutableStateOf(target.roleEnum()) }
    var active by remember { mutableStateOf(target.status == "ACTIVE") }
    var empCode by remember { mutableStateOf(target.employeeCode) }
    var designation by remember { mutableStateOf(target.designation) }
    var selectedCtr by remember { mutableStateOf(contractors.firstOrNull { it.id == target.contractorId }) }
    var selectedShift by remember { mutableStateOf(shifts.firstOrNull { it.id == target.shiftId }) }
    var selectedSup by remember { mutableStateOf(supervisors.firstOrNull { it.userId == target.supervisorUid }) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Manage Access: ${target.displayName}") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SimpleDropdownField(
                    label = "User Role",
                    options = UserRole.entries.map { it.name },
                    selected = role.name,
                    onSelect = { role = UserRole.fromRaw(it) }
                )
                OutlinedTextField(empCode, { empCode = it }, label = { Text("Employee ID Code") }, singleLine = true)
                OutlinedTextField(designation, { designation = it }, label = { Text("Designation") }, singleLine = true)
                if (contractors.isNotEmpty()) {
                    SimpleDropdownField(
                        label = "Assigned Contractor",
                        options = listOf("None") + contractors.map { it.companyName },
                        selected = selectedCtr?.companyName ?: "None",
                        onSelect = { sel -> selectedCtr = contractors.firstOrNull { it.companyName == sel } }
                    )
                }
                if (shifts.isNotEmpty()) {
                    SimpleDropdownField(
                        label = "Assigned Shift",
                        options = listOf("None") + shifts.map { it.name },
                        selected = selectedShift?.name ?: "None",
                        onSelect = { sel -> selectedShift = shifts.firstOrNull { it.name == sel } }
                    )
                }
                if (supervisors.isNotEmpty()) {
                    SimpleDropdownField(
                        label = "Assigned Supervisor",
                        options = listOf("None") + supervisors.map { it.displayName },
                        selected = selectedSup?.displayName ?: "None",
                        onSelect = { sel -> selectedSup = supervisors.firstOrNull { it.displayName == sel } }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Account Active")
                    Switch(checked = active, onCheckedChange = { active = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        role,
                        if (active) "ACTIVE" else "INACTIVE",
                        selectedCtr?.id ?: "",
                        selectedCtr?.companyName ?: "",
                        selectedSup?.userId ?: "",
                        designation,
                        selectedShift?.id ?: "",
                        selectedShift?.name ?: "",
                        empCode
                    )
                }
            ) { Text("Update") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
