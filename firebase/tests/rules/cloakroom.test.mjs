// Security rules for cloakroom cards (covered by the org catch-all). Run with `npm run test:rules`.
import { after, before, beforeEach, describe, test } from "node:test";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { assertFails, assertSucceeds, initializeTestEnvironment } from "@firebase/rules-unit-testing";
import { doc, getDoc, setDoc } from "firebase/firestore";

const here = (p) => fileURLToPath(new URL(p, import.meta.url));
const ORG = "o1";
const path = (p) => `orgs/${ORG}/${p}`;
const CARD = path("cloakroomCards/Groove__37");

let env;

const staff = (uid) =>
  env.authenticatedContext(uid, {
    email: `${uid}@team.example`,
    email_verified: true,
    firebase: { sign_in_provider: "google.com" },
  });

const card = () => ({
  venueName: "Groove",
  number: 37,
  activeUid: "04A31F22",
  formerCardsJson: "[]",
  createdAt: Date.now(),
  cardLastModified: Date.now(),
  lostAt: 0,
  lostComment: "",
  lossLastModified: Date.now(),
});

async function seed(fn) {
  await env.withSecurityRulesDisabled(async (ctx) => fn(ctx.firestore()));
}

before(async () => {
  env = await initializeTestEnvironment({
    projectId: "demo-noctulist-cloakroom",
    firestore: { rules: readFileSync(here("../firestore.rules"), "utf8"), host: "127.0.0.1", port: 8080 },
  });
});
after(async () => {
  await env?.cleanup();
});
beforeEach(async () => {
  await env.clearFirestore();
  await seed(async (db) => {
    await setDoc(doc(db, path("metadata/config")), { createdAt: Date.now() });
    await setDoc(doc(db, path("members/staff1")), { role: "member", email: "staff1@team.example" });
  });
});

describe("cloakroomCards", () => {
  test("memberReadsAndWritesCloakroomCard", async () => {
    const db = staff("staff1").firestore();
    await assertSucceeds(setDoc(doc(db, CARD), card()));
    await assertSucceeds(getDoc(doc(db, CARD)));
  });
  test("outsiderIsDenied", async () => {
    await seed((db) => setDoc(doc(db, CARD), card()));
    const db = staff("outsider").firestore();
    await assertFails(setDoc(doc(db, CARD), card()));
    await assertFails(getDoc(doc(db, CARD)));
  });
});
