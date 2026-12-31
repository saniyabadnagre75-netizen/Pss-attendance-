package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val BOOTSTRAPPED_ADMIN_EMAIL = "saniyabadnagre75@gmail.com"
const val SITE_SETTINGS_DOC_ID = "valsang_pss"

enum class UserRole(val label: String) {
    EMPLOYEE("Employee"),
    SUPERVISOR("Supervisor"),
    ADMIN("JE / Admin");

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: EMPLOYEE
    }
}

val WORK_CATEGORIES = listOf(
    "Electrical Maintenance",
    "Civil",
    "Housekeeping",
    "Security",
    "Line Maintenance",
    "Transformer Maintenance",
    "General Maintenance",
    "Other"
)

val ATTENDANCE_STATUSES = listOf(
    "Present",
    "Absent",
    "Half Day",
    "Weekly Off",
    "Paid Leave",
    "Unpaid Leave",
    "Holiday",
    "Late Entry",
    "Early Exit",
    "On Duty"
)

val LEAVE_TYPES = listOf(
    "Paid Leave",
    "Unpaid Leave",
    "On Duty",
    "Weekly Off"
)

val WEEK_DAYS = listOf(
    "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val employeeCode: String = "",
    val mobile: String = "",
    val role: String = UserRole.EMPLOYEE.name,
    val contractorId: String = "",
    val contractorName: String = "",
    val supervisorUid: String = "",
    val designation: String = "",
    val department: String = "",
    val shiftId: String = "",
    val shiftName: String = "",
    val status: String = "ACTIVE",
    val joiningDate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun roleEnum(): UserRole = UserRole.fromRaw(role)
}

@Keep
@IgnoreExtraProperties
data class Contractor(
    @DocumentId val id: String = "",
    val contractorCode: String = "",
    val companyName: String = "",
    val contactPerson: String = "",
    val mobile: String = "",
    val workCategory: String = WORK_CATEGORIES.first(),
    val employeeCount: Long = 0L,
    val active: Boolean = true,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Employee(
    @DocumentId val id: String = "",
    val employeeCode: String = "",
    val fullName: String = "",
    val email: String = "",
    val mobile: String = "",
    val contractorId: String = "",
    val contractorName: String = "",
    val designation: String = "",
    val department: String = "",
    val workCategory: String = WORK_CATEGORIES.first(),
    val joiningDate: String = "",
    val shiftId: String = "",
    val shiftName: String = "",
    val supervisorUid: String = "",
    val supervisorName: String = "",
    val linkedUserId: String = "",
    val status: String = "ACTIVE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Shift(
    @DocumentId val id: String = "",
    val name: String = "",
    val code: String = "",
    val startTime: String = "09:00",
    val endTime: String = "18:00",
    val graceMinutes: Long = 15L,
    val breakMinutes: Long = 60L,
    val weeklyOffDay: String = "Sunday",
    val crossesMidnight: Boolean = false,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SiteSettings(
    @DocumentId val id: String = "",
    val siteName: String = "Valsang Pull-in Substation",
    val substationLabel: String = "110/33 kV Electrical Substation",
    val operatorName: String = "ReNew Energy",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val geofenceRadiusMeters: Double = 200.0,
    val maxGpsAccuracyMeters: Double = 100.0,
    val geofenceConfigured: Boolean = false,
    val workingDaysPerWeek: Long = 6L,
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AttendanceRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val employeeId: String = "",
    val employeeCode: String = "",
    val employeeName: String = "",
    val contractorId: String = "",
    val contractorName: String = "",
    val designation: String = "",
    val dateKey: String = "",
    val shiftId: String = "",
    val shiftName: String = "",
    val supervisorUid: String = "",
    val supervisorName: String = "",
    val checkInTime: Timestamp? = null,
    val checkInLat: Double = 0.0,
    val checkInLng: Double = 0.0,
    val checkInAccuracyM: Double = 0.0,
    val checkInDistanceM: Double = 0.0,
    val checkOutTime: Timestamp? = null,
    val checkOutLat: Double? = null,
    val checkOutLng: Double? = null,
    val checkOutAccuracyM: Double? = null,
    val checkOutDistanceM: Double? = null,
    val workingMinutes: Long = 0L,
    val locationVerification: String = "VERIFIED",
    val status: String = "Present",
    val remarks: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AttendanceAttempt(
    @DocumentId val id: String = "",
    val userId: String = "",
    val employeeName: String = "",
    val contractorName: String = "",
    val supervisorUid: String = "",
    val attemptType: String = "CHECK_IN",
    val dateKey: String = "",
    val reason: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracyM: Double? = null,
    val distanceM: Double? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LeaveRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val employeeCode: String = "",
    val employeeName: String = "",
    val contractorName: String = "",
    val supervisorUid: String = "",
    val leaveType: String = "Paid Leave",
    val fromDate: String = "",
    val toDate: String = "",
    val reason: String = "",
    val status: String = "PENDING",
    val supervisorRemarks: String = "",
    val adminRemarks: String = "",
    val reviewedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AttendanceCorrection(
    @DocumentId val id: String = "",
    val attendanceId: String = "",
    val userId: String = "",
    val employeeName: String = "",
    val contractorName: String = "",
    val supervisorUid: String = "",
    val dateKey: String = "",
    val requestedStatus: String = "Present",
    val requestedCheckIn: String = "",
    val requestedCheckOut: String = "",
    val reason: String = "",
    val status: String = "PENDING",
    val reviewerRemarks: String = "",
    val reviewedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NotificationItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val message: String = "",
    val type: String = "SYSTEM",
    val readFlag: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val actorRole: String = "",
    val action: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val reason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class MonthlyEmployeeSummary(
    val userId: String,
    val employeeCode: String,
    val employeeName: String,
    val contractorName: String,
    val designation: String,
    val calendarDays: Int,
    val workingDays: Int,
    val presentDays: Int,
    val absentDays: Int,
    val halfDays: Int,
    val weeklyOffDays: Int,
    val paidLeaveDays: Int,
    val unpaidLeaveDays: Int,
    val totalWorkingMinutes: Long,
    val attendancePercent: Double
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
