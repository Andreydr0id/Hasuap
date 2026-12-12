const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_101";
const BOB_UID = "bob_uid_202";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
}

function makeValidProfile(ts = pastDate(5000)) {
  return {
    name: "DE-Frankfurt-Reality",
    protocol: "vless",
    address: "de1.example.net",
    port: 443,
    uuid: "11111111-2222-3333-4444-555555555555",
    flow: "xtls-rprx-vision",
    security: "reality",
    sni: "www.microsoft.com",
    fingerprint: "chrome",
    publicKey: "testPublicKeyBase64Url",
    shortId: "ab12cd34",
    spiderX: "/",
    transport: "tcp",
    transportPath: "",
    transportHost: "",
    serviceName: "",
    alpn: "h2,http/1.1",
    allowInsecure: false,
    rawUri: "vless://11111111-2222-3333-4444-555555555555@de1.example.net:443?security=reality#DE-Frankfurt-Reality",
    favorite: false,
    lowPriority: false,
    lastPingMs: -1,
    createdAt: ts,
    updatedAt: ts,
  };
}

function makeValidSubscription(ts = pastDate(5000)) {
  return {
    name: "Primary Pool",
    url: "https://sub.example.net/api/v1/client/subscribe?token=abc",
    autoUpdateHours: 12,
    uploadBytes: 1024,
    downloadBytes: 2048,
    totalBytes: 107374182400,
    expireEpochSec: 1893456000,
    nodeCount: 5,
    lastUpdatedEpochSec: 1700000000,
    createdAt: ts,
    updatedAt: ts,
  };
}

function makeValidRule(ts = pastDate(5000)) {
  return {
    label: "Bypass local banking",
    matchType: "domain_suffix",
    pattern: "example.ru",
    action: "direct",
    enabled: true,
    priority: 10,
    createdAt: ts,
    updatedAt: ts,
  };
}

function makeValidSettings(ts = pastDate(5000)) {
  return {
    selectionMode: "urltest",
    activePreset: "balanced",
    urlTestEndpoint: "https://www.gstatic.com/generate_204",
    urlTestIntervalSec: 300,
    urlTestToleranceMs: 50,
    autoSelectConfig: {
      preferFavorites: false,
      fallbackSortByPing: false,
      fallbackToleranceMs: 300,
      maxPingMs: 0,
      autoProbeOnConnect: true,
      interruptConnectionsOnSwitch: false,
      preferredRegions: "",
      excludeNameKeywords: "",
    },
    tlsConfig: {
      fragmentEnabled: true,
      fragmentPackets: "tlshello",
      fragmentLength: "10-30",
      fragmentInterval: "10-20",
      recordFragmentEnabled: false,
      mixedCaseSni: true,
      paddingEnabled: false,
      paddingSize: "100-200",
      utlsFingerprint: "chrome",
      echEnabled: false,
      echConfig: "",
      alpn: "h2,http/1.1",
      allowInsecure: false,
      muxEnabled: false,
      muxProtocol: "h2mux",
      muxMaxStreams: 8,
      muxPadding: true,
      brutalEnabled: false,
      brutalUpMbps: 100,
      brutalDownMbps: 100,
    },
    warpConfig: {
      enabled: false,
      mode: "proxy_to_warp",
      endpoint: "162.159.192.1:2408",
      privateKey: "",
      peerPublicKey: "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo=",
      ipv4: "172.16.0.2/32",
      ipv6: "",
      reserved: "0,0,0",
      clientId: "",
      licenseKey: "",
      mtu: 1280,
      noiseEnabled: true,
      noiseMode: "m4",
      noiseCount: "5-10",
      noiseSize: "10-30",
      noiseDelay: "10-20",
    },
    routingFlags: {
      bypassLan: true,
      bypassRegion: true,
      blockAds: true,
      blockQuic: false,
      globalProxy: false,
      regionCode: "ru",
    },
    splitTunnelMode: "all",
    splitTunnelPackages: [],
    dnsRemote: "https://1.1.1.1/dns-query",
    dnsDirect: "https://dns.google/dns-query",
    fakeIp: true,
    tunStack: "mixed",
    mtu: 1400,
    ipv6Mode: "prefer_ipv4",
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.doc(`users/${ALICE_UID}`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/profiles`).get());
  await assertFails(db.doc(`users/${ALICE_UID}/profiles/p1`).set(makeValidProfile()));
  await assertFails(db.collection(`users/${ALICE_UID}/subscriptions`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/routingRules`).get());
  await assertFails(db.doc(`users/${ALICE_UID}/settings/config`).get());
});

test("User profile: owner create/update succeeds; cross-user & ghost fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(8000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}`).set({
      userId: ALICE_UID,
      displayName: "Alice",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}`).update({
      displayName: "Alice Updated",
      updatedAt: pastDate(1000),
    })
  );

  // Immutable createdAt rejection
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}`).update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Ghost field rejection
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}`).update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );

  // Cross-user read/write & list users forbidden
  await assertFails(bobDb.doc(`users/${ALICE_UID}`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}`).update({ displayName: "Hacked", updatedAt: pastDate(500) }));
  await assertFails(aliceDb.collection("users").get());
});

test("VPN Profiles: CRUD, partial ping/favorite updates, empty list, and invalid payload rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Empty subcollection list works for owner
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/profiles`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/profiles`).get());

  // Valid create (no @DocumentId 'id' field)
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/profiles/node_1`).set(makeValidProfile()));

  // Partial update: ping
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/profiles/node_1`).update({
      lastPingMs: 48,
      updatedAt: pastDate(1000),
    })
  );

  // Partial update: favorite & lowPriority mutual exclusion
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/profiles/node_1`).update({
      favorite: true,
      lowPriority: false,
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/profiles/node_1`).update({
      lowPriority: true,
      favorite: false,
      updatedAt: pastDate(400),
    })
  );

  // Reject non-boolean lowPriority
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/profiles/node_1`).update({
      lowPriority: "yes",
      updatedAt: pastDate(300),
    })
  );

  // Legacy profile without lowPriority can still be updated with lowPriority
  const legacyProfile = makeValidProfile();
  delete legacyProfile.lowPriority;
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`users/${ALICE_UID}/profiles/node_legacy`).set(legacyProfile);
  });
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/profiles/node_legacy`).update({
      lowPriority: true,
      favorite: false,
      updatedAt: pastDate(300),
    })
  );

  // Reject @DocumentId 'id' inside written document
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/profiles/node_bad_id`).set({
      id: "node_bad_id",
      ...makeValidProfile(),
    })
  );

  // Reject invalid port & future timestamp
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/profiles/node_bad_port`).set({
      ...makeValidProfile(),
      port: 70000,
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/profiles/node_future`).set(
      makeValidProfile(new Date(Date.now() + 120000))
    )
  );

  // Reject invalid protocol enum
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/profiles/node_bad_proto`).set({
      ...makeValidProfile(),
      protocol: "unknown",
    })
  );

  // Cross-user read/update/delete denied
  await assertFails(bobDb.doc(`users/${ALICE_UID}/profiles/node_1`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/profiles/node_1`).delete());

  // Owner delete succeeds
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/profiles/node_1`).delete());
});

test("Subscriptions & RoutingRules: owner CRUD & cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/subscriptions/sub_1`).set(makeValidSubscription()));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/subscriptions`).get());
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/subscriptions/sub_1`).update({
      nodeCount: 12,
      lastUpdatedEpochSec: 1710000000,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(bobDb.collection(`users/${ALICE_UID}/subscriptions`).get());

  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/routingRules/rule_1`).set(makeValidRule()));
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/routingRules/rule_1`).update({
      enabled: false,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/routingRules/rule_bad`).set({
      ...makeValidRule(),
      action: "drop_all",
    })
  );
  await assertFails(bobDb.doc(`users/${ALICE_UID}/routingRules/rule_1`).get());
});

test("TunnelSettings singleton 'config': valid create/update, rejects arbitrary docId & ghost tls keys", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/settings/config`).set(makeValidSettings()));
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/settings/config`).get());
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/settings/config`).update({
      selectionMode: "fallback",
      activePreset: "anti_dpi",
      splitTunnelMode: "bypass",
      splitTunnelPackages: ["com.android.chrome"],
      updatedAt: pastDate(1000),
    })
  );

  // Reject arbitrary document ID or collection list
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/settings/other`).set(makeValidSettings()));
  await assertFails(aliceDb.collection(`users/${ALICE_UID}/settings`).get());

  // Update autoSelectConfig & manual selection mode (matches Kotlin TunnelSettings.toUpdateMap)
  const nextAuto = {
    ...makeValidSettings().autoSelectConfig,
    preferFavorites: true,
    fallbackToleranceMs: 250,
    preferredRegions: "de,nl",
  };
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/settings/config`).update({
      selectionMode: "manual",
      autoSelectConfig: nextAuto,
      updatedAt: pastDate(600),
    })
  );

  // Reject ghost key & out-of-range fallbackToleranceMs inside autoSelectConfig
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/settings/config`).update({
      autoSelectConfig: { ...nextAuto, ghostFlag: true },
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/settings/config`).update({
      autoSelectConfig: { ...nextAuto, fallbackToleranceMs: 5 },
      updatedAt: pastDate(500),
    })
  );

  // Legacy settings document without autoSelectConfig updates cleanly when adding autoSelectConfig
  const legacySettings = makeValidSettings();
  delete legacySettings.autoSelectConfig;
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`users/${ALICE_UID}/settings/config`).set(legacySettings);
  });
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/settings/config`).update({
      selectionMode: "manual",
      autoSelectConfig: nextAuto,
      updatedAt: pastDate(400),
    })
  );

  // Reject ghost key inside tlsConfig map
  const badTls = makeValidSettings();
  badTls.tlsConfig.maliciousFlag = true;
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/settings/config`).update({ tlsConfig: badTls.tlsConfig, updatedAt: pastDate(500) }));

  // Reject out-of-range MTU
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/settings/config`).update({ mtu: 500, updatedAt: pastDate(500) }));

  // Cross-user read denied
  await assertFails(bobDb.doc(`users/${ALICE_UID}/settings/config`).get());
});
