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

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

test("Unauthenticated user cannot read or write any user collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("messages").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("messages")
      .doc("msg_1")
      .set({
        userId: ALICE_UID,
        sender: "USER",
        text: "Halo",
        expression: "SENANG",
        favorite: false,
        inputSource: "sync",
        createdAt: pastDate(),
        updatedAt: pastDate(),
      })
  );
});

test("Owner can create, update, list, and delete profile, messages, memories, and settings", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);
  const updated = pastDate(1000);

  // Profile create + partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alfa",
      email: "alfa@example.com",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alfa Studio",
      updatedAt: updated,
    })
  );

  // Message create + list + partial update + delete
  const msgRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("messages")
    .doc("msg_1_100");
  await assertSucceeds(
    msgRef.set({
      userId: ALICE_UID,
      sender: "ARIN",
      text: "Hai sayang!",
      expression: "SAYANG",
      favorite: false,
      inputSource: "sync",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("messages").get()
  );
  await assertSucceeds(
    msgRef.update({
      favorite: true,
      expression: "SENANG",
      updatedAt: updated,
    })
  );

  // Memory create + list + update + delete
  const memRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("memories")
    .doc("mem_1");
  await assertSucceeds(
    memRef.set({
      userId: ALICE_UID,
      category: "Kebiasaan",
      title: "Suka kopi",
      content: "Suka kopi hitam pagi hari",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").get()
  );
  await assertSucceeds(
    memRef.update({
      content: "Suka kopi susu gula aren",
      updatedAt: updated,
    })
  );

  // Settings create + update
  const settingsRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("preferences")
    .doc("settings");
  await assertSucceeds(
    settingsRef.set({
      userId: ALICE_UID,
      developerName: "Alfa",
      themeMode: "DARK",
      autoSpeak: true,
      speechRate: 0.95,
      speechPitch: 1.06,
      encryptBackups: true,
      serverHubSyncEnabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    settingsRef.update({
      themeMode: "LIGHT",
      speechRate: 1.1,
      updatedAt: updated,
    })
  );

  await assertSucceeds(msgRef.delete());
  await assertSucceeds(memRef.delete());
});

test("Cross-user access is strictly denied across profile and subcollections", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    const ts = pastDate(10000);
    await db.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      email: "bob@example.com",
      createdAt: ts,
      updatedAt: ts,
    });
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("messages")
      .doc("bob_msg")
      .set({
        userId: BOB_UID,
        sender: "USER",
        text: "Secret",
        expression: "SENANG",
        favorite: false,
        inputSource: "sync",
        createdAt: ts,
        updatedAt: ts,
      });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("messages").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("messages")
      .doc("bob_msg")
      .update({ text: "Hijacked", updatedAt: pastDate() })
  );
});

test("Rejects ghost fields, immutable field mutation, bad bounds, and future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);

  // Ghost field (isAdmin) or @DocumentId 'id' rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alfa",
      isAdmin: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("messages")
      .doc("msg_bad_id")
      .set({
        id: "msg_bad_id",
        userId: ALICE_UID,
        sender: "USER",
        text: "Hi",
        expression: "SENANG",
        favorite: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("memories")
      .doc("mem_future")
      .set({
        userId: ALICE_UID,
        category: "Test",
        title: "Future",
        content: "Tampered clock",
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
  );

  // Bad speechRate rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("preferences")
      .doc("settings")
      .set({
        userId: ALICE_UID,
        developerName: "Alfa",
        themeMode: "DARK",
        autoSpeak: true,
        speechRate: 9.5,
        speechPitch: 1.0,
        encryptBackups: true,
        serverHubSyncEnabled: true,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Immutable createdAt mutation rejected
  const memRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("memories")
    .doc("mem_imm");
  await assertSucceeds(
    memRef.set({
      userId: ALICE_UID,
      category: "Catatan",
      title: "Valid",
      content: "Original content",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    memRef.update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );
});

test("Dunia Arin world state enforces owner-only access and strict schema", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const created = pastDate(10000);
  const updated = pastDate(1000);

  const worldRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("world")
    .doc("state");

  await assertSucceeds(
    worldRef.set({
      userId: ALICE_UID,
      worldName: "Lembah Arin",
      worldDay: 1,
      techLevel: 1,
      schemaVersion: 1,
      payloadJson: '{"worldName":"Lembah Arin","worldDay":1}',
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(worldRef.get());
  await assertSucceeds(
    worldRef.update({
      worldDay: 4,
      techLevel: 2,
      payloadJson: '{"worldName":"Lembah Arin","worldDay":4}',
      updatedAt: updated,
    })
  );

  // Unauthenticated and cross-user access denied
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("world").doc("state").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("world").doc("state").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("world")
      .doc("state")
      .update({ worldDay: 99, updatedAt: updated })
  );

  // Ghost field & invalid techLevel rejected
  await assertFails(
    worldRef.update({
      isAdmin: true,
      updatedAt: updated,
    })
  );
  await assertFails(
    worldRef.update({
      techLevel: 999,
      updatedAt: updated,
    })
  );
});
