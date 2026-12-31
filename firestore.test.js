const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_je_01";
const ADMIN_EMAIL = "saniyabadnagre75@gmail.com";
const SUP_UID = "sup_01";
const EMP_UID = "emp_01";
const OTHER_EMP_UID = "emp_02";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

async function seedRoles() {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    const t = pastDate(60000);
    await db.collection("users").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      email: ADMIN_EMAIL,
      displayName: "Junior Engineer",
      role: "ADMIN",
      status: "ACTIVE",
      createdAt: t,
      updatedAt: t,
    });
    await db.collection("users").doc(SUP_UID).set({
      userId: SUP_UID,
      email: "sup@valsangpss.local",
      displayName: "Site Supervisor",
      role: "SUPERVISOR",
      status: "ACTIVE",
      createdAt: t,
      updatedAt: t,
    });
    await db.collection("users").doc(EMP_UID).set({
      userId: EMP_UID,
      email: "emp1@valsangpss.local",
      displayName: "Ravi Patil",
      role: "EMPLOYEE",
      supervisorUid: SUP_UID,
      status: "ACTIVE",
      createdAt: t,
      updatedAt: t,
    });
  });
}

test("Unauthenticated users cannot read or write any collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(EMP_UID).get());
  await assertFails(db.collection("attendance").where("userId", "==", EMP_UID).get());
  await assertFails(db.collection("site_settings").doc("valsang_pss").get());
  await assertFails(db.collection("audit_logs").get());
});

test("Employee cannot self-assign ADMIN role or spoof email", async () => {
  const spoofDb = testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  const t = pastDate();

  await assertFails(
    spoofDb.collection("users").doc("spoof_uid").set({
      userId: "spoof_uid",
      email: ADMIN_EMAIL,
      displayName: "Spoofer",
      role: "ADMIN",
      status: "ACTIVE",
      createdAt: t,
      updatedAt: t,
    })
  );

  const empDb = testEnv.authenticatedContext(EMP_UID, {
    email: "emp@example.com",
    email_verified: true,
  }).firestore();

  await assertFails(
    empDb.collection("users").doc(EMP_UID).set({
      userId: EMP_UID,
      email: "emp@example.com",
      displayName: "Worker",
      role: "SUPERVISOR",
      status: "ACTIVE",
      createdAt: t,
      updatedAt: t,
    })
  );

  await assertSucceeds(
    empDb.collection("users").doc(EMP_UID).set({
      userId: EMP_UID,
      email: "emp@example.com",
      displayName: "Worker",
      role: "EMPLOYEE",
      status: "ACTIVE",
      createdAt: t,
      updatedAt: t,
    })
  );
});

test("Bootstrapped verified JE/Admin can create admin profile, site settings, contractors, shifts", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const t = pastDate();

  await assertSucceeds(
    adminDb.collection("users").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      email: ADMIN_EMAIL,
      displayName: "Saniya JE",
      role: "ADMIN",
      status: "ACTIVE",
      createdAt: t,
      updatedAt: t,
    })
  );

  await assertSucceeds(
    adminDb.collection("site_settings").doc("valsang_pss").set({
      siteName: "Valsang Pull-in Substation",
      substationLabel: "110/33 kV Electrical Substation",
      operatorName: "ReNew Energy",
      latitude: 17.5234,
      longitude: 76.0123,
      geofenceRadiusMeters: 200,
      maxGpsAccuracyMeters: 100,
      geofenceConfigured: true,
      workingDaysPerWeek: 6,
      updatedBy: ADMIN_UID,
      createdAt: t,
      updatedAt: t,
    })
  );

  await assertSucceeds(
    adminDb.collection("contractors").doc("ctr_01").set({
      contractorCode: "CTR-001",
      companyName: "Shree Electricals",
      contactPerson: "Anil Deshmukh",
      mobile: "9876543210",
      workCategory: "Electrical Maintenance",
      employeeCount: 12,
      active: true,
      createdBy: ADMIN_UID,
      createdAt: t,
      updatedAt: t,
    })
  );

  // Reject ghost field / @DocumentId 'id' leakage
  await assertFails(
    adminDb.collection("contractors").doc("ctr_bad").set({
      id: "ctr_bad",
      contractorCode: "CTR-002",
      companyName: "Bad Corp",
      contactPerson: "X",
      mobile: "9876543210",
      workCategory: "Civil",
      employeeCount: 5,
      active: true,
      createdBy: ADMIN_UID,
      createdAt: t,
      updatedAt: t,
    })
  );
});

test("Employee GPS attendance check-in/out enforces deterministic ID, ownership, and no duplicate", async () => {
  await seedRoles();
  const empDb = testEnv.authenticatedContext(EMP_UID).firestore();
  const t = pastDate(10000);
  const dateKey = "2026-12-30";
  const docId = `${EMP_UID}_${dateKey}`;

  // Reject non-VERIFIED check-in by employee
  await assertFails(
    empDb.collection("attendance").doc(docId).set({
      userId: EMP_UID,
      employeeCode: "EMP-01",
      employeeName: "Ravi Patil",
      supervisorUid: SUP_UID,
      dateKey,
      checkInTime: t,
      checkInLat: 17.5234,
      checkInLng: 76.0123,
      checkInAccuracyM: 12.5,
      checkInDistanceM: 350.0,
      workingMinutes: 0,
      locationVerification: "OUTSIDE_GEOFENCE",
      status: "Present",
      createdAt: t,
      updatedAt: t,
    })
  );

  // Valid verified check-in succeeds
  await assertSucceeds(
    empDb.collection("attendance").doc(docId).set({
      userId: EMP_UID,
      employeeCode: "EMP-01",
      employeeName: "Ravi Patil",
      supervisorUid: SUP_UID,
      dateKey,
      checkInTime: t,
      checkInLat: 17.5234,
      checkInLng: 76.0123,
      checkInAccuracyM: 10.0,
      checkInDistanceM: 45.0,
      workingMinutes: 0,
      locationVerification: "VERIFIED",
      status: "Present",
      createdAt: t,
      updatedAt: t,
    })
  );

  // Check-out partial update succeeds once
  const outT = pastDate(2000);
  await assertSucceeds(
    empDb.collection("attendance").doc(docId).update({
      checkOutTime: outT,
      checkOutLat: 17.5235,
      checkOutLng: 76.0124,
      checkOutAccuracyM: 9.0,
      checkOutDistanceM: 40.0,
      workingMinutes: 480,
      status: "Present",
      updatedAt: outT,
    })
  );

  // Duplicate / second check-out denied
  await assertFails(
    empDb.collection("attendance").doc(docId).update({
      checkOutTime: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Employee filtered query succeeds; unfiltered query fails
  await assertSucceeds(
    empDb.collection("attendance").where("userId", "==", EMP_UID).get()
  );
  await assertFails(empDb.collection("attendance").get());
});

test("Supervisor sees assigned crew only; audit logs are append-only", async () => {
  await seedRoles();
  const supDb = testEnv.authenticatedContext(SUP_UID).firestore();
  const empDb = testEnv.authenticatedContext(EMP_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const t = pastDate();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("attendance").doc(`${EMP_UID}_2026-12-30`).set({
      userId: EMP_UID,
      employeeCode: "EMP-01",
      employeeName: "Ravi Patil",
      supervisorUid: SUP_UID,
      dateKey: "2026-12-30",
      checkInTime: t,
      checkInLat: 17.5,
      checkInLng: 76.0,
      checkInAccuracyM: 12,
      checkInDistanceM: 30,
      workingMinutes: 0,
      locationVerification: "VERIFIED",
      status: "Present",
      createdAt: t,
      updatedAt: t,
    });
  });

  await assertSucceeds(
    supDb.collection("attendance").where("supervisorUid", "==", SUP_UID).get()
  );
  await assertFails(supDb.collection("attendance").get());

  // Audit logs: create ok, update/delete denied, employee list denied, admin list ok
  await assertSucceeds(
    empDb.collection("audit_logs").doc("log_1").set({
      actorUid: EMP_UID,
      actorName: "Ravi Patil",
      actorRole: "EMPLOYEE",
      action: "CHECK_IN",
      targetType: "attendance",
      targetId: `${EMP_UID}_2026-12-30`,
      reason: "Daily GPS check-in",
      createdAt: t,
    })
  );
  await assertFails(empDb.collection("audit_logs").get());
  await assertFails(adminDb.collection("audit_logs").doc("log_1").delete());
  await assertSucceeds(adminDb.collection("audit_logs").get());

  // Cross-user leave read denied
  await assertSucceeds(
    empDb.collection("leave_requests").doc("lv_1").set({
      userId: EMP_UID,
      employeeCode: "EMP-01",
      employeeName: "Ravi Patil",
      supervisorUid: SUP_UID,
      leaveType: "Paid Leave",
      fromDate: "2026-12-31",
      toDate: "2026-12-31",
      reason: "Personal work",
      status: "PENDING",
      createdAt: t,
      updatedAt: t,
    })
  );
  const otherDb = testEnv.authenticatedContext(OTHER_EMP_UID).firestore();
  await assertFails(otherDb.collection("leave_requests").doc("lv_1").get());
  await assertSucceeds(
    supDb.collection("leave_requests").doc("lv_1").update({
      status: "RECOMMENDED",
      supervisorRemarks: "Covered by relief crew",
      reviewedBy: SUP_UID,
      updatedAt: pastDate(1000),
    })
  );
});

test("Tampered future timestamp is rejected", async () => {
  await seedRoles();
  const empDb = testEnv.authenticatedContext(EMP_UID).firestore();
  await assertFails(
    empDb.collection("notifications").doc("n_future").set({
      userId: EMP_UID,
      title: "Bad",
      message: "Future timestamp",
      type: "SYSTEM",
      readFlag: false,
      createdAt: new Date(Date.now() + 60000),
    })
  );
});
