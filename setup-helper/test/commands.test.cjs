const test = require("node:test");
const assert = require("node:assert");
const { run, buildAuth, guardStdout } = require("../noctulist-gcp.cjs");

const P = "my-proj-123";
function make(handler) {
  const calls = [];
  const deps = {
    token: async () => "tok",
    sleep: async () => {},
    request: async (method, url, body, headers) => {
      calls.push({ method, url, body, headers });
      return handler({ method, url, body, headers }, calls);
    },
  };
  return { deps, calls };
}
const ok = (body) => ({ status: 200, body });

test("everyCallExceptServiceUsageSetsUserProject", async () => {
  const h = (r) => {
    if (r.url.includes("getIamPolicy")) return ok({ etag: "e", bindings: [] });
    if (r.url.includes("setIamPolicy")) return ok({});
    if (r.url.includes("billingAccounts")) return ok({ billingAccounts: [] });
    if (r.url.includes("billingInfo")) return ok({ billingEnabled: false });
    if (r.url.includes("batchEnable")) return ok({ name: "operations/x", done: true });
    return ok({ projectNumber: "42" });
  };
  for (const argv of [
    ["lib", "billing-status", "--project", P],
    ["lib", "ensure-role", "--project", P, "--member", "user:a@b.c", "--role", "roles/editor"],
    ["lib", "project-number", "--project", P],
  ]) {
    const { deps, calls } = make(h);
    await run(argv, deps);
    assert.ok(calls.length > 0);
    for (const c of calls) assert.strictEqual(c.headers["x-goog-user-project"], P);
  }
  const { deps, calls } = make(h);
  await run(["lib", "enable-apis", "--project", P, "--apis", "a.googleapis.com"], deps);
  for (const c of calls) assert.strictEqual(c.headers["x-goog-user-project"], undefined);
});

test("ensureRoleAddsMissingBindingOnce", async () => {
  let policy = { etag: "E1", bindings: [{ role: "roles/editor", members: ["user:z@z.z"] }] };
  const { deps, calls } = make((r) => {
    if (r.url.endsWith(":getIamPolicy")) return ok(policy);
    policy = r.body.policy;
    return ok(policy);
  });
  const argv = ["lib", "ensure-role", "--project", P, "--member", "user:a@b.c", "--role", "roles/run.invoker"];
  const out = JSON.parse(await run(argv, deps));
  assert.deepStrictEqual(out, { ok: true, data: { changed: true } });
  const sets = calls.filter((c) => c.url.endsWith(":setIamPolicy"));
  assert.strictEqual(sets.length, 1);
  assert.strictEqual(sets[0].body.policy.etag, "E1");
  assert.ok(sets[0].body.policy.bindings.some((b) => b.role === "roles/run.invoker" && b.members.includes("user:a@b.c")));
  calls.length = 0;
  const out2 = JSON.parse(await run(argv, deps));
  assert.deepStrictEqual(out2, { ok: true, data: { changed: false } });
  assert.strictEqual(calls.filter((c) => c.url.endsWith(":setIamPolicy")).length, 0);
});

test("ensureRoleRetriesOnEtagConflict", async () => {
  let sets = 0;
  const { deps } = make((r) => {
    if (r.url.endsWith(":getIamPolicy")) return ok({ etag: "e", bindings: [] });
    sets++;
    return sets === 1 ? { status: 409, body: { error: { code: 409, status: "ABORTED", message: "x" } } } : ok({});
  });
  const out = JSON.parse(await run(["lib", "ensure-role", "--project", P, "--member", "user:a@b.c", "--role", "roles/editor"], deps));
  assert.deepStrictEqual(out, { ok: true, data: { changed: true } });
  assert.strictEqual(sets, 2);
});

test("enableApisPollsUntilDone", async () => {
  let polls = 0;
  const { deps } = make((r) => {
    if (r.method === "POST") return ok({ name: "operations/abc", done: false });
    polls++;
    return ok({ name: "operations/abc", done: polls >= 3 });
  });
  const out = JSON.parse(await run(["lib", "enable-apis", "--project", P, "--apis", "a.googleapis.com,b.googleapis.com"], deps));
  assert.deepStrictEqual(out, { ok: true, data: { enabled: ["a.googleapis.com", "b.googleapis.com"] } });
  assert.strictEqual(polls, 3);
});

test("errorsAreOneJsonLine", async () => {
  const { deps } = make(() => ({
    status: 403,
    body: { error: { code: 403, status: "PERMISSION_DENIED", message: "nope",
      details: [{ reason: "SERVICE_DISABLED", metadata: { service: "cloudbilling.googleapis.com" } }] } },
  }));
  const line = await run(["lib", "billing-status", "--project", P], deps);
  assert.ok(!line.includes("\n"));
  const out = JSON.parse(line);
  assert.strictEqual(out.ok, false);
  assert.deepStrictEqual(out.error, { status: 403, reason: "SERVICE_DISABLED", message: "nope", service: "cloudbilling.googleapis.com" });
});

test("invalidArgumentsAndUnknownCommand", async () => {
  const { deps } = make(() => ok({}));
  let out = JSON.parse(await run(["lib", "project-number", "--project", "BAD"], deps));
  assert.strictEqual(out.error.reason, "INVALID_ARGUMENT");
  assert.strictEqual(out.error.status, 0);
  out = JSON.parse(await run(["lib", "nope", "--project", P], deps));
  assert.strictEqual(out.error.reason, "UNKNOWN_COMMAND");
});

test("functionsStatusFiltersCodebase", async () => {
  const { deps } = make(() => ok({ functions: [
    { name: `projects/${P}/locations/europe-west1/functions/sendMail`, state: "FAILED",
      labels: { "firebase-functions-codebase": "noctulist" }, stateMessages: [{ message: "boom" }] },
    { name: `projects/${P}/locations/us-central1/functions/other`, state: "ACTIVE", labels: {} },
  ] }));
  const out = JSON.parse(await run(["lib", "functions-status", "--project", P, "--codebase", "noctulist"], deps));
  assert.deepStrictEqual(out.data.functions, [{ name: "sendMail", region: "europe-west1", state: "FAILED", messages: ["boom"] }]);
});

test("ensureMailSaCreatesAccountWithoutKeyAndGrantsTokenCreator", async () => {
  const email = `noctulist-mail@${P}.iam.gserviceaccount.com`;
  const { deps, calls } = make((r) => {
    if (r.url.includes("cloudresourcemanager")) return ok({ projectNumber: "777" });
    if (r.url.includes("batchEnable")) return ok({ name: "operations/o", done: true });
    if (r.url.endsWith(":getIamPolicy")) return ok({ etag: "e", bindings: [] });
    if (r.url.endsWith(":setIamPolicy")) return ok({});
    if (r.method === "GET") return { status: 404, body: { error: { code: 404, status: "NOT_FOUND", message: "no" } } };
    return ok({ email, oauth2ClientId: "client-1" });
  });
  const out = JSON.parse(await run(["lib", "ensure-mail-sa", "--project", P], deps));
  assert.deepStrictEqual(out, { ok: true, data: { email, clientId: "client-1" } });
  assert.ok(!calls.some((c) => c.url.includes("/keys")));
  const sets = calls.filter((c) => c.url.endsWith(":setIamPolicy"));
  assert.strictEqual(sets.length, 1);
  assert.ok(sets[0].url.includes(`/serviceAccounts/${email}:setIamPolicy`));
  assert.deepStrictEqual(sets[0].body.policy.bindings, [{ role: "roles/iam.serviceAccountTokenCreator", members: ["serviceAccount:777-compute@developer.gserviceaccount.com"] }]);
});

test("policyVersion3ConditionalBindingSurvives", async () => {
  const cond = { role: "roles/editor", members: ["user:z@z.z"], condition: { title: "t", expression: "true" } };
  let written, asked;
  const { deps } = make((r) => {
    if (r.url.endsWith(":getIamPolicy")) { asked = r.body; return ok({ etag: "e", version: 1, bindings: [cond] }); }
    written = r.body.policy; return ok({});
  });
  await run(["lib", "ensure-role", "--project", P, "--member", "user:a@b.c", "--role", "roles/editor"], deps);
  assert.deepStrictEqual(asked, { options: { requestedPolicyVersion: 3 } });
  assert.strictEqual(written.version, 3);
  assert.deepStrictEqual(written.bindings[0], cond);
  assert.strictEqual(written.bindings.length, 2);
});

test("notLoggedInMapping", async () => {
  const noAcct = buildAuth({ auth: { getGlobalDefaultAccount: () => undefined }, requireAuth: async () => {}, apiv2: {} });
  const revoked = buildAuth({
    auth: { getGlobalDefaultAccount: () => ({ user: { email: "a@b.c" }, tokens: {} }) },
    requireAuth: async () => { throw new Error("invalid_grant"); }, apiv2: {},
  });
  for (const a of [noAcct, revoked]) {
    const out = JSON.parse(await run(["lib", "project-number", "--project", P], { ...make(() => ok({})).deps, token: a.token }));
    assert.strictEqual(out.error.status, 401);
    assert.strictEqual(out.error.reason, "NOT_LOGGED_IN");
  }
});

test("networkFailureWhileGettingTheTokenIsNotASignInProblem", async () => {
  const failures = [
    Object.assign(new Error("getaddrinfo ENOTFOUND oauth2.googleapis.com"), { code: "ENOTFOUND" }),
    new Error("request failed: socket hang up"),
    new TypeError("fetch failed"),
    Object.assign(new Error("boom"), { code: "ETIMEDOUT" }),
  ];
  for (const err of failures) {
    const a = buildAuth({
      auth: { getGlobalDefaultAccount: () => ({ user: { email: "a@b.c" }, tokens: {} }) },
      requireAuth: async () => { throw err; }, apiv2: {},
    });
    const out = JSON.parse(await run(["lib", "project-number", "--project", P], { ...make(() => ok({})).deps, token: a.token }));
    assert.strictEqual(out.error.status, 0);
    assert.strictEqual(out.error.reason, "NETWORK");
  }
});

test("buildAuthPassesAccountToRequireAuth", async () => {
  let seen;
  const a = buildAuth({
    auth: { getGlobalDefaultAccount: () => ({ user: { email: "a@b.c" }, tokens: { refresh_token: "r" } }) },
    requireAuth: async (o) => { seen = o; },
    apiv2: { getAccessToken: async () => "tok" },
  });
  assert.strictEqual(await a.token(), "tok");
  assert.deepStrictEqual(seen, { user: { email: "a@b.c" }, tokens: { refresh_token: "r" } });
  assert.strictEqual(await a.email(), "a@b.c");
});

test("checkAuthReturnsEmail", async () => {
  const { deps } = make(() => ok({}));
  deps.email = async () => "a@b.c";
  assert.deepStrictEqual(JSON.parse(await run(["lib", "check-auth"], deps)), { ok: true, data: { email: "a@b.c" } });
});

test("guardStdoutRoutesConsoleToStderr", () => {
  const saved = { log: console.log, info: console.info, debug: console.debug, warn: console.warn };
  const ow = process.stdout.write, oe = process.stderr.write;
  const out = [], err = [];
  process.stdout.write = (x) => { out.push(String(x)); return true; };
  process.stderr.write = (x) => { err.push(String(x)); return true; };
  let writer;
  try {
    writer = guardStdout();
    console.log("noise");
    console.warn("warn");
  } finally {
    process.stdout.write = ow; process.stderr.write = oe;
    Object.assign(console, saved);
  }
  assert.deepStrictEqual(out, []);
  assert.strictEqual(err.length, 2);
  assert.strictEqual(typeof writer, "function");
});

test("batchEnableWithoutOperationFails", async () => {
  const { deps } = make(() => ok({}));
  const out = JSON.parse(await run(["lib", "enable-apis", "--project", P, "--apis", "a.googleapis.com"], deps));
  assert.strictEqual(out.ok, false);
});

test("serviceAccountCreate409RereadsAccount", async () => {
  const email = `noctulist-mail@${P}.iam.gserviceaccount.com`;
  let gets = 0;
  const { deps } = make((r) => {
    if (r.url.includes("cloudresourcemanager")) return ok({ projectNumber: "7" });
    if (r.url.includes("batchEnable")) return ok({ name: "o", done: true });
    if (r.url.endsWith(":getIamPolicy")) return ok({ etag: "e" });
    if (r.url.endsWith(":setIamPolicy")) return ok({});
    if (r.method === "GET") return ++gets === 1 ? { status: 404, body: { error: { code: 404, status: "NOT_FOUND", message: "n" } } } : ok({ oauth2ClientId: "cid" });
    return { status: 409, body: { error: { code: 409, status: "ALREADY_EXISTS", message: "x" } } };
  });
  const out = JSON.parse(await run(["lib", "ensure-mail-sa", "--project", P], deps));
  assert.deepStrictEqual(out.data, { email, clientId: "cid" });
});

test("scrubHidesRefreshTokensAndJwts", async () => {
  const leak = "bad refresh 1//0gAbC-d_e.f id eyJhbGciOi.eyJzdWIiOi.c2lnbmF0dXJl access ya29.a0Xyz end";
  const a = buildAuth({
    auth: { getGlobalDefaultAccount: () => ({ user: { email: "a@b.c" }, tokens: {} }) },
    requireAuth: async () => { throw new Error(leak); }, apiv2: {},
  });
  const out = await run(["lib", "project-number", "--project", P], { ...make(() => ok({})).deps, token: a.token });
  assert.ok(!out.includes("1//"), out);
  assert.ok(!out.includes("eyJ"), out);
  assert.ok(!out.includes("ya29."), out);
  assert.ok(out.includes("bad refresh"), out);
  const internal = await run(["lib", "check-auth"], { ...make(() => ok({})).deps, token: async () => { throw new Error(leak); } });
  assert.ok(!internal.includes("1//") && !internal.includes("eyJ") && !internal.includes("ya29."), internal);
});

test("getMailSaReadsWithoutWriting", async () => {
  const email = `noctulist-mail@${P}.iam.gserviceaccount.com`;
  const found = make(() => ok({ email, oauth2ClientId: "cid" }));
  const out = JSON.parse(await run(["lib", "get-mail-sa", "--project", P], found.deps));
  assert.deepStrictEqual(out, { ok: true, data: { email, clientId: "cid" } });
  assert.ok(found.calls.every((c) => c.method === "GET"));
  assert.strictEqual(found.calls.length, 1);
  const missing = make(() => ({ status: 404, body: { error: { code: 404, status: "NOT_FOUND", message: "n" } } }));
  const none = JSON.parse(await run(["lib", "get-mail-sa", "--project", P], missing.deps));
  assert.deepStrictEqual(none, { ok: true, data: null });
  assert.ok(missing.calls.every((c) => c.method === "GET"));
  const refused = make(() => ({ status: 403, body: { error: { code: 403, status: "PERMISSION_DENIED", message: "no" } } }));
  assert.strictEqual(JSON.parse(await run(["lib", "get-mail-sa", "--project", P], refused.deps)).ok, false);
});

const ORIGINS = "https://my-proj-123.web.app,https://my-proj-123.firebaseapp.com";
const OWN_ENTRY = {
  origin: ["https://my-proj-123.web.app", "https://my-proj-123.firebaseapp.com"],
  method: ["GET", "HEAD"],
  responseHeader: ["Content-Type", "Content-Disposition", "Content-Length"],
  maxAgeSeconds: 3600,
};

test("setBucketCorsKeepsForeignEntryAndAddsOwn", async () => {
  const foreign = { origin: ["https://other.example"], method: ["GET"] };
  const { deps, calls } = make((r) => (r.method === "GET" ? ok({ cors: [foreign] }) : ok({})));
  const out = JSON.parse(await run(["lib", "set-bucket-cors", "--project", P, "--bucket", "my-proj-123.appspot.com", "--origins", ORIGINS], deps));
  assert.deepStrictEqual(out, { ok: true, data: { changed: true } });
  const patch = calls.find((c) => c.method === "PATCH");
  assert.strictEqual(patch.url, "https://storage.googleapis.com/storage/v1/b/my-proj-123.appspot.com?fields=cors");
  assert.deepStrictEqual(patch.body, { cors: [foreign, OWN_ENTRY] });
});

test("setBucketCorsReplacesItsOwnEntry", async () => {
  const stale = { origin: ["https://my-proj-123.firebaseapp.com", "https://my-proj-123.web.app"], method: ["GET"], maxAgeSeconds: 1 };
  const { deps, calls } = make((r) => (r.method === "GET" ? ok({ cors: [stale] }) : ok({})));
  await run(["lib", "set-bucket-cors", "--project", P, "--bucket", "b-1", "--origins", ORIGINS], deps);
  assert.deepStrictEqual(calls.find((c) => c.method === "PATCH").body, { cors: [OWN_ENTRY] });
});

test("setBucketCorsWorksOnBucketWithoutCors", async () => {
  const { deps, calls } = make((r) => (r.method === "GET" ? ok({}) : ok({})));
  const out = JSON.parse(await run(["lib", "set-bucket-cors", "--project", P, "--bucket", "b-1", "--origins", ORIGINS], deps));
  assert.strictEqual(out.ok, true);
  assert.deepStrictEqual(calls.find((c) => c.method === "PATCH").body, { cors: [OWN_ENTRY] });
});

test("setBucketCorsRejectsBadInput", async () => {
  for (const [bucket, origins] of [
    ["b-1", "http://my-proj-123.web.app"],
    ["b-1", "https://my-proj-123.web.app/path"],
    ["b-1", ""],
    ["a/b", ORIGINS],
    ["", ORIGINS],
  ]) {
    const { deps, calls } = make(() => ok({}));
    const out = JSON.parse(await run(["lib", "set-bucket-cors", "--project", P, "--bucket", bucket, "--origins", origins], deps));
    assert.strictEqual(out.ok, false);
    assert.strictEqual(out.error.reason, "INVALID_ARGUMENT");
    assert.strictEqual(calls.length, 0);
  }
});

// Firestore REST document holding the addresses that may create an organization (rules 30).
const OWNERS_URL = `https://firestore.googleapis.com/v1/projects/${P}/databases/(default)/documents/projectConfig/owners`;
const ownersDoc = (emails) => ({ fields: { emails: { arrayValue: { values: emails.map((e) => ({ stringValue: e })) } } } });

test("setProjectOwnersAddsLowerCasedAddressesToTheList", async () => {
  const { deps, calls } = make((r) => (r.method === "GET" ? ok(ownersDoc(["old@x.ch"])) : ok({})));
  const out = JSON.parse(await run(["lib", "set-project-owners", "--project", P, "--emails", "New@Team.Example,old@x.ch"], deps));
  assert.deepStrictEqual(out, { ok: true, data: { changed: true, emails: ["old@x.ch", "new@team.example"] } });
  assert.strictEqual(calls[0].url, OWNERS_URL);
  const patch = calls.find((c) => c.method === "PATCH");
  assert.strictEqual(patch.url, `${OWNERS_URL}?updateMask.fieldPaths=emails`);
  assert.deepStrictEqual(patch.body, ownersDoc(["old@x.ch", "new@team.example"]));
  assert.strictEqual(patch.headers["x-goog-user-project"], P);
});

test("setProjectOwnersCreatesTheMissingDocument", async () => {
  const { deps, calls } = make((r) => (r.method === "GET" ? { status: 404, body: { error: { code: 404, status: "NOT_FOUND" } } } : ok({})));
  const out = JSON.parse(await run(["lib", "set-project-owners", "--project", P, "--emails", "a@b.ch"], deps));
  assert.deepStrictEqual(out, { ok: true, data: { changed: true, emails: ["a@b.ch"] } });
  assert.deepStrictEqual(calls.find((c) => c.method === "PATCH").body, ownersDoc(["a@b.ch"]));
});

test("setProjectOwnersWritesNothingWhenAlreadyListed", async () => {
  const { deps, calls } = make(() => ok(ownersDoc(["a@b.ch"])));
  const out = JSON.parse(await run(["lib", "set-project-owners", "--project", P, "--emails", "A@B.ch"], deps));
  assert.deepStrictEqual(out, { ok: true, data: { changed: false, emails: ["a@b.ch"] } });
  assert.ok(calls.every((c) => c.method === "GET"));
});

test("setProjectOwnersReportsARefusedRead", async () => {
  const { deps, calls } = make(() => ({ status: 403, body: { error: { code: 403, status: "PERMISSION_DENIED", message: "denied" } } }));
  const out = JSON.parse(await run(["lib", "set-project-owners", "--project", P, "--emails", "a@b.ch"], deps));
  assert.strictEqual(out.ok, false);
  assert.strictEqual(out.error.status, 403);
  assert.ok(calls.every((c) => c.method === "GET"));
});

test("setProjectOwnersRejectsBadInput", async () => {
  for (const emails of ["", "not-an-email", "a@b.ch;rm", "a b@c.ch", "a@b", "a@b.ch,\"x\"@y.ch"]) {
    const { deps, calls } = make(() => ok({}));
    const out = JSON.parse(await run(["lib", "set-project-owners", "--project", P, "--emails", emails], deps));
    assert.strictEqual(out.ok, false, emails);
    assert.strictEqual(out.error.reason, "INVALID_ARGUMENT", emails);
    assert.strictEqual(calls.length, 0, emails);
  }
});
