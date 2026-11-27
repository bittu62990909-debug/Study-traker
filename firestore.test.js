const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_student_123";
const BOB_UID = "bob_student_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

function validUserProfile(uid) {
  const ts = pastDate(10000);
  return {
    userId: uid,
    displayName: "Aarav Sharma",
    studyTrack: "Competitive Exams",
    dailyDistractionHours: 4,
    dailyStudyTargetMinutes: 180,
    preferredStudyTime: "morning",
    onboardingCompleted: true,
    coins: 50,
    currentStreak: 1,
    bestStreak: 1,
    totalFocusMinutes: 25,
    distractionsBlocked: 3,
    strictMode: true,
    selectedTreeSpecies: "emerald_pine",
    unlockedSpecies: ["emerald_pine", "golden_ginkgo"],
    createdAt: ts,
    updatedAt: ts,
  };
}

function validSchedule(uid) {
  const ts = pastDate(10000);
  return {
    userId: uid,
    subject: "Physics",
    topic: "Electrostatics & Gauss Law",
    dayOfWeek: 2,
    startMinutesOfDay: 450,
    durationMinutes: 60,
    colorHex: "#34D399",
    reminderEnabled: true,
    reminderOffsetMinutes: 10,
    completed: false,
    notes: "Solve 20 NCERT problems",
    createdAt: ts,
    updatedAt: ts,
  };
}

function validGoal(uid) {
  const ts = pastDate(10000);
  return {
    userId: uid,
    title: "Master Organic Chemistry",
    subject: "Chemistry",
    targetMinutes: 600,
    completedMinutes: 60,
    targetSessions: 12,
    completedSessions: 2,
    deadlineEpochMs: Date.now() + 7 * 86400000,
    colorHex: "#F5B749",
    status: "active",
    createdAt: ts,
    updatedAt: ts,
  };
}

function validFocusSession(uid, withGoal = false) {
  const ts = pastDate(10000);
  const payload = {
    userId: uid,
    subject: "Mathematics",
    treeSpecies: "emerald_pine",
    plannedMinutes: 45,
    actualMinutes: 45,
    status: "grown",
    coinsEarned: 45,
    strictModeUsed: true,
    blockedAppsCount: 5,
    createdAt: ts,
    updatedAt: ts,
  };
  if (withGoal) {
    payload.goalId = "goal_001";
  }
  return payload;
}

function validBlockedApp(uid) {
  const ts = pastDate(10000);
  return {
    userId: uid,
    packageName: "com.instagram.android",
    appName: "Instagram",
    category: "Social",
    blockDuringFocus: true,
    dailyLimitMinutes: 30,
    blockedCount: 4,
    createdAt: ts,
    updatedAt: ts,
  };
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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any FocusGrove collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(validUserProfile(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("study_schedules").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("study_goals").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("focus_sessions").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("blocked_apps").get()
  );
});

test("UserProfile: owner can create, read, update allowed fields; rejects shadow fields & cross-user access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validUserProfile(ALICE_UID))
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Cross-user read & write blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      coins: 9999,
      updatedAt: pastDate(1000),
    })
  );

  // Action 1: Profile & onboarding update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      dailyStudyTargetMinutes: 240,
      strictMode: false,
      updatedAt: pastDate(1000),
    })
  );

  // Action 2: Rewards & species update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      coins: 150,
      currentStreak: 2,
      bestStreak: 2,
      totalFocusMinutes: 70,
      selectedTreeSpecies: "golden_ginkgo",
      updatedAt: pastDate(500),
    })
  );

  // Shadow update with ghost field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );

  // Immutable createdAt change rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      coins: 200,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("StudySchedules: owner CRUD & list succeed; cross-user and invalid payloads fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("study_schedules");

  // Empty list query succeeds for owner
  await assertSucceeds(col.get());

  // Create valid schedule (no @DocumentId `id` key)
  await assertSucceeds(col.doc("sched_1").set(validSchedule(ALICE_UID)));

  // Reject extra `id` field on create
  await assertFails(
    col.doc("sched_bad").set({ ...validSchedule(ALICE_UID), id: "sched_bad" })
  );

  // Partial update toggle completed
  await assertSucceeds(
    col.doc("sched_1").update({ completed: true, updatedAt: pastDate(1000) })
  );

  // Partial update reminder settings
  await assertSucceeds(
    col.doc("sched_1").update({
      reminderEnabled: false,
      reminderOffsetMinutes: 15,
      updatedAt: pastDate(500),
    })
  );

  // Cross-user list & delete fail
  const bobRef = bobDb.collection("users").doc(ALICE_UID).collection("study_schedules");
  await assertFails(bobRef.get());
  await assertFails(bobRef.doc("sched_1").delete());

  // Owner delete succeeds
  await assertSucceeds(col.doc("sched_1").delete());
});

test("StudyGoals: owner CRUD, progress update, and validation bounds enforced", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("study_goals");

  await assertSucceeds(col.doc("goal_1").set(validGoal(ALICE_UID)));
  await assertSucceeds(col.get());

  // Progress update succeeds
  await assertSucceeds(
    col.doc("goal_1").update({
      completedMinutes: 105,
      completedSessions: 3,
      status: "active",
      updatedAt: pastDate(1000),
    })
  );

  // Invalid status fails
  await assertFails(
    col.doc("goal_1").update({
      status: "archived",
      updatedAt: pastDate(500),
    })
  );

  // Delete succeeds
  await assertSucceeds(col.doc("goal_1").delete());
});

test("FocusSessions: grown/withered create & list succeed, updates locked (terminal state)", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("focus_sessions");

  // Create without optional goalId (omitted from payload)
  await assertSucceeds(col.doc("sess_1").set(validFocusSession(ALICE_UID, false)));

  // Create with optional goalId & withered status
  await assertSucceeds(
    col.doc("sess_2").set({
      ...validFocusSession(ALICE_UID, true),
      status: "withered",
      actualMinutes: 4,
      coinsEarned: 0,
    })
  );

  await assertSucceeds(col.get());

  // Terminal state lock: updating a recorded tree session is rejected
  await assertFails(
    col.doc("sess_2").update({
      status: "grown",
      coinsEarned: 50,
      updatedAt: pastDate(1000),
    })
  );
});

test("BlockedAppRules: owner create, toggle shield, increment blocked count, and packageName immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("blocked_apps");

  await assertSucceeds(col.doc("rule_insta").set(validBlockedApp(ALICE_UID)));
  await assertSucceeds(col.get());

  // Toggle blockDuringFocus & dailyLimitMinutes
  await assertSucceeds(
    col.doc("rule_insta").update({
      blockDuringFocus: false,
      dailyLimitMinutes: 45,
      updatedAt: pastDate(1000),
    })
  );

  // Increment blockedCount
  await assertSucceeds(
    col.doc("rule_insta").update({
      blockedCount: 5,
      updatedAt: pastDate(500),
    })
  );

  // Mutating immutable packageName fails
  await assertFails(
    col.doc("rule_insta").update({
      packageName: "com.other.app",
      updatedAt: pastDate(200),
    })
  );
});

test("Admin Panel: verified bootstrapped admin succeeds; spoofed unverified email & non-admin fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@student.edu",
    email_verified: true,
  }).firestore();

  const spoofedAdminDb = testEnv.authenticatedContext("spoof_uid", {
    email: "chhayad978@gmail.com",
    email_verified: false,
  }).firestore();

  const realAdminDb = testEnv.authenticatedContext("admin_uid_1", {
    email: "chhayad978@gmail.com",
    email_verified: true,
  }).firestore();

  // Seed student profile
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validUserProfile(ALICE_UID))
  );

  // Regular student cannot list all users or self-escalate to /admins
  await assertFails(aliceDb.collection("users").get());
  await assertFails(
    aliceDb.collection("admins").doc(ALICE_UID).set({
      email: "alice@student.edu",
      role: "admin",
      createdAt: pastDate(1000),
    })
  );

  // Spoofed unverified admin email MUST fail listing users and publishing announcements
  await assertFails(spoofedAdminDb.collection("users").get());
  await assertFails(
    spoofedAdminDb.collection("announcements").doc("ann_spoof").set({
      title: "Fake",
      message: "Should fail",
      category: "tip",
      active: true,
      authorUid: "spoof_uid",
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Verified bootstrapped admin can list users & award bonus coins
  await assertSucceeds(realAdminDb.collection("users").get());
  await assertSucceeds(
    realAdminDb.collection("users").doc(ALICE_UID).update({
      coins: 150,
      updatedAt: pastDate(500),
    })
  );

  // Verified admin can publish, toggle, and list announcements
  await assertSucceeds(
    realAdminDb.collection("announcements").doc("ann_1").set({
      title: "Board Exam Sprint",
      message: "Complete 3 focus trees today for double motivation!",
      category: "challenge",
      active: true,
      authorUid: "admin_uid_1",
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(realAdminDb.collection("announcements").get());

  // Student can query active announcements only (filtered query succeeds; unfiltered query fails)
  await assertSucceeds(
    aliceDb.collection("announcements").where("active", "==", true).get()
  );
  await assertFails(aliceDb.collection("announcements").get());
  await assertFails(aliceDb.collection("announcements").doc("ann_1").delete());

  // Admin can toggle and delete announcement
  await assertSucceeds(
    realAdminDb.collection("announcements").doc("ann_1").update({
      active: false,
      updatedAt: pastDate(300),
    })
  );
  await assertSucceeds(realAdminDb.collection("announcements").doc("ann_1").delete());
});

test("Subscriptions & Direct UPI Payments: Admin controls config & approvals; students cannot self-upgrade or tamper", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@student.edu",
    email_verified: true,
  }).firestore();

  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@student.edu",
    email_verified: true,
  }).firestore();

  const realAdminDb = testEnv.authenticatedContext("admin_uid_1", {
    email: "chhayad978@gmail.com",
    email_verified: true,
  }).firestore();

  // Student CANNOT self-create as Pro
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validUserProfile(ALICE_UID),
      subscriptionTier: "pro",
      subscriptionExpiresAtMs: Date.now() + 30 * 86400000,
    })
  );

  // Student CAN create as free
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validUserProfile(ALICE_UID))
  );

  // Student CANNOT self-upgrade via update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      subscriptionTier: "pro",
      subscriptionPlan: "yearly",
      subscriptionExpiresAtMs: Date.now() + 365 * 86400000,
      updatedAt: pastDate(500),
    })
  );

  // Student CANNOT modify /app_config/subscription
  const validConfig = {
    upiId: "focusgrove@okaxis",
    merchantName: "FocusGrove Academy",
    monthlyPriceInr: 99,
    quarterlyPriceInr: 249,
    yearlyPriceInr: 799,
    proGatingEnabled: true,
    supportNote: "Instant approval within 5 minutes",
    updatedAt: pastDate(1000),
  };
  await assertFails(
    aliceDb.collection("app_config").doc("subscription").set(validConfig)
  );

  // Admin CAN configure UPI ID & INR prices; student CAN read config
  await assertSucceeds(
    realAdminDb.collection("app_config").doc("subscription").set(validConfig)
  );
  await assertSucceeds(
    aliceDb.collection("app_config").doc("subscription").get()
  );

  // Student CANNOT submit a pre-approved payment request
  const validReq = {
    userId: ALICE_UID,
    studentName: "Aarav Sharma",
    studentEmail: "alice@student.edu",
    planKey: "monthly",
    durationDays: 30,
    amountInr: 99,
    utrNumber: "432198765432",
    upiIdPaidTo: "focusgrove@okaxis",
    status: "pending",
    adminNote: "",
    createdAt: pastDate(1000),
    updatedAt: pastDate(1000),
  };
  await assertFails(
    aliceDb.collection("payment_requests").doc("pay_cheat").set({
      ...validReq,
      status: "approved",
    })
  );

  // Student CAN submit a pending UPI payment request and list own requests
  await assertSucceeds(
    aliceDb.collection("payment_requests").doc("pay_1").set(validReq)
  );
  await assertSucceeds(
    aliceDb.collection("payment_requests").where("userId", "==", ALICE_UID).get()
  );

  // Student CANNOT list all payment requests or read another student's payment
  await assertFails(aliceDb.collection("payment_requests").get());
  await assertFails(bobDb.collection("payment_requests").doc("pay_1").get());

  // Student CANNOT self-approve their own payment request
  await assertFails(
    aliceDb.collection("payment_requests").doc("pay_1").update({
      status: "approved",
      adminNote: "Self approved",
      updatedAt: pastDate(300),
    })
  );

  // Admin CAN list all payment requests, approve pay_1, and activate Pro on student's profile
  await assertSucceeds(realAdminDb.collection("payment_requests").get());
  await assertSucceeds(
    realAdminDb.collection("payment_requests").doc("pay_1").update({
      status: "approved",
      adminNote: "Verified UPI UTR",
      updatedAt: pastDate(300),
    })
  );
  await assertSucceeds(
    realAdminDb.collection("users").doc(ALICE_UID).update({
      subscriptionTier: "pro",
      subscriptionPlan: "monthly",
      subscriptionExpiresAtMs: Date.now() + 30 * 86400000,
      updatedAt: pastDate(200),
    })
  );
});


