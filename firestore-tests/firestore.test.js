
const fs = require("node:fs");
const path = require("node:path");

const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds
} = require("@firebase/rules-unit-testing");

const {
  doc,
  getDoc,
  setDoc,
  collection,
  getDocs,
  deleteDoc,
  writeBatch,
  serverTimestamp
} = require("firebase/firestore");

const PROJECT_ID = "demo-vb-firestore-tests";

let testEnv;

describe("VB Firestore security rules", function () {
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
    await assertFails(getDoc(doc(db, "groups/test-group")));
  });

  it("blocks unauthenticated writes", async function () {
    const db = testEnv.unauthenticatedContext().firestore();
    await assertFails(setDoc(doc(db, "groups/test-group"), {
      name: "Unauthorized group"
    }));
  });

  it("blocks unauthenticated group listing", async function () {
    const db = testEnv.unauthenticatedContext().firestore();
    await assertFails(getDocs(collection(db, "groups")));
  });

  it("blocks authenticated users from reading groups they do not belong to", async function () {
    const db = testEnv.authenticatedContext("user-one").firestore();
    await assertFails(getDoc(doc(db, "groups/test-group")));
  });

  it("blocks authenticated users from creating groups directly", async function () {
    const db = testEnv.authenticatedContext("user-one").firestore();
    await assertFails(setDoc(doc(db, "groups/test-group"), {
      name: "Unauthorized group"
    }));
  });

  it("allows a user to create a group with themselves as its first admin in one batch", async function () {
    const uid = "creator-user";
    const db = testEnv.authenticatedContext(uid).firestore();
    const groupRef = doc(collection(db, "groups"));
    const memberRef = doc(db, "groups", groupRef.id, "members", uid);
    const summaryRef = doc(db, "users", uid, "groups", groupRef.id);

    const batch = writeBatch(db);

    batch.set(groupRef, {
      name: "VB Test Group",
      createdBy: uid,
      visibility: "public",
      createdAt: serverTimestamp()
    });

    batch.set(memberRef, {
      uid,
      role: "admin",
      joinedAt: serverTimestamp()
    });

    batch.set(summaryRef, {
      groupId: groupRef.id,
      name: "VB Test Group",
      visibility: "public"
    });

    await assertSucceeds(batch.commit());
  });

  it("blocks group creation when the initial admin membership is missing", async function () {
    const uid = "incomplete-creator";
    const db = testEnv.authenticatedContext(uid).firestore();
    const groupRef = doc(collection(db, "groups"));
    const summaryRef = doc(db, "users", uid, "groups", groupRef.id);

    const batch = writeBatch(db);

    batch.set(groupRef, {
      name: "Incomplete Group",
      createdBy: uid,
      visibility: "public",
      createdAt: serverTimestamp()
    });

    batch.set(summaryRef, {
      groupId: groupRef.id,
      name: "Incomplete Group",
      visibility: "public"
    });

    await assertFails(batch.commit());
  });

  it("allows a user to change their own group-add privacy setting", async function () {
    const db = testEnv.authenticatedContext("target-user").firestore();
    await assertSucceeds(setDoc(doc(db, "users/target-user/settings/privacy"), {
      allowGroupAdds: true
    }));
  });

  it("allows a user to disable group additions on their own account", async function () {
    const db = testEnv.authenticatedContext("target-user").firestore();
    await assertSucceeds(setDoc(doc(db, "users/target-user/settings/privacy"), {
      allowGroupAdds: false
    }));
  });

  it("blocks a user from changing another user's group-add privacy setting", async function () {
    const db = testEnv.authenticatedContext("group-admin").firestore();
    await assertFails(setDoc(doc(db, "users/target-user/settings/privacy"), {
      allowGroupAdds: true
    }));
  });

  it("blocks invalid privacy setting values", async function () {
    const db = testEnv.authenticatedContext("target-user").firestore();
    await assertFails(setDoc(doc(db, "users/target-user/settings/privacy"), {
      allowGroupAdds: "yes"
    }));
  });

  it("blocks users from adding extra fields to privacy settings", async function () {
    const db = testEnv.authenticatedContext("target-user").firestore();
    await assertFails(setDoc(doc(db, "users/target-user/settings/privacy"), {
      allowGroupAdds: true,
      isAdmin: true
    }));
  });

  it("blocks a client from directly adding another user", async function () {
    const db = testEnv.authenticatedContext("group-admin").firestore();
    await assertFails(setDoc(doc(db, "groups/test-group/members/target-user"), {
      uid: "target-user",
      role: "member"
    }));
  });

  it("blocks a client from deleting a group membership", async function () {
    const db = testEnv.authenticatedContext("group-admin").firestore();
    await assertFails(deleteDoc(doc(db, "groups/test-group/members/existing-user")));
  });

  it("blocks a client from creating another user's group summary", async function () {
    const db = testEnv.authenticatedContext("group-admin").firestore();
    await assertFails(setDoc(doc(db, "users/target-user/groups/test-group"), {
      groupId: "test-group",
      name: "Test Group",
      visibility: "public"
    }));
  });

  it("blocks a client from creating an invitation document", async function () {
    const db = testEnv.authenticatedContext("group-admin").firestore();
    await assertFails(setDoc(doc(db, "groupInvites/ABCDEF0123456789"), {
      groupId: "test-group",
      groupName: "Test Group",
      visibility: "public",
      createdBy: "group-admin",
      active: true
    }));
  });
});
