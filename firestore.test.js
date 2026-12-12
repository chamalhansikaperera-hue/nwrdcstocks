const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_admin_123";
const BOB_UID = "bob_operator_456";
const EVE_UID = "eve_outsider_789";
const WH_ID = "wh_main_001";
const JOIN_CODE = "WH4829AB";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastTime(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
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

async function seedWarehouseWithAliceAndBob() {
  const created = pastTime(20000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("warehouses").doc(WH_ID).set({
      name: "Main Warehouse",
      joinCode: JOIN_CODE,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      adminUids: [ALICE_UID],
      createdAt: created,
      updatedAt: created,
    });
    await db.collection("warehouseCodes").doc(JOIN_CODE).set({
      warehouseId: WH_ID,
      warehouseName: "Main Warehouse",
      ownerId: ALICE_UID,
      createdAt: created,
    });
    await db.collection("warehouses").doc(WH_ID).collection("members").doc(ALICE_UID).set({
      memberUid: ALICE_UID,
      displayName: "Alice Admin",
      role: "ADMIN",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: created,
      updatedAt: created,
    });
    await db.collection("warehouses").doc(WH_ID).collection("members").doc(BOB_UID).set({
      memberUid: BOB_UID,
      displayName: "Bob Operator",
      role: "USER",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: created,
      updatedAt: created,
    });
  });
}

test("Unauthenticated users cannot read or write any collection", async () => {
  await seedWarehouseWithAliceAndBob();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("warehouses").doc(WH_ID).get());
  await assertFails(unauthDb.collection("warehouseCodes").doc(JOIN_CODE).get());
  await assertFails(
    unauthDb.collection("warehouses").doc(WH_ID).collection("liveStock").get()
  );
});

test("User profile is strictly owner-only and rejects shadow fields & future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastTime();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Admin",
      email: "alice@example.com",
      activeWarehouseId: WH_ID,
      activeOperatorName: "OP-01",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot read or list Alice's private profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());

  // Shadow field injection rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastTime(1000),
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Future",
      updatedAt: new Date(Date.now() + 120000),
    })
  );

  // Valid partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      activeOperatorName: "OP-02",
      updatedAt: pastTime(1000),
    })
  );
});

test("Atomic warehouse creation batch (warehouse + code + owner member) succeeds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = pastTime();

  const batch = aliceDb.batch();
  const whRef = aliceDb.collection("warehouses").doc(WH_ID);
  const codeRef = aliceDb.collection("warehouseCodes").doc(JOIN_CODE);
  const memberRef = whRef.collection("members").doc(ALICE_UID);

  batch.set(whRef, {
    name: "Colombo Bulk Hub",
    joinCode: JOIN_CODE,
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID],
    adminUids: [ALICE_UID],
    createdAt: now,
    updatedAt: now,
  });
  batch.set(codeRef, {
    warehouseId: WH_ID,
    warehouseName: "Colombo Bulk Hub",
    ownerId: ALICE_UID,
    createdAt: now,
  });
  batch.set(memberRef, {
    memberUid: ALICE_UID,
    displayName: "Alice Admin",
    role: "ADMIN",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID],
    createdAt: now,
    updatedAt: now,
  });

  await assertSucceeds(batch.commit());

  // warehouseCodes cannot be listed (anti-scraping)
  await assertFails(aliceDb.collection("warehouseCodes").get());
  // Direct get by exact code succeeds for any signed-in user
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertSucceeds(bobDb.collection("warehouseCodes").doc(JOIN_CODE).get());
});

test("Join request flow requires valid joinCode and admin approval", async () => {
  await seedWarehouseWithAliceAndBob();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = pastTime();

  // Eve cannot submit with a fake join code
  await assertFails(
    eveDb.collection("warehouses").doc(WH_ID).collection("joinRequests").doc(EVE_UID).set({
      requesterUid: EVE_UID,
      displayName: "Eve",
      joinCode: "FAKE9999",
      status: "PENDING",
      warehouseOwnerId: ALICE_UID,
      adminUids: [ALICE_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Eve can submit with the real join code
  await assertSucceeds(
    eveDb.collection("warehouses").doc(WH_ID).collection("joinRequests").doc(EVE_UID).set({
      requesterUid: EVE_UID,
      displayName: "Eve Operator",
      joinCode: JOIN_CODE,
      status: "PENDING",
      warehouseOwnerId: ALICE_UID,
      adminUids: [ALICE_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Eve cannot self-approve
  await assertFails(
    eveDb.collection("warehouses").doc(WH_ID).collection("joinRequests").doc(EVE_UID).update({
      status: "APPROVED",
      updatedAt: pastTime(1000),
    })
  );

  // Admin Alice can query joinRequests with array-contains adminUids and approve
  await assertSucceeds(
    aliceDb
      .collection("warehouses")
      .doc(WH_ID)
      .collection("joinRequests")
      .where("adminUids", "array-contains", ALICE_UID)
      .get()
  );
  await assertSucceeds(
    aliceDb.collection("warehouses").doc(WH_ID).collection("joinRequests").doc(EVE_UID).update({
      status: "APPROVED",
      updatedAt: pastTime(1000),
    })
  );

  // Terminal state lock: once APPROVED, status cannot be flipped again
  await assertFails(
    aliceDb.collection("warehouses").doc(WH_ID).collection("joinRequests").doc(EVE_UID).update({
      status: "REJECTED",
      updatedAt: pastTime(500),
    })
  );
});

test("FEFO Live Stock, Arrivals, Transactions: member queries, operator bounds, outsider denial", async () => {
  await seedWarehouseWithAliceAndBob();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const now = pastTime(10000);

  const whAlice = aliceDb.collection("warehouses").doc(WH_ID);
  const whBob = bobDb.collection("warehouses").doc(WH_ID);
  const whEve = eveDb.collection("warehouses").doc(WH_ID);

  // Admin uploads Location & Arrival
  await assertSucceeds(
    whAlice.collection("locations").doc("loc_1").set({
      code: "A-01-01",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    whAlice.collection("arrivals").doc("arr_1").set({
      partNumber: "P-1001",
      description: "Bulk Flour 25kg",
      wdr: "WDR-01",
      expireDate: "2027-05-01",
      quantity: 100,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Operator Bob cannot create arrivals directly (Admin-only)
  await assertFails(
    whBob.collection("arrivals").doc("arr_2").set({
      partNumber: "P-1002",
      description: "Unauthorized Arrival",
      wdr: "WDR-02",
      expireDate: "2027-06-01",
      quantity: 50,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Operator Bob can perform Inbound putaway: reduce arrival qty, create liveStock, log INBOUND tx
  await assertSucceeds(
    whBob.collection("arrivals").doc("arr_1").update({
      quantity: 60,
      updatedAt: pastTime(2000),
    })
  );
  // Operator Bob cannot increase arrival qty
  await assertFails(
    whBob.collection("arrivals").doc("arr_1").update({
      quantity: 200,
      updatedAt: pastTime(1500),
    })
  );

  await assertSucceeds(
    whBob.collection("liveStock").doc("stk_1").set({
      location: "A-01-01",
      partNumber: "P-1001",
      description: "Bulk Flour 25kg",
      wdr: "WDR-01",
      expireDate: "2027-05-01",
      quantity: 40,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject @DocumentId 'id' field in write payload
  await assertFails(
    whBob.collection("liveStock").doc("stk_bad").set({
      id: "stk_bad",
      location: "A-01-01",
      partNumber: "P-1001",
      description: "Bad Doc",
      wdr: "WDR-01",
      expireDate: "2027-05-01",
      quantity: 10,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    whBob.collection("transactions").doc("tx_1").set({
      partNumber: "P-1001",
      description: "Bulk Flour 25kg",
      wdr: "WDR-01",
      expireDate: "2027-05-01",
      quantity: 40,
      location: "A-01-01",
      type: "INBOUND",
      operatorId: "Bob Operator",
      actorUid: BOB_UID,
      timestampLabel: "2026-12-11 22:00",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Operator Bob cannot edit or delete transaction reports (Admin-only)
  await assertFails(
    whBob.collection("transactions").doc("tx_1").update({
      quantity: 99,
      updatedAt: pastTime(1000),
    })
  );
  await assertFails(whBob.collection("transactions").doc("tx_1").delete());

  // Admin Alice can edit and delete transaction reports
  await assertSucceeds(
    whAlice.collection("transactions").doc("tx_1").update({
      quantity: 45,
      updatedAt: pastTime(1000),
    })
  );

  // Filtered Kotlin repository queries succeed for Bob; unfiltered queries fail
  await assertSucceeds(
    whBob.collection("liveStock").where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(whBob.collection("liveStock").get());

  // Outsider Eve cannot read or query liveStock even with filter
  await assertFails(whEve.collection("liveStock").doc("stk_1").get());
  await assertFails(
    whEve.collection("liveStock").where("memberUids", "array-contains", BOB_UID).get()
  );
});
