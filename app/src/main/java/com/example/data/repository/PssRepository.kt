package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.location.ShiftCalculator
import com.example.data.model.AttendanceAttempt
import com.example.data.model.AttendanceCorrection
import com.example.data.model.AttendanceRecord
import com.example.data.model.BOOTSTRAPPED_ADMIN_EMAIL
import com.example.data.model.Contractor
import com.example.data.model.Employee
import com.example.data.model.LeaveRequest
import com.example.data.model.NotificationItem
import com.example.data.model.SITE_SETTINGS_DOC_ID
import com.example.data.model.Shift
import com.example.data.model.SiteSettings
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.AuditLog
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date

class PssRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun <T> Flow<T>.logFirestoreErrors(op: OperationType, path: String, expectedUid: String): Flow<T> =
        this.catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            val toLog = fsErr ?: (error as? Exception)
            if (toLog != null && auth.currentUser?.uid == expectedUid) {
                handleFirestoreError(toLog, op, path)
            }
            throw error
        }

    // --- 1. USER PROFILES ---
    fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
        val currentUid = requireUserId()
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.GET, path, currentUid)
        )
    }

    fun observeUsersForRole(role: UserRole, uid: String): Flow<List<UserProfile>> = flow {
        val currentUid = requireUserId()
        val path = "users"
        val query: Query = when (role) {
            UserRole.ADMIN -> db.collection(path)
            UserRole.SUPERVISOR -> db.collection(path).whereEqualTo("supervisorUid", uid)
            UserRole.EMPLOYEE -> {
                emit(emptyList())
                return@flow
            }
        }
        emitAll(
            query.snapshots()
                .map { snap -> snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.LIST, path, currentUid)
        )
    }

    suspend fun ensureUserProfile(user: FirebaseUser): Result<UserProfile> {
        val path = "users/${user.uid}"
        return try {
            val uid = requireUserId()
            check(uid == user.uid) { "Authenticated user mismatch." }
            val ref = db.collection("users").document(uid)
            val snap = ref.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                return Result.success(existing ?: UserProfile(userId = uid))
            }
            val isBootstrap = user.email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true) && user.isEmailVerified
            val assignedRole = if (isBootstrap) UserRole.ADMIN.name else UserRole.EMPLOYEE.name
            val payload = mapOf(
                "userId" to uid,
                "email" to (user.email ?: "user@valsangpss.local"),
                "displayName" to (user.displayName?.takeIf { it.isNotBlank() } ?: user.email?.substringBefore("@") ?: "PSS Member"),
                "role" to assignedRole,
                "status" to "ACTIVE",
                "employeeCode" to if (isBootstrap) "JE-ADMIN-01" else "EMP-${uid.take(6).uppercase()}",
                "designation" to if (isBootstrap) "Junior Engineer" else "Site Personnel",
                "department" to if (isBootstrap) "Operations & Maintenance" else "Contractor Crew",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            val created = ref.get().await()
                .toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: UserProfile(userId = uid, email = user.email ?: "", role = assignedRole)
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateOwnProfile(displayName: String, mobile: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            require(displayName.trim().length in 1..100) { "Display name must be 1 to 100 characters." }
            val payload = mapOf(
                "displayName" to displayName.trim(),
                "mobile" to mobile.trim().take(20),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminUpdateUserAssignment(
        targetUid: String,
        role: UserRole,
        status: String,
        contractorId: String,
        contractorName: String,
        supervisorUid: String,
        designation: String,
        shiftId: String,
        shiftName: String,
        employeeCode: String,
        actor: UserProfile
    ): Result<Unit> {
        val path = "users/$targetUid"
        return try {
            requireUserId()
            val updates = mapOf(
                "role" to role.name,
                "status" to if (status == "INACTIVE") "INACTIVE" else "ACTIVE",
                "contractorId" to contractorId.trim().take(128),
                "contractorName" to contractorName.trim().take(120),
                "supervisorUid" to supervisorUid.trim().take(128),
                "designation" to designation.trim().take(80),
                "shiftId" to shiftId.trim().take(128),
                "shiftName" to shiftName.trim().take(80),
                "employeeCode" to employeeCode.trim().take(40),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(targetUid).update(updates).await()
            logAuditInternal(actor, "UPDATE_USER_ROLE", "user", targetUid, "Assigned role ${role.name}, contractor $contractorName")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- 2. CONTRACTORS ---
    fun observeContractors(role: UserRole): Flow<List<Contractor>> = flow {
        val currentUid = requireUserId()
        if (role == UserRole.EMPLOYEE) {
            emit(emptyList())
            return@flow
        }
        val path = "contractors"
        emitAll(
            db.collection(path).snapshots()
                .map { snap -> snap.toObjects(Contractor::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.LIST, path, currentUid)
        )
    }

    suspend fun saveContractor(contractor: Contractor, actor: UserProfile): Result<Unit> {
        val path = "contractors"
        return try {
            val uid = requireUserId()
            require(contractor.companyName.isNotBlank()) { "Company name is required." }
            require(contractor.contractorCode.isNotBlank()) { "Contractor ID code is required." }
            require(contractor.contactPerson.isNotBlank()) { "Contact person is required." }
            require(contractor.mobile.length in 6..20) { "Enter a valid mobile number (6-20 chars)." }

            val isNew = contractor.id.isBlank()
            val ref = if (isNew) db.collection(path).document() else db.collection(path).document(contractor.id)
            if (isNew) {
                val payload = mapOf(
                    "contractorCode" to contractor.contractorCode.trim().take(40),
                    "companyName" to contractor.companyName.trim().take(120),
                    "contactPerson" to contractor.contactPerson.trim().take(100),
                    "mobile" to contractor.mobile.trim().take(20),
                    "workCategory" to contractor.workCategory,
                    "employeeCount" to contractor.employeeCount.coerceIn(0L, 10000L),
                    "active" to contractor.active,
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
                logAuditInternal(actor, "CREATE_CONTRACTOR", "contractor", ref.id, "Added contractor ${contractor.companyName}")
            } else {
                val updates = mapOf(
                    "contractorCode" to contractor.contractorCode.trim().take(40),
                    "companyName" to contractor.companyName.trim().take(120),
                    "contactPerson" to contractor.contactPerson.trim().take(100),
                    "mobile" to contractor.mobile.trim().take(20),
                    "workCategory" to contractor.workCategory,
                    "employeeCount" to contractor.employeeCount.coerceIn(0L, 10000L),
                    "active" to contractor.active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.update(updates).await()
                logAuditInternal(actor, "UPDATE_CONTRACTOR", "contractor", ref.id, "Updated contractor ${contractor.companyName}")
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- 3. EMPLOYEES ---
    fun observeEmployees(role: UserRole, uid: String): Flow<List<Employee>> = flow {
        val currentUid = requireUserId()
        val path = "employees"
        val query: Query = when (role) {
            UserRole.ADMIN -> db.collection(path)
            UserRole.SUPERVISOR -> db.collection(path).whereEqualTo("supervisorUid", uid)
            UserRole.EMPLOYEE -> db.collection(path).whereEqualTo("linkedUserId", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap -> snap.toObjects(Employee::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.LIST, path, currentUid)
        )
    }

    suspend fun saveEmployee(emp: Employee, actor: UserProfile): Result<Unit> {
        val path = "employees"
        return try {
            requireUserId()
            require(emp.employeeCode.isNotBlank()) { "Employee ID is required." }
            require(emp.fullName.isNotBlank()) { "Full name is required." }
            require(emp.mobile.length in 6..20) { "Enter a valid mobile number." }
            require(emp.contractorId.isNotBlank()) { "Select a contractor company." }
            val isNew = emp.id.isBlank()
            val ref = if (isNew) db.collection(path).document() else db.collection(path).document(emp.id)
            val baseMap = mutableMapOf<String, Any?>(
                "employeeCode" to emp.employeeCode.trim().take(40),
                "fullName" to emp.fullName.trim().take(100),
                "mobile" to emp.mobile.trim().take(20),
                "contractorId" to emp.contractorId.trim().take(128),
                "contractorName" to emp.contractorName.trim().take(120),
                "designation" to emp.designation.trim().ifBlank { "Technician" }.take(80),
                "department" to emp.department.trim().ifBlank { "O&M" }.take(80),
                "workCategory" to emp.workCategory.take(60),
                "joiningDate" to emp.joiningDate.ifBlank { ShiftCalculator.todayKey() }.take(20),
                "status" to if (emp.status == "INACTIVE") "INACTIVE" else "ACTIVE",
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (emp.email.isNotBlank()) baseMap["email"] = emp.email.trim().take(120)
            if (emp.shiftId.isNotBlank()) baseMap["shiftId"] = emp.shiftId.trim().take(128)
            if (emp.shiftName.isNotBlank()) baseMap["shiftName"] = emp.shiftName.trim().take(80)
            if (emp.supervisorUid.isNotBlank()) baseMap["supervisorUid"] = emp.supervisorUid.trim().take(128)
            if (emp.supervisorName.isNotBlank()) baseMap["supervisorName"] = emp.supervisorName.trim().take(100)
            if (emp.linkedUserId.isNotBlank()) baseMap["linkedUserId"] = emp.linkedUserId.trim().take(128)

            @Suppress("UNCHECKED_CAST")
            val cleanMap = baseMap.filterValues { it != null } as MutableMap<String, Any>
            if (isNew) {
                cleanMap["createdAt"] = FieldValue.serverTimestamp()
                ref.set(cleanMap).await()
                logAuditInternal(actor, "CREATE_EMPLOYEE", "employee", ref.id, "Added ${emp.employeeCode} ${emp.fullName}")
            } else {
                ref.update(cleanMap).await()
                logAuditInternal(actor, "UPDATE_EMPLOYEE", "employee", ref.id, "Updated ${emp.employeeCode} ${emp.fullName}")
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- 4. SHIFTS ---
    fun observeShifts(role: UserRole): Flow<List<Shift>> = flow {
        val currentUid = requireUserId()
        val path = "shifts"
        val query: Query = if (role == UserRole.ADMIN) {
            db.collection(path)
        } else {
            db.collection(path).whereEqualTo("active", true)
        }
        emitAll(
            query.snapshots()
                .map { snap -> snap.toObjects(Shift::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.LIST, path, currentUid)
        )
    }

    suspend fun saveShift(shift: Shift, actor: UserProfile): Result<Unit> {
        val path = "shifts"
        return try {
            requireUserId()
            require(shift.name.isNotBlank()) { "Shift name is required." }
            require(shift.startTime.length == 5 && shift.endTime.length == 5) { "Use HH:mm format (e.g. 09:00)." }
            val isNew = shift.id.isBlank()
            val ref = if (isNew) db.collection(path).document() else db.collection(path).document(shift.id)
            val payload = mutableMapOf<String, Any>(
                "name" to shift.name.trim().take(60),
                "code" to shift.code.trim().ifBlank { shift.name.take(6).uppercase() }.take(20),
                "startTime" to shift.startTime,
                "endTime" to shift.endTime,
                "graceMinutes" to shift.graceMinutes.coerceIn(0L, 180L),
                "breakMinutes" to shift.breakMinutes.coerceIn(0L, 240L),
                "weeklyOffDay" to shift.weeklyOffDay.take(20),
                "crossesMidnight" to shift.crossesMidnight,
                "active" to shift.active,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNew) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                ref.set(payload).await()
                logAuditInternal(actor, "CREATE_SHIFT", "shift", ref.id, "Created shift ${shift.name}")
            } else {
                ref.update(payload).await()
                logAuditInternal(actor, "UPDATE_SHIFT", "shift", ref.id, "Updated shift ${shift.name}")
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createDefaultShifts(actor: UserProfile): Result<Unit> {
        val defaults = listOf(
            Shift(name = "General Shift", code = "GEN", startTime = "09:00", endTime = "18:00", graceMinutes = 15, breakMinutes = 60, weeklyOffDay = "Sunday", crossesMidnight = false, active = true),
            Shift(name = "Day Shift", code = "DAY", startTime = "06:00", endTime = "14:00", graceMinutes = 10, breakMinutes = 30, weeklyOffDay = "Sunday", crossesMidnight = false, active = true),
            Shift(name = "Night Shift", code = "NGT", startTime = "22:00", endTime = "06:00", graceMinutes = 10, breakMinutes = 30, weeklyOffDay = "Sunday", crossesMidnight = true, active = true)
        )
        return try {
            defaults.forEach { shift ->
                val res = saveShift(shift, actor)
                if (res.isFailure) return res
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- 5. SITE SETTINGS ---
    fun observeSiteSettings(): Flow<SiteSettings?> = flow {
        val currentUid = requireUserId()
        val path = "site_settings/$SITE_SETTINGS_DOC_ID"
        emitAll(
            db.collection("site_settings").document(SITE_SETTINGS_DOC_ID)
                .snapshots()
                .map { it.toObject(SiteSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.GET, path, currentUid)
        )
    }

    suspend fun saveSiteSettings(settings: SiteSettings, actor: UserProfile): Result<Unit> {
        val path = "site_settings/$SITE_SETTINGS_DOC_ID"
        return try {
            val uid = requireUserId()
            require(settings.latitude in -90.0..90.0) { "Latitude must be between -90 and 90." }
            require(settings.longitude in -180.0..180.0) { "Longitude must be between -180 and 180." }
            require(settings.geofenceRadiusMeters in 10.0..5000.0) { "Geofence radius must be 10m to 5000m." }
            val ref = db.collection("site_settings").document(SITE_SETTINGS_DOC_ID)
            val snap = ref.get().await()
            val payload = mutableMapOf<String, Any>(
                "siteName" to settings.siteName.trim().ifBlank { "Valsang Pull-in Substation" }.take(120),
                "substationLabel" to settings.substationLabel.trim().ifBlank { "110/33 kV Electrical Substation" }.take(120),
                "operatorName" to settings.operatorName.trim().ifBlank { "ReNew Energy" }.take(100),
                "latitude" to settings.latitude,
                "longitude" to settings.longitude,
                "geofenceRadiusMeters" to settings.geofenceRadiusMeters,
                "maxGpsAccuracyMeters" to settings.maxGpsAccuracyMeters.coerceIn(5.0, 500.0),
                "geofenceConfigured" to settings.geofenceConfigured,
                "workingDaysPerWeek" to settings.workingDaysPerWeek.coerceIn(1L, 7L),
                "updatedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (snap.exists()) {
                ref.update(payload).await()
            } else {
                payload["createdAt"] = FieldValue.serverTimestamp()
                ref.set(payload).await()
            }
            logAuditInternal(
                actor,
                "UPDATE_SITE_SETTINGS",
                "site_settings",
                SITE_SETTINGS_DOC_ID,
                "Geofence ${settings.geofenceRadiusMeters.toInt()}m at (${"%.5f".format(settings.latitude)}, ${"%.5f".format(settings.longitude)})"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- 6. ATTENDANCE ---
    fun observeAttendance(role: UserRole, uid: String): Flow<List<AttendanceRecord>> = flow {
        val currentUid = requireUserId()
        val path = "attendance"
        val query: Query = when (role) {
            UserRole.ADMIN -> db.collection(path)
            UserRole.SUPERVISOR -> db.collection(path).whereEqualTo("supervisorUid", uid)
            UserRole.EMPLOYEE -> db.collection(path).whereEqualTo("userId", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap -> snap.toObjects(AttendanceRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.LIST, path, currentUid)
        )
    }

    suspend fun checkInWithGps(
        profile: UserProfile,
        shift: Shift?,
        lat: Double,
        lng: Double,
        accuracyM: Double,
        distanceM: Double
    ): Result<String> {
        val dateKey = ShiftCalculator.todayKey()
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docId = "${uid}_${dateKey}"
        val path = "attendance/$docId"
        return try {
            val existing = db.collection("attendance").document(docId).get().await()
            if (existing.exists()) {
                recordFailedAttemptInternal(profile, "CHECK_IN", dateKey, "Duplicate Check-in blocked", lat, lng, accuracyM, distanceM)
                return Result.failure(IllegalStateException("You have already checked in for $dateKey."))
            }
            val late = ShiftCalculator.isLateEntry(Date(), shift)
            val status = if (late) "Late Entry" else "Present"

            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "employeeCode" to profile.employeeCode.ifBlank { "EMP-${uid.take(6).uppercase()}" }.take(40),
                "employeeName" to profile.displayName.ifBlank { profile.email }.take(100),
                "dateKey" to dateKey,
                "checkInTime" to FieldValue.serverTimestamp(),
                "checkInLat" to lat,
                "checkInLng" to lng,
                "checkInAccuracyM" to accuracyM.coerceIn(0.0, 5000.0),
                "checkInDistanceM" to distanceM.coerceAtLeast(0.0),
                "workingMinutes" to 0L,
                "locationVerification" to "VERIFIED",
                "status" to status,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (profile.contractorId.isNotBlank()) payload["contractorId"] = profile.contractorId
            if (profile.contractorName.isNotBlank()) payload["contractorName"] = profile.contractorName
            if (profile.designation.isNotBlank()) payload["designation"] = profile.designation
            if (shift != null && shift.id.isNotBlank()) {
                payload["shiftId"] = shift.id
                payload["shiftName"] = shift.name
            } else if (profile.shiftName.isNotBlank()) {
                payload["shiftName"] = profile.shiftName
            }
            if (profile.supervisorUid.isNotBlank()) payload["supervisorUid"] = profile.supervisorUid

            @Suppress("UNCHECKED_CAST")
            val clean = payload.filterValues { it != null } as Map<String, Any>
            db.collection("attendance").document(docId).set(clean).await()

            createNotificationInternal(
                recipientUid = uid,
                title = if (late) "Late Entry Recorded" else "Check-in Verified",
                message = "GPS verified (${distanceM.toInt()} m from PSS, ±${accuracyM.toInt()} m) for $dateKey.",
                type = if (late) "LATE_ENTRY" else "CHECK_IN"
            )
            logAuditInternal(profile, "CHECK_IN", "attendance", docId, "GPS verified check-in ($status)")
            Result.success(status)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun checkOutWithGps(
        profile: UserProfile,
        existingRecord: AttendanceRecord,
        shift: Shift?,
        lat: Double,
        lng: Double,
        accuracyM: Double,
        distanceM: Double
    ): Result<String> {
        val docId = existingRecord.id.ifBlank { "${profile.userId}_${existingRecord.dateKey}" }
        val path = "attendance/$docId"
        return try {
            val uid = requireUserId()
            if (existingRecord.checkOutTime != null) {
                return Result.failure(IllegalStateException("Check-out is already recorded for ${existingRecord.dateKey}."))
            }
            val checkInDate = existingRecord.checkInTime?.toDate() ?: Date()
            val now = Date()
            val workMinutes = ShiftCalculator.calculateWorkingMinutes(checkInDate, now, shift)
            val newStatus = ShiftCalculator.determineCheckOutStatus(existingRecord.status, now, workMinutes, shift)

            val updates = mapOf(
                "checkOutTime" to FieldValue.serverTimestamp(),
                "checkOutLat" to lat,
                "checkOutLng" to lng,
                "checkOutAccuracyM" to accuracyM.coerceIn(0.0, 5000.0),
                "checkOutDistanceM" to distanceM.coerceAtLeast(0.0),
                "workingMinutes" to workMinutes.coerceIn(0L, 1440L),
                "status" to newStatus,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("attendance").document(docId).update(updates).await()

            createNotificationInternal(
                recipientUid = uid,
                title = "Check-out Verified",
                message = "Logged ${ShiftCalculator.formatDuration(workMinutes)} on ${existingRecord.dateKey} (${distanceM.toInt()} m from PSS).",
                type = "CHECK_OUT"
            )
            logAuditInternal(profile, "CHECK_OUT", "attendance", docId, "GPS verified check-out (${ShiftCalculator.formatDuration(workMinutes)})")
            Result.success(newStatus)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun supervisorUpdateRemarks(
        attendanceId: String,
        status: String,
        remarks: String,
        actor: UserProfile
    ): Result<Unit> {
        val path = "attendance/$attendanceId"
        return try {
            requireUserId()
            require(remarks.isNotBlank()) { "Remarks are required." }
            db.collection("attendance").document(attendanceId).update(
                mapOf(
                    "status" to status,
                    "remarks" to remarks.trim().take(400),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAuditInternal(actor, "ATTENDANCE_CORRECTION", "attendance", attendanceId, "$status — $remarks")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- 7. FAILED ATTEMPTS ---
    fun observeAttempts(role: UserRole, uid: String): Flow<List<AttendanceAttempt>> = flow {
        val currentUid = requireUserId()
        val path = "attendance_attempts"
        val query: Query = when (role) {
            UserRole.ADMIN -> db.collection(path)
            UserRole.SUPERVISOR -> db.collection(path).whereEqualTo("supervisorUid", uid)
            UserRole.EMPLOYEE -> db.collection(path).whereEqualTo("userId", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap -> snap.toObjects(AttendanceAttempt::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.LIST, path, currentUid)
        )
    }

    suspend fun recordFailedAttempt(
        profile: UserProfile,
        attemptType: String,
        reason: String,
        lat: Double? = null,
        lng: Double? = null,
        accuracyM: Double? = null,
        distanceM: Double? = null
    ): Result<Unit> = try {
        recordFailedAttemptInternal(profile, attemptType, ShiftCalculator.todayKey(), reason, lat, lng, accuracyM, distanceM)
        createNotificationInternal(
            recipientUid = profile.userId,
            title = "GPS Verification Failed",
            message = reason.take(380),
            type = "GPS_FAIL"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "attendance_attempts")
        Result.failure(e)
    }

    private suspend fun recordFailedAttemptInternal(
        profile: UserProfile,
        attemptType: String,
        dateKey: String,
        reason: String,
        lat: Double?,
        lng: Double?,
        accuracyM: Double?,
        distanceM: Double?
    ) {
        val uid = requireUserId()
        val payload = mutableMapOf<String, Any?>(
            "userId" to uid,
            "employeeName" to profile.displayName.ifBlank { profile.email }.take(100),
            "attemptType" to attemptType,
            "dateKey" to dateKey,
            "reason" to reason.take(200),
            "createdAt" to FieldValue.serverTimestamp()
        )
        if (profile.contractorName.isNotBlank()) payload["contractorName"] = profile.contractorName
        if (profile.supervisorUid.isNotBlank()) payload["supervisorUid"] = profile.supervisorUid
        if (lat != null) payload["latitude"] = lat
        if (lng != null) payload["longitude"] = lng
        if (accuracyM != null) payload["accuracyM"] = accuracyM
        if (distanceM != null) payload["distanceM"] = distanceM
        @Suppress("UNCHECKED_CAST")
        val clean = payload.filterValues { it != null } as Map<String, Any>
        db.collection("attendance_attempts").document().set(clean).await()
    }

    // --- 8. LEAVE REQUESTS ---
    fun observeLeaveRequests(role: UserRole, uid: String): Flow<List<LeaveRequest>> = flow {
        val currentUid = requireUserId()
        val path = "leave_requests"
        val query: Query = when (role) {
            UserRole.ADMIN -> db.collection(path)
            UserRole.SUPERVISOR -> db.collection(path).whereEqualTo("supervisorUid", uid)
            UserRole.EMPLOYEE -> db.collection(path).whereEqualTo("userId", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap -> snap.toObjects(LeaveRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.LIST, path, currentUid)
        )
    }

    suspend fun submitLeaveRequest(
        profile: UserProfile,
        leaveType: String,
        fromDate: String,
        toDate: String,
        reason: String
    ): Result<Unit> {
        val path = "leave_requests"
        return try {
            val uid = requireUserId()
            require(fromDate.length == 10 && toDate.length == 10) { "Use YYYY-MM-DD dates." }
            require(reason.isNotBlank()) { "Please provide a reason for leave." }
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "employeeCode" to profile.employeeCode.ifBlank { "EMP-${uid.take(6).uppercase()}" }.take(40),
                "employeeName" to profile.displayName.ifBlank { profile.email }.take(100),
                "leaveType" to leaveType,
                "fromDate" to fromDate,
                "toDate" to toDate,
                "reason" to reason.trim().take(400),
                "status" to "PENDING",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (profile.contractorName.isNotBlank()) payload["contractorName"] = profile.contractorName
            if (profile.supervisorUid.isNotBlank()) payload["supervisorUid"] = profile.supervisorUid
            val ref = db.collection(path).document()
            ref.set(payload).await()
            logAuditInternal(profile, "LEAVE_REQUESTED", "leave_request", ref.id, "$leaveType ($fromDate to $toDate)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun reviewLeaveRequest(
        req: LeaveRequest,
        newStatus: String,
        remarks: String,
        actor: UserProfile
    ): Result<Unit> {
        val path = "leave_requests/${req.id}"
        return try {
            val uid = requireUserId()
            val updates = mutableMapOf<String, Any>(
                "status" to newStatus,
                "reviewedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (actor.roleEnum() == UserRole.SUPERVISOR) {
                updates["supervisorRemarks"] = remarks.trim().take(300)
            } else {
                updates["adminRemarks"] = remarks.trim().take(300)
            }
            db.collection("leave_requests").document(req.id).update(updates).await()
            createNotificationInternal(
                recipientUid = req.userId,
                title = "Leave Request $newStatus",
                message = "${req.leaveType} (${req.fromDate} to ${req.toDate}): ${remarks.ifBlank { "Updated by ${actor.displayName}" }}",
                type = "LEAVE"
            )
            logAuditInternal(actor, "LEAVE_$newStatus", "leave_request", req.id, remarks.ifBlank { "Status changed to $newStatus" })
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- 9. ATTENDANCE CORRECTIONS ---
    fun observeCorrections(role: UserRole, uid: String): Flow<List<AttendanceCorrection>> = flow {
        val currentUid = requireUserId()
        val path = "attendance_corrections"
        val query: Query = when (role) {
            UserRole.ADMIN -> db.collection(path)
            UserRole.SUPERVISOR -> db.collection(path).whereEqualTo("supervisorUid", uid)
            UserRole.EMPLOYEE -> db.collection(path).whereEqualTo("userId", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap -> snap.toObjects(AttendanceCorrection::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.LIST, path, currentUid)
        )
    }

    suspend fun submitCorrectionRequest(
        profile: UserProfile,
        attendance: AttendanceRecord,
        requestedStatus: String,
        requestedCheckIn: String,
        requestedCheckOut: String,
        reason: String
    ): Result<Unit> {
        val path = "attendance_corrections"
        return try {
            val uid = requireUserId()
            require(reason.isNotBlank()) { "A reason is required for correction requests." }
            val payload = mutableMapOf<String, Any>(
                "attendanceId" to attendance.id,
                "userId" to uid,
                "employeeName" to profile.displayName.ifBlank { profile.email }.take(100),
                "dateKey" to attendance.dateKey,
                "requestedStatus" to requestedStatus,
                "reason" to reason.trim().take(400),
                "status" to "PENDING",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (profile.contractorName.isNotBlank()) payload["contractorName"] = profile.contractorName
            if (profile.supervisorUid.isNotBlank()) payload["supervisorUid"] = profile.supervisorUid
            if (requestedCheckIn.isNotBlank()) payload["requestedCheckIn"] = requestedCheckIn.take(20)
            if (requestedCheckOut.isNotBlank()) payload["requestedCheckOut"] = requestedCheckOut.take(20)
            val ref = db.collection(path).document()
            ref.set(payload).await()
            logAuditInternal(profile, "CORRECTION_REQUESTED", "attendance_correction", ref.id, reason)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun reviewCorrectionRequest(
        req: AttendanceCorrection,
        newStatus: String,
        remarks: String,
        actor: UserProfile
    ): Result<Unit> {
        val path = "attendance_corrections/${req.id}"
        return try {
            val uid = requireUserId()
            db.collection("attendance_corrections").document(req.id).update(
                mapOf(
                    "status" to newStatus,
                    "reviewerRemarks" to remarks.trim().take(300),
                    "reviewedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (newStatus == "APPROVED" && req.attendanceId.isNotBlank()) {
                db.collection("attendance").document(req.attendanceId).update(
                    mapOf(
                        "status" to req.requestedStatus,
                        "remarks" to "Correction approved: ${remarks.ifBlank { req.reason }}".take(400),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            createNotificationInternal(
                recipientUid = req.userId,
                title = "Correction Request $newStatus",
                message = "Date ${req.dateKey} (${req.requestedStatus}): ${remarks.ifBlank { "Reviewed by ${actor.displayName}" }}",
                type = "CORRECTION"
            )
            logAuditInternal(actor, "CORRECTION_$newStatus", "attendance_correction", req.id, remarks.ifBlank { req.reason })
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- 10. NOTIFICATIONS ---
    fun observeNotifications(uid: String): Flow<List<NotificationItem>> = flow {
        val currentUid = requireUserId()
        val path = "notifications"
        emitAll(
            db.collection(path).whereEqualTo("userId", uid)
                .snapshots()
                .map { snap -> snap.toObjects(NotificationItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.LIST, path, currentUid)
        )
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> = try {
        requireUserId()
        db.collection("notifications").document(notificationId)
            .update(mapOf("readFlag" to true)).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "notifications/$notificationId")
        Result.failure(e)
    }

    private suspend fun createNotificationInternal(
        recipientUid: String,
        title: String,
        message: String,
        type: String
    ) {
        runCatching {
            val payload = mapOf(
                "userId" to recipientUid,
                "title" to title.take(120),
                "message" to message.take(400),
                "type" to type,
                "readFlag" to false,
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("notifications").document().set(payload).await()
        }
    }

    // --- 11. AUDIT LOGS ---
    fun observeAuditLogs(role: UserRole): Flow<List<AuditLog>> = flow {
        val currentUid = requireUserId()
        if (role != UserRole.ADMIN) {
            emit(emptyList())
            return@flow
        }
        val path = "audit_logs"
        emitAll(
            db.collection(path).snapshots()
                .map { snap -> snap.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.LIST, path, currentUid)
        )
    }

    private suspend fun logAuditInternal(
        actor: UserProfile,
        action: String,
        targetType: String,
        targetId: String,
        reason: String
    ) {
        runCatching {
            val uid = auth.currentUser?.uid ?: return
            val payload = mapOf(
                "actorUid" to uid,
                "actorName" to actor.displayName.ifBlank { actor.email }.take(100),
                "actorRole" to actor.roleEnum().name,
                "action" to action.take(80),
                "targetType" to targetType.take(40),
                "targetId" to targetId.take(160),
                "reason" to reason.ifBlank { action }.take(400),
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("audit_logs").document().set(payload).await()
        }
    }
}
