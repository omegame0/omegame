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
const CHARLIE_UID = "charlie_789";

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

test("Unauthenticated users cannot read or write any omegame collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("counters").doc("accounts").get());
  await assertFails(db.collection("communities").doc("game_42").collection("posts").get());
  await assertFails(db.collection("players").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("wishlist").get());
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("claimed").doc("g1").set({
      userId: ALICE_UID,
      giveawayId: "g1",
      title: "Hacked Freebie",
      platforms: "PC",
      worthUsd: 29.99,
      claimUrl: "https://example.com",
      claimedAt: past,
    })
  );
});

test("Sequential account counter enforces monotonic +1 allocation starting at #2", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);
  const counterRef = aliceDb.collection("counters").doc("accounts");

  // Clients cannot initialize counter at 1 (reserved Creator/Admin IDs) or jump ahead to 5
  await assertFails(counterRef.set({ nextNumber: 1, updatedAt: past }));
  await assertFails(counterRef.set({ nextNumber: 5, updatedAt: past }));
  // First regular user sets nextNumber = 3 (claims #2)
  await assertSucceeds(counterRef.set({ nextNumber: 3, updatedAt: past }));

  // Next user must increment strictly by +1
  const bobCounter = bobDb.collection("counters").doc("accounts");
  await assertFails(bobCounter.update({ nextNumber: 3, updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(bobCounter.update({ nextNumber: 5, updatedAt: new Date(Date.now() - 1000) }));
  await assertSucceeds(bobCounter.update({ nextNumber: 4, updatedAt: new Date(Date.now() - 1000) }));

  // List and delete denied
  await assertFails(aliceDb.collection("counters").get());
  await assertFails(counterRef.delete());
});

test("Owner can create & update profile with sequential accountId and cannot claim 0 or 1", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 10000);
  const profileRef = aliceDb.collection("users").doc(ALICE_UID);

  // Clients cannot self-assign reserved Creator (0) or Admin (1) IDs
  await assertFails(
    profileRef.set({
      userId: ALICE_UID,
      displayName: "Alex Gamer",
      accountNumber: 0,
      accountId: "000000000",
      email: "alex@example.com",
      preferredRegion: "USD",
      totalSavedUsd: 0,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    profileRef.set({
      userId: ALICE_UID,
      displayName: "Alex Gamer",
      accountNumber: 1,
      accountId: "000000001",
      email: "alex@example.com",
      preferredRegion: "USD",
      totalSavedUsd: 0,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    profileRef.set({
      userId: ALICE_UID,
      displayName: "Alex Gamer",
      accountNumber: 2,
      accountId: "000000002",
      email: "alex@example.com",
      preferredRegion: "USD",
      totalSavedUsd: 0,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Reject negative accountNumber
  await assertFails(
    profileRef.update({
      accountNumber: -1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject accountId with non-digits
  await assertFails(
    profileRef.update({
      accountId: "000000000abc",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject mutating an already-assigned accountNumber
  await assertFails(
    profileRef.update({
      accountNumber: 3,
      accountId: "000000003",
      preferredRegion: "EUR",
      totalSavedUsd: 29.99,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Normal profile updates keep existing accountNumber intact
  await assertSucceeds(
    profileRef.update({
      preferredRegion: "EUR",
      totalSavedUsd: 29.99,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    profileRef.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject createdAt mutation
  await assertFails(
    profileRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read/write denied
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hijack" })
  );
});

test("Per-game community posts allow signed-in reads and author-only delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 3000);
  const postRef = aliceDb.collection("communities").doc("game_42").collection("posts").doc("post_1");

  await assertSucceeds(
    postRef.set({
      gameId: "game_42",
      authorId: ALICE_UID,
      authorName: "Alex Gamer",
      authorAccountId: "000000000",
      platform: "PC",
      tag: "LFG",
      message: "Anyone running co-op tonight?",
      createdAt: past,
    })
  );

  // Bob can read posts
  await assertSucceeds(bobDb.collection("communities").doc("game_42").collection("posts").get());

  // Bob cannot spoof Alice's authorId or delete Alice's post
  await assertFails(
    bobDb.collection("communities").doc("game_42").collection("posts").doc("post_spoof").set({
      gameId: "game_42",
      authorId: ALICE_UID,
      authorName: "Spoof",
      authorAccountId: "000000001",
      platform: "PC",
      tag: "LFG",
      message: "Fake post",
      createdAt: past,
    })
  );
  await assertFails(bobDb.collection("communities").doc("game_42").collection("posts").doc("post_1").delete());

  // Updates are immutable
  await assertFails(postRef.update({ message: "Edited" }));

  // Author can delete own post
  await assertSucceeds(postRef.delete());
});

test("Public player cards reject email PII and enforce owner writes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 3000);

  // Reject PII field
  await assertFails(
    aliceDb.collection("players").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alex Gamer",
      accountId: "000000000",
      email: "leak@example.com",
      preferredPlatform: "PC",
      availableToPlay: true,
      updatedAt: past,
    })
  );

  // Non-creator cannot spoof accountNumber 0 on a public player card
  await assertFails(
    aliceDb.collection("players").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alex Gamer",
      accountId: "000000000",
      accountNumber: 0,
      preferredPlatform: "PC",
      availableToPlay: true,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("players").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alex Gamer",
      accountId: "000000002",
      accountNumber: 2,
      preferredPlatform: "PC",
      lookingForGameId: "game_42",
      lookingForGameTitle: "Hades II",
      statusNote: "Chill co-op runs",
      availableToPlay: true,
      updatedAt: past,
    })
  );

  // Bob can query active players for random matching
  await assertSucceeds(bobDb.collection("players").where("availableToPlay", "==", true).get());
  // Bob cannot modify Alice's card
  await assertFails(
    bobDb.collection("players").doc(ALICE_UID).update({ availableToPlay: false, updatedAt: new Date(Date.now() - 1000) })
  );
});

test("Friendships enforce participant scoping, recipient accept, and non-participant denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const past = new Date(Date.now() - 3000);
  const pairId = `${ALICE_UID}_${BOB_UID}`;

  const reqRef = aliceDb.collection("friendships").doc(pairId);
  await assertSucceeds(
    reqRef.set({
      participants: [ALICE_UID, BOB_UID],
      requesterId: ALICE_UID,
      recipientId: BOB_UID,
      requesterName: "Alex Gamer",
      recipientName: "Bob Player",
      requesterAccountId: "000000000",
      recipientAccountId: "000000001",
      status: "pending",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Participants can list via array-contains
  await assertSucceeds(
    aliceDb.collection("friendships").where("participants", "array-contains", ALICE_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("friendships").where("participants", "array-contains", BOB_UID).get()
  );

  // Requester cannot self-accept
  await assertFails(reqRef.update({ status: "accepted", updatedAt: new Date(Date.now() - 1000) }));

  // Charlie cannot read, accept, or delete
  await assertFails(charlieDb.collection("friendships").doc(pairId).get());
  await assertFails(charlieDb.collection("friendships").doc(pairId).delete());

  // Recipient can accept
  await assertSucceeds(
    bobDb.collection("friendships").doc(pairId).update({
      status: "accepted",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Either participant can remove friendship
  await assertSucceeds(reqRef.delete());
});

test("Wishlist create, partial note update, list query, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);
  const wishCol = aliceDb.collection("users").doc(ALICE_UID).collection("wishlist");

  await assertSucceeds(wishCol.get());
  await assertSucceeds(
    wishCol.doc("game_42").set({
      userId: ALICE_UID,
      gameId: "game_42",
      title: "Hades II",
      storeName: "Steam",
      platform: "PC",
      salePrice: 23.99,
      normalPrice: 29.99,
      cheapestEver: 20.99,
      savingsPct: 20.0,
      metacriticScore: 93,
      steamRatingPct: 95,
      personalNote: "Wait for winter sale under $20",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    wishCol.doc("game_42").update({
      personalNote: "Buy at 35% off!",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("wishlist").get());
});

test("Alerts and Claimed giveaways enforce owner scope and bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 2000);

  const alertRef = aliceDb.collection("users").doc(ALICE_UID).collection("alerts").doc("alert_1");
  await assertSucceeds(
    alertRef.set({
      userId: ALICE_UID,
      gameId: "game_42",
      gameTitle: "Hades II",
      targetPriceUsd: 19.99,
      minDiscountPercent: 50,
      notifyOnFree: true,
      enabled: true,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    alertRef.update({ enabled: false, updatedAt: new Date(Date.now() - 500) })
  );

  const claimRef = aliceDb.collection("users").doc(ALICE_UID).collection("claimed").doc("gp_1234");
  await assertSucceeds(
    claimRef.set({
      userId: ALICE_UID,
      giveawayId: "gp_1234",
      title: "Control Ultimate Edition",
      platforms: "PC, Epic Games Store",
      type: "Game",
      worthUsd: 39.99,
      claimUrl: "https://www.gamerpower.com/open/control",
      claimedAt: past,
    })
  );
  await assertFails(claimRef.update({ worthUsd: 999.99 }));
  await assertSucceeds(claimRef.delete());
});

test("Coin wallet, theme customization, ad-free status, and immutable coinLedger enforce bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 3000);
  const profileRef = aliceDb.collection("users").doc(ALICE_UID);

  await assertSucceeds(
    profileRef.set({
      userId: ALICE_UID,
      displayName: "Alex Gamer",
      accountNumber: 0,
      accountId: "000000000",
      preferredRegion: "USD",
      totalSavedUsd: 0,
      coinBalance: 0,
      totalAdsWatched: 0,
      adFree: false,
      adFreePlan: "none",
      activeThemeId: "mint",
      unlockedThemes: ["mint", "steel", "slate_light"],
      createdAt: past,
      updatedAt: past,
    })
  );

  // Valid ad reward update, daily streak, boost, cosmetic, and new theme unlock
  await assertSucceeds(
    profileRef.update({
      coinBalance: 250,
      totalAdsWatched: 5,
      dailyAdsWatched: 3,
      lastAdDayKey: "2026-12-24",
      claimedMilestones: ["daily_3", "ads_5"],
      unlockedItems: ["badge_starter", "title_player", "frame_default", "badge_hunter"],
      equippedBadgeId: "badge_hunter",
      equippedFrameId: "frame_mint",
      equippedTitle: "Bargain Pro",
      doubleCoinsUntilEpoch: Date.now() + 86400000,
      spotlightUntilEpoch: Date.now() + 604800000,
      aiBoostCredits: 3,
      activeThemeId: "cobalt",
      adFree: true,
      adFreePlan: "coin_30d",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject negative coins or invalid theme
  await assertFails(profileRef.update({ coinBalance: -5, updatedAt: new Date(Date.now() - 500) }));
  await assertFails(profileRef.update({ activeThemeId: "neon_rainbow", updatedAt: new Date(Date.now() - 500) }));
  await assertFails(profileRef.update({ aiBoostCredits: -1, updatedAt: new Date(Date.now() - 500) }));

  // Immutable coin ledger entries
  const entryRef = profileRef.collection("coinLedger").doc("entry_1");
  await assertSucceeds(
    entryRef.set({
      userId: ALICE_UID,
      type: "ad_reward",
      amount: 25,
      description: "Watched sponsored ad",
      createdAt: past,
    })
  );
  await assertSucceeds(
    profileRef.collection("coinLedger").doc("entry_2").set({
      userId: ALICE_UID,
      type: "milestone_bonus",
      amount: 50,
      description: "Claimed milestone: First 5 Ads",
      createdAt: past,
    })
  );
  await assertSucceeds(
    profileRef.collection("coinLedger").doc("entry_3").set({
      userId: ALICE_UID,
      type: "crate_reward",
      amount: 100,
      description: "Mystery Crate: +100 Coins",
      createdAt: past,
    })
  );
  await assertFails(entryRef.update({ amount: 500 }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("coinLedger").get());
});

test("Public group chat supports discovery, join, messaging, leave, and creator delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 4000);
  const roomRef = aliceDb.collection("chatRooms").doc("general_lounge");

  await assertSucceeds(
    roomRef.set({
      roomType: "group",
      name: "General Lounge",
      description: "All omegame players",
      gameTag: "All Games",
      isPublic: true,
      memberIds: [ALICE_UID],
      createdBy: ALICE_UID,
      createdByName: "Alice",
      createdByAccountId: "000000000",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Bob can discover public groups
  await assertSucceeds(bobDb.collection("chatRooms").where("isPublic", "==", true).get());

  // Bob joins public group
  const bobRoomRef = bobDb.collection("chatRooms").doc("general_lounge");
  await assertSucceeds(
    bobRoomRef.update({
      memberIds: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Bob posts a message and updates preview
  const msgRef = bobRoomRef.collection("messages").doc("msg_1");
  await assertSucceeds(
    msgRef.set({
      roomId: "general_lounge",
      senderId: BOB_UID,
      senderName: "Bob",
      senderAccountId: "000000001",
      text: "Hey everyone! Ready for co-op?",
      createdAt: new Date(Date.now() - 1500),
    })
  );
  await assertSucceeds(
    bobRoomRef.update({
      lastMessageText: "Hey everyone! Ready for co-op?",
      lastSenderName: "Bob",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Message immutability & sender-only delete
  await assertFails(msgRef.update({ text: "Tampered" }));
  await assertFails(aliceDb.collection("chatRooms").doc("general_lounge").collection("messages").doc("msg_1").delete());

  // Bob cannot spoof Alice as sender
  await assertFails(
    bobRoomRef.collection("messages").doc("msg_spoof").set({
      roomId: "general_lounge",
      senderId: ALICE_UID,
      senderName: "Alice",
      senderAccountId: "000000000",
      text: "Spoof",
      createdAt: new Date(Date.now() - 500),
    })
  );

  // Bob leaves group
  await assertSucceeds(
    bobRoomRef.update({
      memberIds: [ALICE_UID],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Non-creator cannot delete group
  await assertFails(bobRoomRef.delete());
  // Creator can delete group
  await assertSucceeds(roomRef.delete());
});

test("Private 1-on-1 DM and private group strictly isolate non-members", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const past = new Date(Date.now() - 4000);
  const dmId = `dm_${ALICE_UID}_${BOB_UID}`;

  // Reject private room marked public
  await assertFails(
    aliceDb.collection("chatRooms").doc(dmId).set({
      roomType: "private",
      name: "Alice & Bob",
      isPublic: true,
      memberIds: [ALICE_UID, BOB_UID],
      createdBy: ALICE_UID,
      createdByName: "Alice",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Valid private DM creation
  await assertSucceeds(
    aliceDb.collection("chatRooms").doc(dmId).set({
      roomType: "private",
      name: "Alice & Bob",
      isPublic: false,
      memberIds: [ALICE_UID, BOB_UID],
      createdBy: ALICE_UID,
      createdByName: "Alice",
      createdByAccountId: "000000000",
      peerId: BOB_UID,
      peerName: "Bob",
      peerAccountId: "000000001",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Both participants can read/write DM messages
  await assertSucceeds(
    bobDb.collection("chatRooms").doc(dmId).collection("messages").doc("dm_msg_1").set({
      roomId: dmId,
      senderId: BOB_UID,
      senderName: "Bob",
      senderAccountId: "000000001",
      text: "Private invite code inside!",
      createdAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(aliceDb.collection("chatRooms").doc(dmId).collection("messages").get());
  await assertSucceeds(bobDb.collection("chatRooms").where("memberIds", "array-contains", BOB_UID).get());

  // Charlie is strictly denied read, message read, message write, join, and delete
  await assertFails(charlieDb.collection("chatRooms").doc(dmId).get());
  await assertFails(charlieDb.collection("chatRooms").doc(dmId).collection("messages").get());
  await assertFails(
    charlieDb.collection("chatRooms").doc(dmId).collection("messages").doc("snoop").set({
      roomId: dmId,
      senderId: CHARLIE_UID,
      senderName: "Charlie",
      senderAccountId: "000000002",
      text: "Sneak in",
      createdAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(charlieDb.collection("chatRooms").doc(dmId).delete());

  // Private group denies non-member join/read
  const privGroupRef = aliceDb.collection("chatRooms").doc("secret_squad");
  await assertSucceeds(
    privGroupRef.set({
      roomType: "group",
      name: "Secret Squad",
      isPublic: false,
      memberIds: [ALICE_UID],
      createdBy: ALICE_UID,
      createdByName: "Alice",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(charlieDb.collection("chatRooms").doc("secret_squad").get());
  await assertFails(
    charlieDb.collection("chatRooms").doc("secret_squad").update({
      memberIds: [ALICE_UID, CHARLIE_UID],
      updatedAt: new Date(Date.now() - 500),
    })
  );
  // Creator can invite Bob
  await assertSucceeds(
    privGroupRef.update({
      name: "Secret Squad",
      description: "Friends only",
      gameTag: "Squad",
      memberIds: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(bobDb.collection("chatRooms").doc("secret_squad").get());
});

test("Store items: cosmetics, themes, mystery crates, and coinLedger query permissions match Kotlin repo", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);
  const profileRef = aliceDb.collection("users").doc(ALICE_UID);
  const ledgerCol = profileRef.collection("coinLedger");

  // Initial ensureUserProfile payload
  await assertSucceeds(
    profileRef.set({
      userId: ALICE_UID,
      displayName: "omegame Player",
      accountNumber: 0,
      accountId: "000000000",
      email: "alice@example.com",
      preferredRegion: "USD",
      totalSavedUsd: 0,
      coinBalance: 500,
      totalAdsWatched: 0,
      dailyAdsWatched: 0,
      lastAdDayKey: "",
      claimedMilestones: [],
      unlockedItems: ["badge_starter", "title_player", "frame_default"],
      equippedBadgeId: "badge_starter",
      equippedFrameId: "frame_default",
      equippedTitle: "Player",
      doubleCoinsUntilEpoch: 0,
      spotlightUntilEpoch: 0,
      aiBoostCredits: 0,
      adFree: false,
      adFreePlan: "none",
      adFreeUntilEpoch: 0,
      activeThemeId: "mint",
      unlockedThemes: ["mint", "steel", "slate_light"],
      createdAt: past,
      updatedAt: past,
    })
  );

  // unlockOrEquipCosmetic: unlock badge_hunter + store_purchase ledger entry
  await assertSucceeds(
    profileRef.update({
      coinBalance: 420,
      unlockedItems: ["badge_starter", "title_player", "frame_default", "badge_hunter"],
      equippedBadgeId: "badge_hunter",
      updatedAt: new Date(Date.now() - 3000),
    })
  );
  await assertSucceeds(
    ledgerCol.doc("tx_badge_1").set({
      userId: ALICE_UID,
      type: "store_purchase",
      amount: -80,
      description: "Unlocked badge: Deal Hunter",
      createdAt: new Date(Date.now() - 3000),
    })
  );

  // unlockOrEquipCosmetic: equip already-owned item (no ledger write)
  await assertSucceeds(
    profileRef.update({
      equippedTitle: "Bargain Pro",
      updatedAt: new Date(Date.now() - 2500),
    })
  );

  // unlockThemeWithCoins: unlock cobalt theme + setActiveTheme
  await assertSucceeds(
    profileRef.update({
      coinBalance: 120,
      unlockedThemes: ["mint", "steel", "slate_light", "cobalt"],
      activeThemeId: "cobalt",
      updatedAt: new Date(Date.now() - 2000),
    })
  );
  await assertSucceeds(
    ledgerCol.doc("tx_theme_1").set({
      userId: ALICE_UID,
      type: "store_purchase",
      amount: -300,
      description: "Unlocked theme: Cobalt Night",
      createdAt: new Date(Date.now() - 2000),
    })
  );
  await assertSucceeds(
    profileRef.update({
      activeThemeId: "mint",
      updatedAt: new Date(Date.now() - 1800),
    })
  );

  // openMysteryCrate: spend + crate_reward + unlocked item
  await assertSucceeds(
    profileRef.update({
      coinBalance: 145,
      unlockedItems: ["badge_starter", "title_player", "frame_default", "badge_hunter", "frame_mint"],
      updatedAt: new Date(Date.now() - 1500),
    })
  );
  await assertSucceeds(
    ledgerCol.doc("tx_crate_spend").set({
      userId: ALICE_UID,
      type: "store_purchase",
      amount: -75,
      description: "Opened Mystery Loot Crate",
      createdAt: new Date(Date.now() - 1500),
    })
  );
  await assertSucceeds(
    ledgerCol.doc("tx_crate_reward").set({
      userId: ALICE_UID,
      type: "crate_reward",
      amount: 100,
      description: "Mystery Crate: +100 Bonus Coins",
      createdAt: new Date(Date.now() - 1400),
    })
  );

  // Exact Kotlin observeCoinLedger() query: orderBy("createdAt", DESC).limit(25)
  await assertSucceeds(
    ledgerCol.orderBy("createdAt", "desc").limit(25).get()
  );

  // Future timestamp and cross-user reads/writes are denied
  await assertFails(
    ledgerCol.doc("tx_future").set({
      userId: ALICE_UID,
      type: "crate_reward",
      amount: 100,
      description: "Future hack",
      createdAt: new Date(Date.now() + 60000),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("coinLedger").orderBy("createdAt", "desc").limit(25).get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      activeThemeId: "crimson",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Legacy user profiles with null/missing optional fields allow atomic store purchases and reject invalid writes", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Legacy Player",
      email: null,
      photoUrl: null,
      accountNumber: null,
      accountId: null,
      preferredRegion: "USD",
      totalSavedUsd: 0,
      coinBalance: 500,
      legacyExtraField: "keep_me",
      // intentionally missing createdAt to mirror pre-migration documents
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const profileRef = aliceDb.collection("users").doc(ALICE_UID);
  const ledgerCol = profileRef.collection("coinLedger");

  // Atomic transaction: unlock cosmetic + write immutable coinLedger entry
  await assertSucceeds(
    aliceDb.runTransaction(async (tx) => {
      const snap = await tx.get(profileRef);
      const coins = snap.data().coinBalance;
      tx.update(profileRef, {
        coinBalance: coins - 80,
        unlockedItems: ["badge_starter", "title_player", "frame_default", "badge_hunter"],
        equippedBadgeId: "badge_hunter",
        updatedAt: new Date(Date.now() - 1000),
      });
      tx.set(ledgerCol.doc("tx_legacy_badge"), {
        userId: ALICE_UID,
        type: "store_purchase",
        amount: -80,
        description: "Unlocked badge: Deal Hunter",
        createdAt: new Date(Date.now() - 1000),
      });
    })
  );

  // Atomic transaction: unlock theme + write ledger entry
  await assertSucceeds(
    aliceDb.runTransaction(async (tx) => {
      const snap = await tx.get(profileRef);
      const coins = snap.data().coinBalance;
      tx.update(profileRef, {
        coinBalance: coins - 150,
        unlockedThemes: ["mint", "steel", "slate_light", "amber"],
        activeThemeId: "amber",
        updatedAt: new Date(Date.now() - 800),
      });
      tx.set(ledgerCol.doc("tx_legacy_theme"), {
        userId: ALICE_UID,
        type: "store_purchase",
        amount: -150,
        description: "Unlocked theme: Solar Amber",
        createdAt: new Date(Date.now() - 800),
      });
    })
  );

  // Strict checks still apply to every modified field
  await assertFails(
    profileRef.update({ coinBalance: -10, updatedAt: new Date(Date.now() - 500) })
  );
  await assertFails(
    profileRef.update({ activeThemeId: "invalid_theme", updatedAt: new Date(Date.now() - 500) })
  );
  await assertFails(
    profileRef.update({ isAdmin: true, updatedAt: new Date(Date.now() - 500) })
  );
  await assertFails(
    profileRef.update({ createdAt: new Date(Date.now() - 500), updatedAt: new Date(Date.now() - 500) })
  );
});

test("Marking a game awards exactly 25 coins once per game via claim_reward ledger entry", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const profileRef = aliceDb.collection("users").doc(ALICE_UID);
  const claimRef = profileRef.collection("claimed").doc("gp_999");
  const rewardRef = profileRef.collection("coinLedger").doc("claim_reward_gp_999");
  const past = new Date(Date.now() - 2000);

  await assertSucceeds(
    profileRef.set({
      userId: ALICE_UID,
      displayName: "Alex Gamer",
      preferredRegion: "USD",
      totalSavedUsd: 0,
      coinBalance: 0,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Atomic mark game + +25 coin reward
  await assertSucceeds(
    aliceDb.runTransaction(async (tx) => {
      const claimSnap = await tx.get(claimRef);
      const userSnap = await tx.get(profileRef);
      const rewardSnap = await tx.get(rewardRef);
      if (!claimSnap.exists) {
        tx.set(claimRef, {
          userId: ALICE_UID,
          giveawayId: "gp_999",
          title: "Free Indie Classic",
          platforms: "PC",
          worthUsd: 19.99,
          claimUrl: "https://example.com/claim",
          claimedAt: new Date(Date.now() - 1000),
        });
      }
      if (!rewardSnap.exists) {
        tx.update(profileRef, {
          totalSavedUsd: 19.99,
          coinBalance: userSnap.data().coinBalance + 25,
          updatedAt: new Date(Date.now() - 1000),
        });
        tx.set(rewardRef, {
          userId: ALICE_UID,
          type: "claim_reward",
          amount: 25,
          description: "Marked game: Free Indie Classic",
          createdAt: new Date(Date.now() - 1000),
        });
      }
    })
  );

  // Tampered claim_reward amount != 25 is rejected
  await assertFails(
    profileRef.collection("coinLedger").doc("claim_reward_tamper").set({
      userId: ALICE_UID,
      type: "claim_reward",
      amount: 500,
      description: "Tampered reward",
      createdAt: new Date(Date.now() - 500),
    })
  );

  // Overwriting existing claim_reward entry is rejected (immutable)
  await assertFails(
    rewardRef.update({ amount: 500 })
  );
});

test("DB customization fields and ownerEmail label are validated across user collections", async () => {
  const email = "alice@gmail.com";
  const spoofedEmail = "other@gmail.com";
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email }).firestore();
  const profileRef = aliceDb.collection("users").doc(ALICE_UID);
  const past = new Date(Date.now() - 3000);

  // Spoofed ownerEmail on profile create is rejected
  await assertFails(
    profileRef.set({
      userId: ALICE_UID,
      ownerEmail: spoofedEmail,
      displayName: "Alice",
      preferredRegion: "USD",
      totalSavedUsd: 0,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Valid profile create with ownerEmail and all customization fields succeeds
  await assertSucceeds(
    profileRef.set({
      userId: ALICE_UID,
      ownerEmail: email,
      email,
      displayName: "Alice",
      preferredRegion: "USD",
      totalSavedUsd: 0,
      bio: "Indie RPG hunter",
      cardStyle: "showcase",
      cornerStyle: "pill",
      fontScaleMode: "large",
      preferredLanguage: "ar",
      defaultTab: "deals",
      favoriteGenre: "RPG",
      showSavingsBadge: true,
      showStoreNames: false,
      compactPrices: true,
      autoSyncPreferences: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Invalid customization enum or oversized bio rejected
  await assertFails(profileRef.update({ cardStyle: "giant", updatedAt: new Date(Date.now() - 500) }));
  await assertFails(profileRef.update({ cornerStyle: "hexagon", updatedAt: new Date(Date.now() - 500) }));
  await assertFails(profileRef.update({ fontScaleMode: "huge", updatedAt: new Date(Date.now() - 500) }));
  await assertFails(profileRef.update({ preferredLanguage: "fr", updatedAt: new Date(Date.now() - 500) }));
  await assertFails(profileRef.update({ defaultTab: "admin", updatedAt: new Date(Date.now() - 500) }));
  await assertFails(profileRef.update({ bio: "x".repeat(161), updatedAt: new Date(Date.now() - 500) }));
  await assertFails(profileRef.update({ ownerEmail: spoofedEmail, updatedAt: new Date(Date.now() - 500) }));

  // Matching ownerEmail succeeds across all 5 private subcollections
  await assertSucceeds(
    profileRef.collection("coinLedger").doc("tx_email_ok").set({
      userId: ALICE_UID,
      ownerEmail: email,
      type: "claim_reward",
      amount: 25,
      description: "Marked game",
      createdAt: past,
    })
  );
  await assertSucceeds(
    profileRef.collection("wishlist").doc("g_1").set({
      userId: ALICE_UID,
      ownerEmail: email,
      gameId: "g_1",
      title: "Hades II",
      storeName: "Steam",
      salePrice: 24.99,
      normalPrice: 29.99,
      cheapestEver: 24.99,
      savingsPct: 17,
      metacriticScore: 94,
      steamRatingPct: 97,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    profileRef.collection("alerts").doc("a_1").set({
      userId: ALICE_UID,
      ownerEmail: email,
      gameId: "g_1",
      gameTitle: "Hades II",
      targetPriceUsd: 19.99,
      minDiscountPercent: 30,
      notifyOnFree: true,
      enabled: true,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    profileRef.collection("claimed").doc("c_1").set({
      userId: ALICE_UID,
      ownerEmail: email,
      giveawayId: "c_1",
      title: "Control",
      platforms: "PC",
      worthUsd: 29.99,
      claimUrl: "https://example.com",
      claimedAt: past,
    })
  );
  await assertSucceeds(
    profileRef.collection("aiSummaries").doc("g_1").set({
      userId: ALICE_UID,
      ownerEmail: email,
      gameId: "g_1",
      pros: ["Crisp combat"],
      cons: ["Early access"],
      recentSentiment: "Overwhelmingly positive",
      verdict: "Buy now",
      sentimentScore: 95,
      generatedAt: past,
    })
  );

  // Spoofed ownerEmail rejected across subcollections
  await assertFails(
    profileRef.collection("coinLedger").doc("tx_email_bad").set({
      userId: ALICE_UID,
      ownerEmail: spoofedEmail,
      type: "claim_reward",
      amount: 25,
      description: "Spoof",
      createdAt: past,
    })
  );
  await assertFails(
    profileRef.collection("wishlist").doc("g_bad").set({
      userId: ALICE_UID,
      ownerEmail: spoofedEmail,
      gameId: "g_bad",
      title: "Spoof",
      storeName: "Steam",
      salePrice: 1,
      normalPrice: 10,
      cheapestEver: 1,
      savingsPct: 90,
      metacriticScore: 80,
      steamRatingPct: 80,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    profileRef.collection("claimed").doc("c_bad").set({
      userId: ALICE_UID,
      ownerEmail: spoofedEmail,
      giveawayId: "c_bad",
      title: "Spoof",
      platforms: "PC",
      worthUsd: 9.99,
      claimUrl: "https://example.com",
      claimedAt: past,
    })
  );
});

test("Exact 39-field Kotlin ensureUserProfile transaction succeeds for new and existing users", async () => {
  const uid = "8nDbhzC1NuNS4FfhjIWF1gnqZew2";
  const email = "dheekerr9@gmail.com";
  const userDb = testEnv.authenticatedContext(uid, { email, email_verified: true }).firestore();
  const docRef = userDb.collection("users").doc(uid);
  const counterRef = userDb.collection("counters").doc("accounts");
  const past = new Date(Date.now() - 2000);

  // Brand-new user transaction (all 39 fields + counters/accounts create)
  await assertSucceeds(
    userDb.runTransaction(async (tx) => {
      const snap = await tx.get(docRef);
      const counterSnap = await tx.get(counterRef);
      if (!counterSnap.exists) {
        tx.set(counterRef, { nextNumber: 3, updatedAt: past });
      }
      if (!snap.exists) {
        tx.set(docRef, {
          userId: uid,
          displayName: "omegame Player",
          accountNumber: 2,
          accountId: "000000002",
          email,
          ownerEmail: email,
          photoUrl: "https://lh3.googleusercontent.com/a/example",
          preferredRegion: "USD",
          totalSavedUsd: 0.0,
          coinBalance: 0,
          totalAdsWatched: 0,
          dailyAdsWatched: 0,
          lastAdDayKey: "",
          claimedMilestones: [],
          unlockedItems: ["badge_starter", "title_player", "frame_default"],
          equippedBadgeId: "badge_starter",
          equippedFrameId: "frame_default",
          equippedTitle: "Player",
          doubleCoinsUntilEpoch: 0,
          spotlightUntilEpoch: 0,
          aiBoostCredits: 0,
          adFree: false,
          adFreePlan: "none",
          adFreeUntilEpoch: 0,
          activeThemeId: "mint",
          unlockedThemes: ["mint", "steel", "slate_light"],
          bio: "",
          cardStyle: "comfortable",
          cornerStyle: "rounded",
          fontScaleMode: "normal",
          preferredLanguage: "en",
          defaultTab: "drops",
          favoriteGenre: "All",
          showSavingsBadge: true,
          showStoreNames: true,
          compactPrices: false,
          autoSyncPreferences: true,
          createdAt: past,
          updatedAt: past,
        });
      }
    })
  );

  // Existing user transaction with missing ownerEmail updates cleanly
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc("legacy_user_1").set({
      userId: "legacy_user_1",
      displayName: "Legacy",
      accountNumber: 1,
      accountId: "000000001",
      email,
      preferredRegion: "USD",
      totalSavedUsd: 0,
      createdAt: past,
      updatedAt: past,
    });
  });
  const legacyDb = testEnv.authenticatedContext("legacy_user_1", { email, email_verified: true }).firestore();
  await assertSucceeds(
    legacyDb.collection("users").doc("legacy_user_1").update({
      ownerEmail: email,
      email,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});


