// Team sessions come from Google sign-in only. An anonymous, phone or custom-token session must not
// count as staff, even when its uid has a member document. Run with `npm run test:rules`.
import { after, before, beforeEach, describe, test } from "node:test";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { assertFails, assertSucceeds, initializeTestEnvironment } from "@firebase/rules-unit-testing";
import { doc, getDoc, setDoc } from "firebase/firestore";
import { getBytes, ref, uploadBytes } from "firebase/storage";

const here = (p) => fileURLToPath(new URL(p, import.meta.url));
const ORG = "o-providers";
const path = (p) => `orgs/${ORG}/${p}`;
const PHOTO = `orgs/${ORG}/profilePhotos/volunteers/v1.jpg`;
const jpeg = new Uint8Array([0xff, 0xd8, 0xff, 0xd9]);

let env;

const session = (uid, provider) =>
  env.authenticatedContext(uid, {
    email: `${uid}@team.example`,
    email_verified: true,
    firebase: { sign_in_provider: provider },
  });

async function seed(fn) {
  await env.withSecurityRulesDisabled(async (ctx) => fn(ctx.firestore(), ctx.storage()));
}

before(async () => {
  env = await initializeTestEnvironment({
    // Storage rules read Firestore of the emulator project only.
    projectId: "demo-noctulist",
    firestore: { rules: readFileSync(here("../firestore.rules"), "utf8"), host: "127.0.0.1", port: 8080 },
    storage: { rules: readFileSync(here("../storage.rules"), "utf8"), host: "127.0.0.1", port: 9199 },
  });
});
after(async () => {
  await env?.cleanup();
});
beforeEach(async () => {
  await env.clearFirestore();
  await env.clearStorage();
  await seed(async (db, storage) => {
    await setDoc(doc(db, path("metadata/config")), { createdAt: Date.now() });
    await setDoc(doc(db, path("guests/g1")), { name: "Luca" });
    await setDoc(doc(db, "projectConfig/owners"), { emails: ["staff1@team.example"] });
    await setDoc(doc(db, path("members/staff1")), { role: "admin", email: "staff1@team.example" });
    await uploadBytes(ref(storage, PHOTO), jpeg, { contentType: "image/jpeg" });
  });
});

describe("sign-in provider", () => {
  test("googleMemberReadsGuestsAndPhotos", async () => {
    const ctx = session("staff1", "google.com");
    await assertSucceeds(getDoc(doc(ctx.firestore(), path("guests/g1"))));
    await assertSucceeds(getBytes(ref(ctx.storage(), PHOTO)));
  });

  for (const provider of ["anonymous", "phone", "custom"]) {
    test(`${provider}SessionWithMemberDocCannotRead`, async () => {
      const ctx = session("staff1", provider);
      await assertFails(getDoc(doc(ctx.firestore(), path("guests/g1"))));
      await assertFails(getBytes(ref(ctx.storage(), PHOTO)));
    });

    test(`${provider}SessionCannotCreateAnOrganization`, async () => {
      const db = session("staff1", provider).firestore();
      await assertFails(setDoc(doc(db, "orgs/fresh/members/staff1"), { role: "admin", email: "staff1@team.example" }));
    });
  }

  test("sessionWithoutProviderCannotRead", async () => {
    const db = env.authenticatedContext("staff1", { email: "staff1@team.example", email_verified: true }).firestore();
    await assertFails(getDoc(doc(db, path("guests/g1"))));
  });
});
