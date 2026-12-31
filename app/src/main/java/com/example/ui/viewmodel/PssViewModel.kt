package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.location.GeofenceEvaluation
import com.example.data.location.GpsCaptureResult
import com.example.data.location.GpsReading
import com.example.data.location.LocationHelper
import com.example.data.location.ShiftCalculator
import com.example.data.model.AttendanceAttempt
import com.example.data.model.AttendanceCorrection
import com.example.data.model.AttendanceRecord
import com.example.data.model.AuditLog
import com.example.data.model.Contractor
import com.example.data.model.Employee
import com.example.data.model.LeaveRequest
import com.example.data.model.MonthlyEmployeeSummary
import com.example.data.model.NotificationItem
import com.example.data.model.Shift
import com.example.data.model.SiteSettings
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.PssRepository
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

data class DashboardMetrics(
    val totalRegistered: Int = 0,
    val presentToday: Int = 0,
    val absentToday: Int = 0,
    val lateToday: Int = 0,
    val checkedInNow: Int = 0,
    val checkedOutToday: Int = 0,
    val outsideGeofenceAttempts: Int = 0,
    val contractorManpower: List<Pair<String, Int>> = emptyList(),
    val dailyTrend: List<Pair<String, Int>> = emptyList(),
    val monthlyWorkingHours: List<Pair<String, Float>> = emptyList(),
    val presentPercent: Float = 0f
)

@OptIn(ExperimentalCoroutinesApi::class)
class PssViewModel(
    private val repository: PssRepository,
    val currentUserId: String,
    private val currentFirebaseUser: FirebaseUser
) : ViewModel() {

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _gpsReading = MutableStateFlow<GpsReading?>(null)
    val gpsReading: StateFlow<GpsReading?> = _gpsReading.asStateFlow()

    private val _geofenceEval = MutableStateFlow<GeofenceEvaluation?>(null)
    val geofenceEval: StateFlow<GeofenceEvaluation?> = _geofenceEval.asStateFlow()

    private val _gpsStatusMessage = MutableStateFlow<String?>(null)
    val gpsStatusMessage: StateFlow<String?> = _gpsStatusMessage.asStateFlow()

    private val _isCapturingGps = MutableStateFlow(false)
    val isCapturingGps: StateFlow<Boolean> = _isCapturingGps.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentFirebaseUser)
                .onFailure { _toastMessage.value = "Profile sync error: ${it.localizedMessage}" }
        }
    }

    private fun <T> unwrapFirestoreError(fallback: T): (Throwable) -> Unit = { error ->
        val fsErr = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsErr == null && error is CancellationException) throw error
        Log.w(TAG, "Stream error: ${(fsErr ?: error).message}")
    }

    val userProfile: StateFlow<UserProfile?> = repository.observeUserProfile(currentUserId)
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            Log.w(TAG, "Profile stream error: ${(fsErr ?: error).message}")
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val roleFlow = userProfile.map { it?.roleEnum() ?: UserRole.EMPLOYEE }

    val siteSettings: StateFlow<SiteSettings> = repository.observeSiteSettings()
        .map { it ?: SiteSettings() }
        .catch { error ->
            unwrapFirestoreError(SiteSettings())(error)
            emit(SiteSettings())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), SiteSettings())

    val users: StateFlow<List<UserProfile>> = roleFlow
        .flatMapLatest { role -> repository.observeUsersForRole(role, currentUserId) }
        .catch { error -> unwrapFirestoreError(emptyList<UserProfile>())(error); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val contractors: StateFlow<List<Contractor>> = roleFlow
        .flatMapLatest { role -> repository.observeContractors(role) }
        .catch { error -> unwrapFirestoreError(emptyList<Contractor>())(error); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val employees: StateFlow<List<Employee>> = roleFlow
        .flatMapLatest { role -> repository.observeEmployees(role, currentUserId) }
        .catch { error -> unwrapFirestoreError(emptyList<Employee>())(error); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val shifts: StateFlow<List<Shift>> = roleFlow
        .flatMapLatest { role -> repository.observeShifts(role) }
        .catch { error -> unwrapFirestoreError(emptyList<Shift>())(error); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val attendanceRecords: StateFlow<List<AttendanceRecord>> = roleFlow
        .flatMapLatest { role -> repository.observeAttendance(role, currentUserId) }
        .map { list -> list.sortedWith(compareByDescending<AttendanceRecord> { it.dateKey }.thenByDescending { it.checkInTime?.seconds ?: 0L }) }
        .catch { error -> unwrapFirestoreError(emptyList<AttendanceRecord>())(error); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val failedAttempts: StateFlow<List<AttendanceAttempt>> = roleFlow
        .flatMapLatest { role -> repository.observeAttempts(role, currentUserId) }
        .map { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }
        .catch { error -> unwrapFirestoreError(emptyList<AttendanceAttempt>())(error); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val leaveRequests: StateFlow<List<LeaveRequest>> = roleFlow
        .flatMapLatest { role -> repository.observeLeaveRequests(role, currentUserId) }
        .map { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }
        .catch { error -> unwrapFirestoreError(emptyList<LeaveRequest>())(error); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val corrections: StateFlow<List<AttendanceCorrection>> = roleFlow
        .flatMapLatest { role -> repository.observeCorrections(role, currentUserId) }
        .map { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }
        .catch { error -> unwrapFirestoreError(emptyList<AttendanceCorrection>())(error); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val notifications: StateFlow<List<NotificationItem>> = repository.observeNotifications(currentUserId)
        .map { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }
        .catch { error -> unwrapFirestoreError(emptyList<NotificationItem>())(error); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val auditLogs: StateFlow<List<AuditLog>> = roleFlow
        .flatMapLatest { role -> repository.observeAuditLogs(role) }
        .map { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }
        .catch { error -> unwrapFirestoreError(emptyList<AuditLog>())(error); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    fun clearToast() { _toastMessage.value = null }
    fun showToast(msg: String) { _toastMessage.value = msg }

    fun todayRecord(): AttendanceRecord? {
        val today = ShiftCalculator.todayKey()
        return attendanceRecords.value.firstOrNull { it.userId == currentUserId && it.dateKey == today }
    }

    fun assignedShift(): Shift? {
        val p = userProfile.value ?: return null
        val list = shifts.value
        return list.firstOrNull { it.id == p.shiftId && p.shiftId.isNotBlank() }
            ?: list.firstOrNull { it.active }
    }

    fun computeDashboardMetrics(
        allRecords: List<AttendanceRecord>,
        allEmployees: List<Employee>,
        allAttempts: List<AttendanceAttempt>,
        allUsers: List<UserProfile>
    ): DashboardMetrics {
        val today = ShiftCalculator.todayKey()
        val todayRecords = allRecords.filter { it.dateKey == today }
        val registered = maxOf(allEmployees.count { it.status == "ACTIVE" }, allUsers.count { it.status == "ACTIVE" }, todayRecords.size)
        val present = todayRecords.count { it.status in listOf("Present", "Late Entry", "Early Exit", "On Duty", "Half Day") }
        val late = todayRecords.count { it.status == "Late Entry" }
        val checkedOut = todayRecords.count { it.checkOutTime != null }
        val checkedInNow = todayRecords.count { it.checkInTime != null && it.checkOutTime == null }
        val absent = (registered - present).coerceAtLeast(0)
        val outsideAttempts = allAttempts.count { it.dateKey == today }

        val contractorMap = mutableMapOf<String, Int>()
        todayRecords.forEach { rec ->
            val key = rec.contractorName.ifBlank { "Unassigned" }
            contractorMap[key] = (contractorMap[key] ?: 0) + 1
        }
        if (contractorMap.isEmpty()) {
            allEmployees.filter { it.status == "ACTIVE" }.forEach { emp ->
                val key = emp.contractorName.ifBlank { "Unassigned" }
                contractorMap[key] = (contractorMap[key] ?: 0) + 1
            }
        }

        val cal = java.util.Calendar.getInstance()
        val trend = (6 downTo 0).map { offset ->
            val c = cal.clone() as java.util.Calendar
            c.add(java.util.Calendar.DAY_OF_YEAR, -offset)
            val key = ShiftCalculator.todayKey(c.time)
            val label = key.takeLast(2)
            label to allRecords.count { it.dateKey == key && it.status !in listOf("Absent", "Unpaid Leave") }
        }

        val hoursList = allRecords
            .groupBy { it.dateKey.takeLast(5) }
            .entries
            .sortedBy { it.key }
            .takeLast(6)
            .map { (d, recs) -> d to (recs.sumOf { it.workingMinutes } / 60f) }

        val percent = if (registered > 0) (present.toFloat() / registered.toFloat()) * 100f else 0f

        return DashboardMetrics(
            totalRegistered = registered,
            presentToday = present,
            absentToday = absent,
            lateToday = late,
            checkedInNow = checkedInNow,
            checkedOutToday = checkedOut,
            outsideGeofenceAttempts = outsideAttempts,
            contractorManpower = contractorMap.entries.map { it.key to it.value }.sortedByDescending { it.second },
            dailyTrend = trend,
            monthlyWorkingHours = hoursList,
            presentPercent = percent
        )
    }

    fun computeMonthlySummaries(monthKey: String): List<MonthlyEmployeeSummary> {
        val calDays = ShiftCalculator.daysInMonth(monthKey)
        val workingDaysPerWeek = siteSettings.value.workingDaysPerWeek.toInt().coerceIn(1, 7)
        val estWorkingDays = ((calDays * workingDaysPerWeek) / 7).coerceAtLeast(1)

        val monthRecords = attendanceRecords.value.filter { it.dateKey.startsWith(monthKey) }
        val grouped = monthRecords.groupBy { it.userId }
        return grouped.entries.map { (uid, recs) ->
            val sample = recs.first()
            val present = recs.count { it.status in listOf("Present", "Late Entry", "Early Exit", "On Duty") }
            val half = recs.count { it.status == "Half Day" }
            val paid = recs.count { it.status == "Paid Leave" }
            val unpaid = recs.count { it.status == "Unpaid Leave" }
            val weeklyOff = recs.count { it.status == "Weekly Off" }
            val explicitAbsent = recs.count { it.status == "Absent" }
            val totalHoursMin = recs.sumOf { it.workingMinutes }
            val effectivePresent = present + (half * 0.5) + paid
            val pct = ((effectivePresent / estWorkingDays.toDouble()) * 100.0).coerceIn(0.0, 100.0)
            MonthlyEmployeeSummary(
                userId = uid,
                employeeCode = sample.employeeCode,
                employeeName = sample.employeeName,
                contractorName = sample.contractorName.ifBlank { "PSS Staff" },
                designation = sample.designation.ifBlank { "Technician" },
                calendarDays = calDays,
                workingDays = estWorkingDays,
                presentDays = present,
                absentDays = explicitAbsent,
                halfDays = half,
                weeklyOffDays = weeklyOff,
                paidLeaveDays = paid,
                unpaidLeaveDays = unpaid,
                totalWorkingMinutes = totalHoursMin,
                attendancePercent = pct
            )
        }.sortedBy { it.employeeName }
    }

    // --- GPS & ATTENDANCE ACTIONS ---
    fun captureGpsLocation(context: Context, onReady: ((GpsReading, GeofenceEvaluation) -> Unit)? = null) {
        viewModelScope.launch {
            _isCapturingGps.value = true
            _gpsStatusMessage.value = "Acquiring high-accuracy GPS fix..."
            when (val res = LocationHelper.captureCurrentLocation(context)) {
                is GpsCaptureResult.Success -> {
                    val eval = LocationHelper.evaluateGeofence(res.reading, siteSettings.value)
                    _gpsReading.value = res.reading
                    _geofenceEval.value = eval
                    _gpsStatusMessage.value = eval.message
                    onReady?.invoke(res.reading, eval)
                }
                is GpsCaptureResult.Error -> {
                    _gpsReading.value = null
                    _geofenceEval.value = null
                    _gpsStatusMessage.value = res.message
                    userProfile.value?.let {
                        repository.recordFailedAttempt(it, "CHECK_IN", res.message)
                    }
                }
            }
            _isCapturingGps.value = false
        }
    }

    fun performCheckIn(context: Context) {
        val profile = userProfile.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            when (val res = LocationHelper.captureCurrentLocation(context)) {
                is GpsCaptureResult.Error -> {
                    _gpsStatusMessage.value = res.message
                    repository.recordFailedAttempt(profile, "CHECK_IN", res.message)
                    _toastMessage.value = res.message
                }
                is GpsCaptureResult.Success -> {
                    val eval = LocationHelper.evaluateGeofence(res.reading, siteSettings.value)
                    _gpsReading.value = res.reading
                    _geofenceEval.value = eval
                    _gpsStatusMessage.value = eval.message
                    if (!eval.withinGeofence || !eval.accuracyAcceptable) {
                        repository.recordFailedAttempt(
                            profile = profile,
                            attemptType = "CHECK_IN",
                            reason = eval.message,
                            lat = res.reading.latitude,
                            lng = res.reading.longitude,
                            accuracyM = res.reading.accuracyMeters,
                            distanceM = eval.distanceMeters
                        )
                        _toastMessage.value = eval.message
                    } else {
                        repository.checkInWithGps(
                            profile = profile,
                            shift = assignedShift(),
                            lat = res.reading.latitude,
                            lng = res.reading.longitude,
                            accuracyM = res.reading.accuracyMeters,
                            distanceM = eval.distanceMeters
                        ).onSuccess { status ->
                            _toastMessage.value = "Check-in verified ($status) — ${eval.distanceMeters.toInt()} m from PSS."
                        }.onFailure { e ->
                            _toastMessage.value = e.localizedMessage ?: "Check-in failed."
                        }
                    }
                }
            }
            _isBusy.value = false
        }
    }

    fun performCheckOut(context: Context, todayRec: AttendanceRecord) {
        val profile = userProfile.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            when (val res = LocationHelper.captureCurrentLocation(context)) {
                is GpsCaptureResult.Error -> {
                    _gpsStatusMessage.value = res.message
                    repository.recordFailedAttempt(profile, "CHECK_OUT", res.message)
                    _toastMessage.value = res.message
                }
                is GpsCaptureResult.Success -> {
                    val eval = LocationHelper.evaluateGeofence(res.reading, siteSettings.value)
                    _gpsReading.value = res.reading
                    _geofenceEval.value = eval
                    _gpsStatusMessage.value = eval.message
                    if (!eval.withinGeofence || !eval.accuracyAcceptable) {
                        repository.recordFailedAttempt(
                            profile = profile,
                            attemptType = "CHECK_OUT",
                            reason = eval.message,
                            lat = res.reading.latitude,
                            lng = res.reading.longitude,
                            accuracyM = res.reading.accuracyMeters,
                            distanceM = eval.distanceMeters
                        )
                        _toastMessage.value = eval.message
                    } else {
                        repository.checkOutWithGps(
                            profile = profile,
                            existingRecord = todayRec,
                            shift = assignedShift(),
                            lat = res.reading.latitude,
                            lng = res.reading.longitude,
                            accuracyM = res.reading.accuracyMeters,
                            distanceM = eval.distanceMeters
                        ).onSuccess { status ->
                            _toastMessage.value = "Check-out verified ($status)."
                        }.onFailure { e ->
                            _toastMessage.value = e.localizedMessage ?: "Check-out failed."
                        }
                    }
                }
            }
            _isBusy.value = false
        }
    }

    // --- MUTATION WRAPPERS ---
    fun updateOwnProfile(displayName: String, mobile: String) = launchOp("Profile updated.") {
        repository.updateOwnProfile(displayName, mobile)
    }

    fun updateUserAssignment(
        targetUid: String, role: UserRole, status: String, contractorId: String,
        contractorName: String, supervisorUid: String, designation: String,
        shiftId: String, shiftName: String, employeeCode: String
    ) = launchOp("User role & assignment saved.") {
        val actor = userProfile.value ?: return@launchOp Result.failure(IllegalStateException("Profile not loaded"))
        repository.adminUpdateUserAssignment(targetUid, role, status, contractorId, contractorName, supervisorUid, designation, shiftId, shiftName, employeeCode, actor)
    }

    fun saveContractor(c: Contractor) = launchOp("Contractor saved.") {
        val actor = userProfile.value ?: return@launchOp Result.failure(IllegalStateException("Profile not loaded"))
        repository.saveContractor(c, actor)
    }

    fun saveEmployee(e: Employee) = launchOp("Employee saved.") {
        val actor = userProfile.value ?: return@launchOp Result.failure(IllegalStateException("Profile not loaded"))
        repository.saveEmployee(e, actor)
    }

    fun saveShift(s: Shift) = launchOp("Shift saved.") {
        val actor = userProfile.value ?: return@launchOp Result.failure(IllegalStateException("Profile not loaded"))
        repository.saveShift(s, actor)
    }

    fun seedDefaultShifts() = launchOp("Default shifts (General, Day, Night) created.") {
        val actor = userProfile.value ?: return@launchOp Result.failure(IllegalStateException("Profile not loaded"))
        repository.createDefaultShifts(actor)
    }

    fun saveSiteSettings(s: SiteSettings) = launchOp("Valsang PSS geofence settings saved.") {
        val actor = userProfile.value ?: return@launchOp Result.failure(IllegalStateException("Profile not loaded"))
        repository.saveSiteSettings(s, actor)
    }

    fun updateAttendanceRemarks(attendanceId: String, status: String, remarks: String) = launchOp("Attendance updated & logged.") {
        val actor = userProfile.value ?: return@launchOp Result.failure(IllegalStateException("Profile not loaded"))
        repository.supervisorUpdateRemarks(attendanceId, status, remarks, actor)
    }

    fun submitLeave(leaveType: String, fromDate: String, toDate: String, reason: String) = launchOp("Leave request submitted.") {
        val profile = userProfile.value ?: return@launchOp Result.failure(IllegalStateException("Profile not loaded"))
        repository.submitLeaveRequest(profile, leaveType, fromDate, toDate, reason)
    }

    fun reviewLeave(req: LeaveRequest, newStatus: String, remarks: String) = launchOp("Leave marked $newStatus.") {
        val actor = userProfile.value ?: return@launchOp Result.failure(IllegalStateException("Profile not loaded"))
        repository.reviewLeaveRequest(req, newStatus, remarks, actor)
    }

    fun submitCorrection(att: AttendanceRecord, status: String, checkIn: String, checkOut: String, reason: String) = launchOp("Correction request submitted.") {
        val profile = userProfile.value ?: return@launchOp Result.failure(IllegalStateException("Profile not loaded"))
        repository.submitCorrectionRequest(profile, att, status, checkIn, checkOut, reason)
    }

    fun reviewCorrection(req: AttendanceCorrection, newStatus: String, remarks: String) = launchOp("Correction $newStatus.") {
        val actor = userProfile.value ?: return@launchOp Result.failure(IllegalStateException("Profile not loaded"))
        repository.reviewCorrectionRequest(req, newStatus, remarks, actor)
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch { repository.markNotificationRead(id) }
    }

    fun buildBackupJson(): String {
        val root = JSONObject()
        root.put("exportedAt", Date().toString())
        root.put("site", siteSettings.value.siteName)
        root.put("contractorsCount", contractors.value.size)
        root.put("employeesCount", employees.value.size)
        root.put("shiftsCount", shifts.value.size)
        val attArr = JSONArray()
        attendanceRecords.value.forEach { r ->
            attArr.put(
                JSONObject().apply {
                    put("dateKey", r.dateKey)
                    put("employeeCode", r.employeeCode)
                    put("employeeName", r.employeeName)
                    put("contractorName", r.contractorName)
                    put("status", r.status)
                    put("workingMinutes", r.workingMinutes)
                    put("locationVerification", r.locationVerification)
                    put("checkInLat", r.checkInLat)
                    put("checkInLng", r.checkInLng)
                    put("checkInDistanceM", r.checkInDistanceM)
                    put("remarks", r.remarks)
                }
            )
        }
        root.put("attendanceRecords", attArr)
        return root.toString(2)
    }

    private fun launchOp(successMsg: String, block: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            _isBusy.value = true
            block()
                .onSuccess { _toastMessage.value = successMsg }
                .onFailure { e -> _toastMessage.value = e.localizedMessage ?: "Operation failed." }
            _isBusy.value = false
        }
    }

    private companion object {
        const val TAG = "PssViewModel"
    }
}
