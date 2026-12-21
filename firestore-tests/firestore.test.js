
const fs = require("node:fs");
const path = require("node:path");

const {
  initializeTestEnvironment,
  assertFails
} = require("@firebase/rules-unit-testing");

const {
  doc,
  getDoc,
  setDoc,
  collection,
  getDocs
} = require("firebase/firestore");

const PROJECT_ID = "demo-vb-firestore-tests";

let testEnv;

describe("VB Firestore security rules - safe baseline", function () {
  this.timeout(15000);

  before(async function () {
    const rules = fs.readFileSync(
      path.join(__dirname, "firestore.rules"),
      "utf8"
    );

    testEnv = await initializeTestEnvironment({
      projectId: PROJECT_ID,
      firestore: {
        host: "127.0.0.1",
        port: 8080,
        rules
      }
    });
  });

  after(async function () {
    if (testEnv) {
      await testEnv.cleanup();
    }
  });

  it("blocks unauthenticated reads", async function () {
    const db = testEnv.unauthenticatedContext().firestore();

    await assertFails(
      getDoc(doc(db, "groups/test-group"))
    );
  });

  it("blocks unauthenticated writes", async function () {
    const db = testEnv.unauthenticatedContext().firestore();

    await assertFails(
      setDoc(doc(db, "groups/test-group"), {
        name: "Unauthorized group"
      })
    );
  });

  it("blocks authenticated reads", async function () {
    const db = testEnv.authenticatedContext("user-one").firestore();

    await assertFails(
      getDoc(doc(db, "groups/test-group"))
    );
  });

  it("blocks authenticated writes", async function () {
    const db = testEnv.authenticatedContext("user-one").firestore();

    await assertFails(
      setDoc(doc(db, "groups/test-group"), {
        name: "Unauthorized group"
      })
    );
  });

  it("blocks unauthenticated group listing", async function () {
    const db = testEnv.unauthenticatedContext().firestore();

    await assertFails(
      getDocs(collection(db, "groups"))
    );
  });
});
