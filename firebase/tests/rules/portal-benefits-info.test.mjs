// Security rules for the volunteer benefits text (portalInfo/benefits) — run with `npm run test:rules`.
import { after, before, beforeEach, describe, test } from "node:test";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { assertFails, assertSucceeds, initializeTestEnvironment } from "@firebase/rules-unit-testing";
import { collection, deleteDoc, doc, getDoc, getDocs, setDoc } from "firebase/firestore";

const here = (p) => fileURLToPath(new URL(p, import.meta.url));
const ORG = "org-a";
const path = (p) => `orgs/${ORG}/${p}`;
const BENEFITS = path("portalInfo/benefits");
const [HOST, PORT] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8080").split(":");

let env;

const portal = (uid = "vol1") =>
  env.authenticatedContext(uid, {
    email: `${uid}@mail.example`,
    email_verified: true,
    firebase: { sign_in_provider: "password" },
  });
const google = (uid, email = `${uid}@asso.example`) =>
  env.authenticatedContext(uid, {
    email,
    email_verified: true,
    firebase: { sign_in_provider: "google.com" },
  });
const staff = (uid = "staff1") =>
  env.authenticatedContext(uid, {
    email: `${uid}@asso.example`,
    email_verified: true,
    firebase: { sign_in_provider: "google.com" },
  });

async function seed(fn) {
  await env.withSecurityRulesDisabled(async (ctx) => fn(ctx.firestore()));
}
const setSetting = (key, value) =>
  seed((db) => setDoc(doc(db, path(`institutionSettings/${key}`)), { value, lastModified: Date.now() }));

before(async () => {
  env = await initializeTestEnvironment({
    projectId: "demo-noctulist",
    firestore: { rules: readFileSync(here("../firestore.rules"), "utf8"), host: HOST, port: Number(PORT) },
  });
});
after(async () => {
  await env?.cleanup();
});
beforeEach(async () => {
  await env.clearFirestore();
  await seed(async (db) => {
    await setDoc(doc(db, path("metadata/config")), { createdAt: Date.now() });
    await setDoc(doc(db, path("members/staff1")), { role: "member", email: "staff1@asso.example" });
    await setDoc(doc(db, path("volunteerPortal/vol1")), { firstName: "Léa" });
    await setDoc(doc(db, path("portalGoogleAccounts/g1")), {
      volunteerUid: "vol1", email: "g1@asso.example", linkedBy: "LINK_CODE", linkedAt: Date.now(),
    });
    await setDoc(doc(db, BENEFITS), { json: "{\"v\":1,\"blocks\":[]}", updatedAt: Date.now() });
    await setDoc(doc(db, path("portalInfo/other")), { json: "{}" });
  });
  await setSetting("volunteer_portal_enabled", "true");
  await setSetting("volunteer_portal_google_enabled", "true");
  await setSetting("volunteer_portal_google_domains", "asso.example");
});

describe("portalInfo/benefits", () => {
  test("a volunteer with a portal page reads it", async () => {
    await assertSucceeds(getDoc(doc(portal("vol1").firestore(), BENEFITS)));
  });
  test("a linked Google session reads it", async () => {
    await assertSucceeds(getDoc(doc(google("g1").firestore(), BENEFITS)));
  });
  test("a portal account without a page cannot", async () => {
    await assertFails(getDoc(doc(portal("vol9").firestore(), BENEFITS)));
    await assertFails(getDoc(doc(google("g2").firestore(), BENEFITS)));
  });
  test("nobody reads it while the portal is off", async () => {
    await setSetting("volunteer_portal_enabled", "false");
    await assertFails(getDoc(doc(portal("vol1").firestore(), BENEFITS)));
  });
  test("other documents and listing stay closed", async () => {
    const db = portal("vol1").firestore();
    await assertFails(getDoc(doc(db, path("portalInfo/other"))));
    await assertFails(getDocs(collection(db, path("portalInfo"))));
    await assertFails(getDoc(doc(env.unauthenticatedContext().firestore(), BENEFITS)));
  });
  test("volunteers never write it, team members do", async () => {
    const db = portal("vol1").firestore();
    await assertFails(setDoc(doc(db, BENEFITS), { json: "{}", updatedAt: 1 }));
    await assertFails(deleteDoc(doc(db, BENEFITS)));
    await assertSucceeds(setDoc(doc(staff().firestore(), BENEFITS), { json: "{}", updatedAt: 1 }));
    await assertSucceeds(getDoc(doc(staff().firestore(), BENEFITS)));
  });
});
