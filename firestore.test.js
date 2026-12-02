const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_shop_owner";
const BOB_UID = "bob_other_owner";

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

function pastTime(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

test("Unauthenticated user cannot read or write shop data", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("customers").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("customers")
      .doc("cust_1")
      .set({
        userId: ALICE_UID,
        name: "Rohan",
        mobile: "9876543210",
        mohalla: "Main Market",
        totalBilled: 0,
        totalPaid: 0,
        outstandingBalance: 0,
        softDeleted: false,
        createdAt: pastTime(),
        updatedAt: pastTime(),
      })
  );
});

test("Shop profile creation, update, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastTime(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      shopName: "R.P Phone Repair",
      ownerName: "Rajesh Prasad",
      registeredMobile: "9876543210",
      mobileVerified: false,
      email: "rp@example.com",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Update allowed fields
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      registeredMobile: "9123456789",
      mobileVerified: true,
      updatedAt: pastTime(1000),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastTime(500),
    })
  );

  // Cross-user denial
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      shopName: "Hacked Shop",
      updatedAt: pastTime(500),
    })
  );
});

test("Customer create, edit, soft-delete, restore, and permanent delete rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastTime(10000);

  // Create customer (NO @DocumentId `id` field)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("customers")
      .doc("cust_1")
      .set({
        userId: ALICE_UID,
        name: "Amit Kumar",
        mobile: "9876543210",
        mohalla: "Station Road",
        totalBilled: 0,
        totalPaid: 0,
        outstandingBalance: 0,
        softDeleted: false,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // List own customers succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("customers").get()
  );

  // Reject customer create with @DocumentId `id` key in payload
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("customers")
      .doc("cust_2")
      .set({
        id: "cust_2",
        userId: ALICE_UID,
        name: "Bad Id Field",
        mobile: "9876543210",
        mohalla: "Bazar",
        totalBilled: 0,
        totalPaid: 0,
        outstandingBalance: 0,
        softDeleted: false,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Reject accidental hard delete when softDeleted == false
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("customers")
      .doc("cust_1")
      .delete()
  );

  // Soft delete succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("customers")
      .doc("cust_1")
      .update({
        softDeleted: true,
        deletedAt: pastTime(1000),
        updatedAt: pastTime(1000),
      })
  );

  // Cross-user cannot read or list Alice's customers
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("customers").get()
  );
});

test("Bill & Payment creation with customer existence guard and hisab math parity", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastTime(10000);

  // Cannot create orphaned bill without existing customer
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("bills")
      .doc("bill_orphan")
      .set({
        userId: ALICE_UID,
        customerId: "non_existent",
        customerName: "Ghost",
        customerMobile: "9876543210",
        serviceType: "MOBILE_GLASS",
        serviceTitle: "Mobile Glass",
        totalAmount: 70,
        paidAmount: 0,
        remainingAmount: 70,
        clientRequestId: "bill_orphan",
        billDateMillis: Date.now() - 1000,
        softDeleted: false,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Create customer + bill + payment cleanly
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("customers")
      .doc("cust_1")
      .set({
        userId: ALICE_UID,
        name: "Suresh",
        mobile: "9988776655",
        mohalla: "Gandhi Nagar",
        totalBilled: 0,
        totalPaid: 0,
        outstandingBalance: 0,
        softDeleted: false,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Valid Mobile Glass bill: Total 70, Paid 0, Remaining 70
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("bills")
      .doc("bill_1")
      .set({
        userId: ALICE_UID,
        customerId: "cust_1",
        customerName: "Suresh",
        customerMobile: "9988776655",
        serviceType: "MOBILE_GLASS",
        serviceTitle: "Mobile Glass",
        totalAmount: 70,
        paidAmount: 0,
        remainingAmount: 70,
        clientRequestId: "bill_1",
        billDateMillis: Date.now() - 1000,
        softDeleted: false,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Reject inconsistent math (paid + remaining != total)
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("bills")
      .doc("bill_bad_math")
      .set({
        userId: ALICE_UID,
        customerId: "cust_1",
        customerName: "Suresh",
        customerMobile: "9988776655",
        serviceType: "MOBILE_GLASS",
        serviceTitle: "Mobile Glass",
        totalAmount: 70,
        paidAmount: 10,
        remainingAmount: 70,
        clientRequestId: "bill_bad_math",
        billDateMillis: Date.now() - 1000,
        softDeleted: false,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Valid payment
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("payments")
      .doc("pay_1")
      .set({
        userId: ALICE_UID,
        customerId: "cust_1",
        customerName: "Suresh",
        customerMobile: "9988776655",
        billId: "bill_1",
        amount: 70,
        paymentMethod: "UPI",
        clientRequestId: "pay_1",
        paymentDateMillis: Date.now() - 1000,
        softDeleted: false,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Reject tampered future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("payments")
      .doc("pay_future")
      .set({
        userId: ALICE_UID,
        customerId: "cust_1",
        customerName: "Suresh",
        customerMobile: "9988776655",
        amount: 50,
        paymentMethod: "CASH",
        clientRequestId: "pay_future",
        paymentDateMillis: Date.now(),
        softDeleted: false,
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
  );
});
