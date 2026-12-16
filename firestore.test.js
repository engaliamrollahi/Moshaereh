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

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validMatchPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    startLetter: "ا",
    starterRole: "USER",
    userScore: 30,
    aiScore: 20,
    userVerseCount: 2,
    aiVerseCount: 2,
    hintsUsed: 0,
    surrendered: true,
    lastVersePreview: "الا یا ایها الساقی ادر کاسا و ناولها",
    createdAt: now,
    updatedAt: now,
    ...overrides,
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

test("Unauthenticated user cannot read or write matches", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("matches").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("matches")
      .doc("match_1")
      .set(validMatchPayload(ALICE_UID))
  );
});

test("Authenticated owner can create, list, get, update, and delete valid match", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const matchesCol = aliceDb.collection("users").doc(ALICE_UID).collection("matches");

  // Empty list query succeeds without undefined existing() error
  await assertSucceeds(matchesCol.get());

  // Create without @DocumentId `id` field succeeds
  await assertSucceeds(matchesCol.doc("match_1").set(validMatchPayload(ALICE_UID)));

  // Get & ordered list query aligned with Kotlin repository succeeds
  await assertSucceeds(matchesCol.doc("match_1").get());
  await assertSucceeds(matchesCol.orderBy("createdAt", "desc").limit(20).get());

  // Partial update on allowlisted fields succeeds
  await assertSucceeds(
    matchesCol.doc("match_1").update({
      userScore: 45,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Delete succeeds for owner
  await assertSucceeds(matchesCol.doc("match_1").delete());
});

test("Cross-user access is denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("matches")
      .doc("bob_match_1")
      .set(validMatchPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobMatchesCol = aliceDb.collection("users").doc(BOB_UID).collection("matches");

  await assertFails(bobMatchesCol.get());
  await assertFails(bobMatchesCol.doc("bob_match_1").get());
  await assertFails(
    bobMatchesCol.doc("alice_forged").set(validMatchPayload(ALICE_UID))
  );
  await assertFails(bobMatchesCol.doc("bob_match_1").delete());
});

test("Rejects ghost fields, @DocumentId id key, future timestamps, and immutable mutations", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const matchesCol = aliceDb.collection("users").doc(ALICE_UID).collection("matches");

  // Rejects unexpected ghost field / `id` key
  await assertFails(
    matchesCol.doc("match_bad_id").set(validMatchPayload(ALICE_UID, { id: "match_bad_id" }))
  );
  await assertFails(
    matchesCol.doc("match_ghost").set(validMatchPayload(ALICE_UID, { isAdmin: true }))
  );

  // Rejects future timestamp
  await assertFails(
    matchesCol.doc("match_future").set(
      validMatchPayload(ALICE_UID, {
        createdAt: new Date(Date.now() + 60000),
      })
    )
  );

  // Rejects invalid starterRole or negative score
  await assertFails(
    matchesCol.doc("match_role").set(validMatchPayload(ALICE_UID, { starterRole: "ADMIN" }))
  );
  await assertFails(
    matchesCol.doc("match_score").set(validMatchPayload(ALICE_UID, { userScore: -5 }))
  );

  // Rejects immutable createdAt mutation on update
  await assertSucceeds(matchesCol.doc("match_ok").set(validMatchPayload(ALICE_UID)));
  await assertFails(
    matchesCol.doc("match_ok").update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
});
