const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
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

function pastDate(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
}

test("Unauthenticated user cannot list or create trips", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("trips").get());
  await assertFails(
    unauthDb.collection("trips").doc("trip_1").set({
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      title: "Kyoto Autumn",
      baseCurrency: "USD",
      categoryTheme: "CITY",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("Owner can create, query, and update trip; unfiltered query & shadow fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(5000);

  // Valid Kotlin-aligned create payload (no `id` field, optional null fields omitted)
  await assertSucceeds(
    aliceDb.collection("trips").doc("trip_kyoto").set({
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      title: "Kyoto & Osaka",
      destination: "Japan",
      baseCurrency: "USD",
      categoryTheme: "CITY",
      customRates: { JPY: 0.0067 },
      createdAt: created,
      updatedAt: created,
    })
  );

  // Filtered query matching allow list succeeds
  await assertSucceeds(
    aliceDb.collection("trips").where("memberUids", "array-contains", ALICE_UID).get()
  );

  // Unfiltered query on top-level collection fails
  await assertFails(aliceDb.collection("trips").get());

  // Partial update succeeds
  await assertSucceeds(
    aliceDb.collection("trips").doc("trip_kyoto").update({
      title: "Kyoto Autumn '26",
      updatedAt: pastDate(1000),
    })
  );

  // Shadow update with ghost field fails
  await assertFails(
    aliceDb.collection("trips").doc("trip_kyoto").update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );

  // Reject `@DocumentId` `id` field inside payload
  await assertFails(
    aliceDb.collection("trips").doc("trip_bad").set({
      id: "trip_bad",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      title: "Bad Trip",
      baseCurrency: "USD",
      categoryTheme: "CITY",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("trips").doc("trip_future").set({
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      title: "Future Trip",
      baseCurrency: "USD",
      categoryTheme: "CITY",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Cross-user isolation: Bob cannot read, update, or delete Alice's trip or subcollections", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("trips").doc("trip_1").set({
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      title: "Lisbon Surf",
      baseCurrency: "EUR",
      categoryTheme: "BEACH",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("trips").doc("trip_1").collection("companions").doc("comp_1").set({
      tripId: "trip_1",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      name: "Alice",
      colorToken: "TEAL",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(bobDb.collection("trips").doc("trip_1").get());
  await assertFails(
    bobDb.collection("trips").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(
    bobDb.collection("trips").doc("trip_1").update({
      title: "Hijacked",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(bobDb.collection("trips").doc("trip_1").delete());

  // Bob cannot inject an expense into Alice's trip
  await assertFails(
    bobDb.collection("trips").doc("trip_1").collection("expenses").doc("exp_hack").set({
      tripId: "trip_1",
      createdByUid: BOB_UID,
      memberUids: [BOB_UID],
      title: "Fake Dinner",
      category: "FOOD",
      currencyCode: "EUR",
      amountMinor: 5000,
      exchangeRateToBase: 1.0,
      baseAmountMinor: 5000,
      paidByCompanionId: "comp_1",
      splitMode: "EQUAL",
      allocationsMinor: { comp_1: 5000 },
      expenseDateMillis: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Companions, multi-currency expenses, itemized batch items, and settlements enforce schema & query parity", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("trips").doc("trip_tokyo").set({
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      title: "Tokyo Eats",
      baseCurrency: "USD",
      categoryTheme: "FOOD",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("trips").doc("trip_tokyo").collection("companions").doc("c_alice").set({
      tripId: "trip_tokyo",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      name: "Alice",
      colorToken: "TEAL",
      linkedUid: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("trips").doc("trip_tokyo").collection("companions").doc("c_maya").set({
      tripId: "trip_tokyo",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      name: "Maya",
      colorToken: "TERRACOTTA",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Batch create itemized expense + line items
  const batch = aliceDb.batch();
  const expRef = aliceDb.collection("trips").doc("trip_tokyo").collection("expenses").doc("exp_ramen");
  batch.set(expRef, {
    tripId: "trip_tokyo",
    createdByUid: ALICE_UID,
    memberUids: [ALICE_UID],
    title: "Shinjuku Izakaya",
    category: "FOOD",
    currencyCode: "JPY",
    amountMinor: 6000,
    exchangeRateToBase: 0.0067,
    baseAmountMinor: 4020,
    paidByCompanionId: "c_alice",
    splitMode: "ITEMIZED",
    allocationsMinor: { c_alice: 2200, c_maya: 3800 },
    notes: "Includes extra sashimi for Maya",
    expenseDateMillis: Date.now() - 3600000,
    createdAt: ts,
    updatedAt: ts,
  });
  batch.set(expRef.collection("items").doc("item_1"), {
    expenseId: "exp_ramen",
    tripId: "trip_tokyo",
    memberUids: [ALICE_UID],
    label: "Tonkotsu Ramen x2",
    amountMinor: 2400,
    assignedCompanionIds: ["c_alice", "c_maya"],
    createdAt: ts,
    updatedAt: ts,
  });
  await assertSucceeds(batch.commit());

  // Filtered subcollection queries succeed; unfiltered fail
  await assertSucceeds(
    aliceDb.collection("trips").doc("trip_tokyo").collection("companions")
      .where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(
    aliceDb.collection("trips").doc("trip_tokyo").collection("companions").get()
  );

  await assertSucceeds(
    aliceDb.collection("trips").doc("trip_tokyo").collection("expenses")
      .where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertSucceeds(
    expRef.collection("items").where("memberUids", "array-contains", ALICE_UID).get()
  );

  // Settlement creation succeeds, and self-settlement fails
  await assertSucceeds(
    aliceDb.collection("trips").doc("trip_tokyo").collection("settlements").doc("set_1").set({
      tripId: "trip_tokyo",
      createdByUid: ALICE_UID,
      memberUids: [ALICE_UID],
      fromCompanionId: "c_maya",
      toCompanionId: "c_alice",
      currencyCode: "USD",
      amountMinor: 2546,
      exchangeRateToBase: 1.0,
      baseAmountMinor: 2546,
      note: "Venmo settled",
      settledAtMillis: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(
    aliceDb.collection("trips").doc("trip_tokyo").collection("settlements").doc("set_self").set({
      tripId: "trip_tokyo",
      createdByUid: ALICE_UID,
      memberUids: [ALICE_UID],
      fromCompanionId: "c_maya",
      toCompanionId: "c_maya",
      currencyCode: "USD",
      amountMinor: 1000,
      exchangeRateToBase: 1.0,
      baseAmountMinor: 1000,
      settledAtMillis: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );
});
