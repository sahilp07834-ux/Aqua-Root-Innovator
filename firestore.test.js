const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

test("Unauthenticated user cannot read or write any user collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/activity_logs`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/activity_logs`).doc("log1").set({
      userId: ALICE_UID,
      title: "Hack",
      detail: "Unauthorized",
      eventType: "PUMP_ON",
      createdAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create and update IrrigationProfile, rejecting ghost fields and invalid thresholds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const profileRef = aliceDb.collection(`users/${ALICE_UID}/settings`).doc("profile");

  await assertSucceeds(
    profileRef.set({
      userId: ALICE_UID,
      selectedPlantId: "monstera",
      autoMode: true,
      minThreshold: 30,
      maxThreshold: 70,
      powerSource: "DUAL_18650",
      wifiSsid: "HomeFiber",
      rtdbUrl: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    profileRef.update({
      minThreshold: 35,
      maxThreshold: 75,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/settings`).doc("profile_ghost").set({
      userId: ALICE_UID,
      selectedPlantId: "monstera",
      autoMode: true,
      minThreshold: 30,
      maxThreshold: 70,
      powerSource: "DUAL_18650",
      wifiSsid: "HomeFiber",
      rtdbUrl: "",
      isAdmin: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject minThreshold >= maxThreshold
  await assertFails(
    profileRef.update({
      minThreshold: 80,
      maxThreshold: 70,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject createdAt tampering
  await assertFails(
    profileRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can log watering events and list own logs; cross-user access denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/activity_logs`).doc("log_1").set({
      userId: ALICE_UID,
      title: "Manual Pump ON",
      detail: "Started at 42% moisture",
      eventType: "PUMP_ON",
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Reject @DocumentId `id` leakage
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/activity_logs`).doc("log_2").set({
      id: "log_2",
      userId: ALICE_UID,
      title: "Bad ID",
      detail: "Should fail",
      eventType: "PUMP_ON",
      createdAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/activity_logs`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/activity_logs`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/activity_logs`).doc("log_1").delete());
});

test("Owner can create and read HardwareOrder; cross-user PII access denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/orders`).doc("ARI-4821").set({
      userId: ALICE_UID,
      orderCode: "#ARI-4821",
      customerName: "Sahil",
      phone: "9876543210",
      deliveryAddress: "12 Eco Lane, Bengaluru 560001",
      paymentMethod: "UPI Instant Pay",
      itemsSummary: "1x AQUA ROOT INNOVATOR Pro Kit",
      totalInr: 1499,
      status: "Awaiting UPI Confirmation",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/orders`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/orders`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/orders`).doc("ARI-4821").get());
});
