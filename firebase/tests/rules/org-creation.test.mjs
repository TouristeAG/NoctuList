// Who may create the first admin of a brand-new organization: an admin of another organization of
// the project (named in sourceOrgId), or a verified address listed in projectConfig/owners, which
// only the project owner writes (setup helper or console). Run with `npm run test:rules`.
import { after, before, beforeEach, describe, test } from "node:test";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { assertFails, assertSucceeds, initializeTestEnvironment } from "@firebase/rules-unit-testing";
import { doc, getDoc, setDoc } from "firebase/firestore";

const here = (p) => fileURLToPath(new URL(p, import.meta.url));
const OWNERS = "projectConfig/owners";

let env;

const google = (uid, { email = `${uid}@team.example`, verified = true } = {}) =>
  env.authenticatedContext(uid, {
    email,
    email_verified: verified,
    firebase: { sign_in_provider: "google.com" },
  });

async function seed(fn) {
  await env.withSecurityRulesDisabled(async (ctx) => fn(ctx.firestore()));
}

const firstAdmin = (uid, extra = {}) => ({ role: "admin", email: `${uid}@team.example`, ...extra });

before(async () => {
  env = await initializeTestEnvironment({
    projectId: "demo-noctulist-org-creation",
    firestore: { rules: readFileSync(here("../firestore.rules"), "utf8"), host: "127.0.0.1", port: 8080 },
  });
});
after(async () => {
  await env?.cleanup();
});
beforeEach(async () => {
  await env.clearFirestore();
  await seed(async (db) => {
    await setDoc(doc(db, "orgs/A/metadata/config"), { createdAt: Date.now() });
    await setDoc(doc(db, "orgs/A/members/adminA"), { role: "admin", email: "adminA@team.example" });
    await setDoc(doc(db, "orgs/A/members/memberA"), { role: "member", email: "memberA@team.example" });
  });
});

describe("creating an organization", () => {
  test("unknownGoogleAccountCannotCreateOrganization", async () => {
    const db = google("stranger").firestore();
    await assertFails(setDoc(doc(db, "orgs/fresh/members/stranger"), firstAdmin("stranger")));
  });

  test("listedOwnerCreatesOrganization", async () => {
    await seed((db) => setDoc(doc(db, OWNERS), { emails: ["owner@team.example"] }));
    const db = google("owner").firestore();
    await assertSucceeds(setDoc(doc(db, "orgs/fresh/members/owner"), firstAdmin("owner")));
  });

  test("listedOwnerMatchesWhateverTheCase", async () => {
    await seed((db) => setDoc(doc(db, OWNERS), { emails: ["owner@team.example"] }));
    const db = google("owner", { email: "Owner@Team.Example" }).firestore();
    await assertSucceeds(setDoc(doc(db, "orgs/fresh/members/owner"), firstAdmin("owner")));
  });

  test("listedOwnerWithUnverifiedAddressCannotCreate", async () => {
    await seed((db) => setDoc(doc(db, OWNERS), { emails: ["owner@team.example"] }));
    const db = google("owner", { verified: false }).firestore();
    await assertFails(setDoc(doc(db, "orgs/fresh/members/owner"), firstAdmin("owner")));
  });

  test("ownersDocumentNotListingTheAddressRefuses", async () => {
    await seed((db) => setDoc(doc(db, OWNERS), { emails: ["someone@team.example"] }));
    const db = google("stranger").firestore();
    await assertFails(setDoc(doc(db, "orgs/fresh/members/stranger"), firstAdmin("stranger")));
  });

  test("adminOfAnotherOrganizationCreatesOrganization", async () => {
    const db = google("adminA").firestore();
    await assertSucceeds(setDoc(doc(db, "orgs/fresh/members/adminA"), firstAdmin("adminA", { sourceOrgId: "A" })));
  });

  test("memberOfAnotherOrganizationCannotCreate", async () => {
    const db = google("memberA").firestore();
    await assertFails(setDoc(doc(db, "orgs/fresh/members/memberA"), firstAdmin("memberA", { sourceOrgId: "A" })));
  });

  test("sourceOrganizationMustNotBeTheNewOne", async () => {
    await seed((db) => setDoc(doc(db, "orgs/fresh/members/adminF"), { role: "admin", email: "adminF@team.example" }));
    const db = google("other").firestore();
    await assertFails(setDoc(doc(db, "orgs/fresh/members/other"), firstAdmin("other", { sourceOrgId: "fresh" })));
  });

  test("sourceOrganizationThatIsNotTextRefuses", async () => {
    const db = google("adminA").firestore();
    await assertFails(setDoc(doc(db, "orgs/fresh/members/adminA"), firstAdmin("adminA", { sourceOrgId: 42 })));
  });

  test("organizationWithConfigCannotGetANewAdminEvenFromAnOwner", async () => {
    await seed((db) => setDoc(doc(db, OWNERS), { emails: ["owner@team.example"] }));
    const db = google("owner").firestore();
    await assertFails(setDoc(doc(db, "orgs/A/members/owner"), firstAdmin("owner")));
  });

  test("clientsCannotReadOrWriteTheOwnersList", async () => {
    await seed((db) => setDoc(doc(db, OWNERS), { emails: ["owner@team.example"] }));
    const owner = google("owner").firestore();
    const admin = google("adminA").firestore();
    await assertFails(getDoc(doc(owner, OWNERS)));
    await assertFails(getDoc(doc(admin, OWNERS)));
    await assertFails(setDoc(doc(admin, OWNERS), { emails: ["adminA@team.example"] }));
    await assertFails(setDoc(doc(google("stranger").firestore(), "projectConfig/other"), { x: 1 }));
  });
});
