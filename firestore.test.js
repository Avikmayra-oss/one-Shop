const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const OWNER_UID = "owner_001";
const CUSTOMER_UID = "customer_002";
const PARTNER_UID = "partner_003";
const ATTACKER_UID = "attacker_999";
const SUPER_ADMIN_EMAIL = "homepc21111@gmail.com";
const SECONDARY_SUPER_ADMIN_EMAIL = "avikmayra1@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 2000) {
  return new Date(Date.now() - msOffset);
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
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("businesses").where("status", "==", "Approved").get());
  await assertFails(unauthDb.collection("users").doc(CUSTOMER_UID).get());
  await assertFails(
    unauthDb.collection("orders").doc("order_1").set({
      businessId: "biz_1",
      branchId: "branch_1",
      ownerUid: OWNER_UID,
      customerUid: CUSTOMER_UID,
      fulfillmentType: "Pickup",
      totalAmount: 100,
      paymentMethod: "Cash",
      paymentStatus: "Pending",
      orderStatus: "Placed",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("User profile isolation and strict schema validation", async () => {
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const attackerDb = testEnv.authenticatedContext(ATTACKER_UID).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    custDb.collection("users").doc(CUSTOMER_UID).set({
      userId: CUSTOMER_UID,
      fullName: "Aarav Sen",
      mobileNumber: "9876543210",
      mobileVerified: true,
      preferredLanguage: "en",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject ghost field / shadow update
  await assertFails(
    custDb.collection("users").doc(CUSTOMER_UID).update({
      isSuperAdmin: true,
      updatedAt: pastDate(1000),
    })
  );

  // Cross-user PII read/write blocked
  await assertFails(attackerDb.collection("users").doc(CUSTOMER_UID).get());
  await assertFails(
    attackerDb.collection("users").doc(CUSTOMER_UID).update({
      fullName: "Hacked",
      updatedAt: pastDate(1000),
    })
  );

  // Valid partial update succeeds
  await assertSucceeds(
    custDb.collection("users").doc(CUSTOMER_UID).update({
      preferredLanguage: "hi",
      updatedAt: pastDate(1000),
    })
  );
});

test("Business registration prevents self-approval; Super Admin approves", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const superDb = testEnv.authenticatedContext("super_1", {
    email: SUPER_ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const spoofSuperDb = testEnv.authenticatedContext("spoof_1", {
    email: SUPER_ADMIN_EMAIL,
    email_verified: false,
  }).firestore();

  const ts = pastDate(5000);

  // Owner cannot create already Approved or PREMIUM business
  await assertFails(
    ownerDb.collection("businesses").doc("biz_1").set({
      ownerUid: OWNER_UID,
      ownerName: "Riya Das",
      businessName: "Das Fresh Mart",
      status: "Approved",
      subscriptionTier: "BASIC",
      subscriptionStatus: "Trial",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Owner creates Submitted BASIC business
  await assertSucceeds(
    ownerDb.collection("businesses").doc("biz_1").set({
      ownerUid: OWNER_UID,
      ownerName: "Riya Das",
      businessName: "Das Fresh Mart",
      categories: ["Grocery"],
      status: "Submitted",
      subscriptionTier: "BASIC",
      subscriptionStatus: "Trial",
      staffUids: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Unverified email spoof cannot approve
  await assertFails(
    spoofSuperDb.collection("businesses").doc("biz_1").update({
      status: "Approved",
      updatedAt: pastDate(1000),
    })
  );

  // Verified Super Admin approves & upgrades plan
  await assertSucceeds(
    superDb.collection("businesses").doc("biz_1").update({
      status: "Approved",
      subscriptionTier: "GROWTH",
      subscriptionStatus: "Active",
      updatedAt: pastDate(1000),
    })
  );

  // Secondary verified Super Admin (avikmayra1@gmail.com) can also read & suspend/moderate
  const secondarySuperDb = testEnv.authenticatedContext("super_2", {
    email: SECONDARY_SUPER_ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const spoofSecondarySuperDb = testEnv.authenticatedContext("spoof_2", {
    email: SECONDARY_SUPER_ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  await assertSucceeds(secondarySuperDb.collection("businesses").doc("biz_1").get());
  await assertFails(
    spoofSecondarySuperDb.collection("businesses").doc("biz_1").update({
      status: "Suspended",
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    secondarySuperDb.collection("businesses").doc("biz_1").update({
      status: "Suspended",
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    superDb.collection("businesses").doc("biz_1").update({
      status: "Approved",
      updatedAt: pastDate(200),
    })
  );
});

test("Multi-tenant business isolation and customer inventory reservation", async () => {
  const ts = pastDate(10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("businesses").doc("biz_1").set({
      ownerUid: OWNER_UID,
      ownerName: "Riya Das",
      businessName: "Das Fresh Mart",
      status: "Approved",
      subscriptionTier: "BASIC",
      subscriptionStatus: "Trial",
      staffUids: [PARTNER_UID],
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("inventory").doc("inv_1").set({
      businessId: "biz_1",
      branchId: "branch_1",
      productId: "prod_1",
      productName: "Organic Rice",
      ownerUid: OWNER_UID,
      staffUids: [PARTNER_UID],
      physicalStock: 10,
      reservedStock: 1,
      minStockLevel: 2,
      active: true,
      updatedAt: ts,
    });
    await db.collection("businesses").doc("biz_1").collection("expenses").doc("exp_1").set({
      businessId: "biz_1",
      branchId: "branch_1",
      ownerUid: OWNER_UID,
      staffUids: [PARTNER_UID],
      title: "Shop Rent",
      category: "Rent",
      amount: 5000,
      createdAt: ts,
    });
  });

  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const attackerDb = testEnv.authenticatedContext(ATTACKER_UID).firestore();

  // Customer can reserve stock within physicalStock bounds
  await assertSucceeds(
    custDb.collection("inventory").doc("inv_1").update({
      reservedStock: 3,
      updatedAt: pastDate(1000),
    })
  );

  // Customer cannot mutate physicalStock or reserve beyond physicalStock
  await assertFails(
    custDb.collection("inventory").doc("inv_1").update({
      physicalStock: 999,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    custDb.collection("inventory").doc("inv_1").update({
      reservedStock: 15,
      updatedAt: pastDate(1000),
    })
  );

  // Customer and rival business cannot read private expenses
  await assertFails(
    custDb.collection("businesses").doc("biz_1").collection("expenses").doc("exp_1").get()
  );
  await assertFails(
    attackerDb.collection("businesses").doc("biz_1").collection("expenses").get()
  );
  await assertFails(
    attackerDb.collection("businesses").doc("biz_1").collection("expenses")
      .where("ownerUid", "==", OWNER_UID).get()
  );

  // Customer can place an order and query own orders; unfiltered query fails
  await assertSucceeds(
    custDb.collection("orders").doc("order_1").set({
      businessId: "biz_1",
      branchId: "branch_1",
      ownerUid: OWNER_UID,
      staffUids: [PARTNER_UID],
      customerUid: CUSTOMER_UID,
      fulfillmentType: "Pickup",
      items: ["Organic Rice x2"],
      totalAmount: 240,
      paymentMethod: "Cash",
      paymentStatus: "Pending",
      orderStatus: "Placed",
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    custDb.collection("orders").where("customerUid", "==", CUSTOMER_UID).get()
  );
  await assertFails(custDb.collection("orders").get());
  await assertFails(
    attackerDb.collection("orders").doc("order_1").get()
  );
});

test("Employee mobile invitation claim prevents unauthorized access", async () => {
  const ts = pastDate(10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(PARTNER_UID).set({
      userId: PARTNER_UID,
      fullName: "Kiran Roy",
      mobileNumber: "9123456789",
      mobileVerified: true,
      preferredLanguage: "en",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(ATTACKER_UID).set({
      userId: ATTACKER_UID,
      fullName: "Eve",
      mobileNumber: "9999999999",
      mobileVerified: true,
      preferredLanguage: "en",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("businesses").doc("biz_1").set({
      ownerUid: OWNER_UID,
      ownerName: "Riya Das",
      businessName: "Das Fresh Mart",
      status: "Approved",
      subscriptionTier: "BASIC",
      subscriptionStatus: "Trial",
      staffUids: [],
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("mobileInvites").doc("9123456789").set({
      mobileNumber: "9123456789",
      businessId: "biz_1",
      branchId: "branch_1",
      ownerUid: OWNER_UID,
      designation: "Cashier",
      permissions: ["CREATE_BILLS", "PROCESS_ORDERS"],
      status: "Pending",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const partnerDb = testEnv.authenticatedContext(PARTNER_UID).firestore();
  const attackerDb = testEnv.authenticatedContext(ATTACKER_UID).firestore();

  // Attacker cannot read partner's mobileInvite or claim staffUids
  await assertFails(attackerDb.collection("mobileInvites").doc("9123456789").get());
  await assertFails(
    attackerDb.collection("businesses").doc("biz_1").update({
      staffUids: [ATTACKER_UID],
      updatedAt: pastDate(1000),
    })
  );

  // Authorized Partner can read own invite, claim into staffUids, and mark invite Accepted
  await assertSucceeds(partnerDb.collection("mobileInvites").doc("9123456789").get());
  await assertSucceeds(
    partnerDb.collection("businesses").doc("biz_1").update({
      staffUids: [PARTNER_UID],
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    partnerDb.collection("mobileInvites").doc("9123456789").update({
      status: "Accepted",
      updatedAt: pastDate(1000),
    })
  );
});

test("Staff array-contains queries and missing mobileInvites lookup match production flows", async () => {
  const ts = pastDate(10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(CUSTOMER_UID).set({
      userId: CUSTOMER_UID,
      fullName: "Avik",
      mobileNumber: "+918972229313",
      mobileVerified: true,
      preferredLanguage: "en",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("businesses").doc("biz_staff").set({
      ownerUid: OWNER_UID,
      ownerName: "Owner",
      businessName: "Partner Shop",
      status: "Submitted",
      subscriptionTier: "BASIC",
      subscriptionStatus: "Trial",
      staffUids: [PARTNER_UID],
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("businesses").doc("biz_staff").collection("expenses").doc("exp_staff").set({
      businessId: "biz_staff",
      branchId: "br_staff",
      ownerUid: OWNER_UID,
      staffUids: [PARTNER_UID],
      title: "Power Bill",
      category: "Utilities",
      amount: 450,
      createdAt: ts,
    });
  });

  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const partnerDb = testEnv.authenticatedContext(PARTNER_UID).firestore();

  // Regular user queries on businesses, branches, products, inventory, orders
  await assertSucceeds(custDb.collection("businesses").where("status", "==", "Approved").get());
  await assertSucceeds(custDb.collection("businesses").where("ownerUid", "==", CUSTOMER_UID).get());
  await assertSucceeds(custDb.collection("businesses").where("staffUids", "array-contains", CUSTOMER_UID).get());
  await assertSucceeds(partnerDb.collection("businesses").where("staffUids", "array-contains", PARTNER_UID).get());
  await assertSucceeds(partnerDb.collection("branches").where("staffUids", "array-contains", PARTNER_UID).get());
  await assertSucceeds(partnerDb.collection("products").where("staffUids", "array-contains", PARTNER_UID).get());
  await assertSucceeds(partnerDb.collection("inventory").where("staffUids", "array-contains", PARTNER_UID).get());
  await assertSucceeds(partnerDb.collection("orders").where("staffUids", "array-contains", PARTNER_UID).get());
  await assertSucceeds(
    partnerDb.collection("businesses").doc("biz_staff").collection("expenses")
      .where("staffUids", "array-contains", PARTNER_UID).get()
  );

  // User checking their own non-existent mobileInvites document succeeds (exists === false)
  const snap = await assertSucceeds(custDb.collection("mobileInvites").doc("+918972229313").get());
  if (snap.exists) {
    throw new Error("Expected non-existent invite document");
  }

  // Another user probing a different missing mobileInvites document is denied
  await assertFails(partnerDb.collection("mobileInvites").doc("+918972229313").get());
});

test("Super Admin Firestore authorization allows homepc21111 and avikmayra1 only", async () => {
  const ts = pastDate(2000);
  const primarySuperDb = testEnv.authenticatedContext("super_homepc", {
    email: SUPER_ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const secondarySuperDb = testEnv.authenticatedContext("super_avik", {
    email: SECONDARY_SUPER_ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const spoofUnverifiedDb = testEnv.authenticatedContext("spoof_avik", {
    email: SECONDARY_SUPER_ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  const attackerDb = testEnv.authenticatedContext(ATTACKER_UID, {
    email: "random@example.com",
    email_verified: true,
  }).firestore();

  await assertSucceeds(
    primarySuperDb.collection("superAdmins").doc("super_homepc").set({
      uid: "super_homepc",
      email: SUPER_ADMIN_EMAIL,
      role: "SUPER_ADMIN",
      active: true,
      authorizedBy: "email_allowlist",
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    secondarySuperDb.collection("superAdmins").doc("super_avik").set({
      uid: "super_avik",
      email: SECONDARY_SUPER_ADMIN_EMAIL,
      role: "SUPER_ADMIN",
      active: true,
      authorizedBy: "email_allowlist",
      updatedAt: ts,
    })
  );

  await assertFails(
    spoofUnverifiedDb.collection("superAdmins").doc("spoof_avik").set({
      uid: "spoof_avik",
      email: SECONDARY_SUPER_ADMIN_EMAIL,
      role: "SUPER_ADMIN",
      active: true,
      authorizedBy: "email_allowlist",
      updatedAt: ts,
    })
  );

  await assertFails(
    attackerDb.collection("superAdmins").doc(ATTACKER_UID).set({
      uid: ATTACKER_UID,
      email: "random@example.com",
      role: "SUPER_ADMIN",
      active: true,
      authorizedBy: "self",
      updatedAt: ts,
    })
  );
});


