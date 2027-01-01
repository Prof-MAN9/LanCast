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

test("Unauthenticated user: cannot read or write profiles or slideDecks", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("slideDecks").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("slideDecks").doc("deck_1").set({
      userId: ALICE_UID,
      title: "Blocked",
      provider: "GOOGLE_SLIDES",
      url: "https://docs.google.com/presentation/d/abc123/edit",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Owner: can create, update, and read own sync profile with OneDrive hint", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      oneDriveAccountHint: "alice@outlook.com",
      oneDriveEnabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      oneDriveAccountHint: "alice.work@contoso.com",
      oneDriveEnabled: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject listing /users
  await assertFails(aliceDb.collection("users").get());

  // Reject future timestamp or ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      oneDriveEnabled: false,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner: valid Google Slides & OneDrive PowerPoint deck lifecycle", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const decks = aliceDb.collection("users").doc(ALICE_UID).collection("slideDecks");

  // Empty list query succeeds (no existing() inside allow list)
  await assertSucceeds(decks.get());

  // Google Slides create payload (NO @DocumentId `id` field)
  await assertSucceeds(
    decks.doc("deck_gs_1").set({
      userId: ALICE_UID,
      title: "Q1 Product Roadmap",
      provider: "GOOGLE_SLIDES",
      url: "https://docs.google.com/presentation/d/1AbCdEf/edit",
      embedUrl: "https://docs.google.com/presentation/d/1AbCdEf/embed?start=false&loop=false&delayms=5000",
      notes: "Start on slide 3",
      fileName: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // OneDrive PowerPoint create payload
  await assertSucceeds(
    decks.doc("deck_od_1").set({
      userId: ALICE_UID,
      title: "Sales Deck.pptx",
      provider: "ONEDRIVE_POWERPOINT",
      url: "https://onedrive.live.com/view.aspx?resid=123",
      embedUrl: "https://onedrive.live.com/view.aspx?resid=123",
      notes: "Use TV safe margin",
      fileName: "Sales Deck.pptx",
      createdAt: created,
      updatedAt: created,
    })
  );

  // List matches repository query (subcollection ordered by updatedAt desc)
  await assertSucceeds(decks.orderBy("updatedAt", "desc").get());

  // Partial update preserving userId & createdAt
  await assertSucceeds(
    decks.doc("deck_gs_1").update({
      title: "Q1 Roadmap (Final)",
      notes: "Updated speaker notes",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt change
  await assertFails(
    decks.doc("deck_gs_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject extra `id` field matching @DocumentId trap
  await assertFails(
    decks.doc("deck_bad_id").set({
      id: "deck_bad_id",
      userId: ALICE_UID,
      title: "Bad ID Field",
      provider: "GOOGLE_SLIDES",
      url: "https://docs.google.com/presentation/d/1AbCdEf/edit",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject invalid provider enum
  await assertFails(
    decks.doc("deck_bad_provider").set({
      userId: ALICE_UID,
      title: "Unknown Provider",
      provider: "DROPBOX",
      url: "https://example.com/deck",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject javascript: URL
  await assertFails(
    decks.doc("deck_bad_url").set({
      userId: ALICE_UID,
      title: "XSS Link",
      provider: "GOOGLE_SLIDES",
      url: "javascript:alert(1)",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject oversized title (> 120 chars)
  await assertFails(
    decks.doc("deck_long_title").set({
      userId: ALICE_UID,
      title: "A".repeat(121),
      provider: "GOOGLE_SLIDES",
      url: "https://docs.google.com/presentation/d/1AbCdEf/edit",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject delete-as-owner works
  await assertSucceeds(decks.doc("deck_od_1").delete());
});

test("Cross-user isolation: Alice cannot read, update, or delete Bob's data", async () => {
  const ts = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      oneDriveEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(BOB_UID).collection("slideDecks").doc("bob_deck").set({
      userId: BOB_UID,
      title: "Bob Confidential",
      provider: "ONEDRIVE_POWERPOINT",
      url: "https://1drv.ms/p/s!BobSecret",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("slideDecks").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("slideDecks").doc("bob_deck").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("slideDecks").doc("bob_deck").update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("slideDecks").doc("bob_deck").delete()
  );

  // Reject spoofing userId inside own subcollection
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("slideDecks").doc("spoof").set({
      userId: BOB_UID,
      title: "Spoofed owner",
      provider: "GOOGLE_SLIDES",
      url: "https://docs.google.com/presentation/d/abc/edit",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});
