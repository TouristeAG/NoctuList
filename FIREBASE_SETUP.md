# Firebase setup (opt-in)

Sheets remains the default backend. Firebase is additive: **one admin** configures the project,
then other devices **join** (QR / follow) without typing API keys.

In the app, open the **?** help on Firebase sync / migration: the **Firebase setup** page.

## Setup assistant (recommended, computer app)

The setup page has two tabs:

- **Automatic** (computer app only): step cards with a **Run** button. The app downloads Node.js
  and the Firebase tool for this computer only when you ask (about 100 MB, once, into
  `~/.noctulist/tools`), then signs in, picks or creates the project, creates the database,
  lists the project owners, publishes the rules, fetches the web settings, publishes the forms site, profile photo rules and
  the automatic processing functions. It retries by itself while Google finishes setting up
  (Eventarc), and saves the Gmail app password before deploying so Secret Manager is on in time.
  What only a person can do (Blaze plan, budget alert, Gmail app password, turning on sign-in
  methods, copying the Web client ID and secret) gets an **Open** button to the exact page.
- **Manual**: the same steps 0 to 12 with every command to copy. The sections below are the same
  instructions in more detail.

**Project owners.** Since rules version 30, the first admin of a new organization must be either an
admin of another organization of the project, or a Google address listed in the Firestore document
`projectConfig/owners`, field `emails` (array of lower-case strings). Clients can neither read nor
write that document: the assistant writes it with your Firebase CLI sign-in (step 4 lists the CLI
account and the Google account the app signs in with), or you create it by hand in the console.
Without it, **Create organization** on a brand-new project is refused.

The Gmail app password is never stored by NoctuList: it goes straight to Google Secret Manager.

## OAuth: two separate clients (by design)

| Purpose | Who owns it | What the app uses |
|--------|-------------|-------------------|
| **Gmail / Sheets email** | App developer | Desktop `gmail_oauth_client.json` — same on every institution |
| **Firebase Google Sign-In** | **Institution** | Firebase/Google Cloud **Web client ID + Client secret** |

Do **not** reuse the Gmail Desktop OAuth JSON for Firebase Sign-In.

## Choose a console

Pick **one** complete method. Values end up the same in NoctuList.

| Method | Best when… |
|--------|------------|
| **A — Firebase Console** (recommended) | You want clearer screens for Auth, Firestore, and web config |
| **B — Google Cloud Console** | You already live in `console.cloud.google.com` (e.g. Sheets) |

Both need a short visit to the **other** console once:

- Firebase path → Cloud Credentials for **Web client secret** + `localhost` redirects.
- Cloud path → Firebase for **Authentication → Google** and **Application ID (appId)**.

---

### Method A — Firebase Console (recommended)

1. Open [console.firebase.google.com](https://console.firebase.google.com) → Add project  
   (or **Use an existing Google Cloud project** if Sheets already uses one).
2. **Build → Firestore** → Create database (production, region near you / EU if required).
   Then **Data** → Start collection `projectConfig` → document `owners` → field `emails`, type
   **array**, one string per Google address that may create the first organization, in lower case.
3. **Firestore → Rules** → paste [`firebase/firestore.rules`](firebase/firestore.rules) → **Publish**.
4. **Authentication → Sign-in method → Google** → Enable. Note the **Web client ID**.
5. **Project settings → General → Your apps → Web** → add a Web app if needed → copy  
   `apiKey`, `appId`, `projectId` (or paste the whole snippet in NoctuList).
6. **Web client secret (Desktop + Android):** [Cloud Console → Credentials](https://console.cloud.google.com/apis/credentials)  
   → same **Web application** OAuth client → copy **Client secret**.  
   Add them under **Authorized redirect URIs** (French: *URI de redirection autorisées*) —
   **not** under *Authorized JavaScript origins* / *Origines JavaScript autorisées*
   (origins cannot include `/Callback`). Add all of:
   - `http://localhost:8889/Callback`
   - `http://localhost:8888/Callback`
   - `http://localhost:8765/Callback`
   - `http://localhost:9090/Callback`
7. **API key (Desktop):** same Credentials page → the Browser/API key from the Firebase web
   config. For NoctuList Desktop, set **Application restrictions = None** (HTTP-referrer
   restrictions cause `API key not valid` on Identity Toolkit). Optionally restrict by API to
   Identity Toolkit API + Token Service API only. Enable **Identity Toolkit API** in the library
   if prompted.
8. In NoctuList: Org ID + those values → Sign-In → join QR for other devices.  
   **Optional photos:** skip Storage to stay on Spark — see [Optional — profile photos](#optional--profile-photos-firebase-storage) below.

### Method B — Google Cloud Console

1. Open [console.cloud.google.com](https://console.cloud.google.com) → institution project (Sheets project if any).
2. Enable **Cloud Firestore API** → create Firestore database if needed, then add the
   `projectConfig/owners` document (see Method A, step 2).
3. **Firestore → Rules** → paste rules → Publish  
   (or Firebase → Firestore → Rules if Cloud has no editor).
4. [Firebase Console](https://console.firebase.google.com) → same project → **Authentication → Google** → Enable.
5. **APIs & Services → Credentials**:
   - API key
   - OAuth **Web application** client → **Client ID + Client secret**  
     (not the developer Gmail Desktop JSON)
   - Redirect URIs (Desktop + Android — `localhost`):
     - `http://localhost:8889/Callback`
     - `http://localhost:8888/Callback`
     - `http://localhost:8765/Callback`
     - `http://localhost:9090/Callback`
6. **Application ID:** Firebase → Project settings → Web app → `appId`  
   (or paste Firebase web config into NoctuList).
7. Same NoctuList steps as Method A. **Optional photos:** skip Storage to stay on Spark — see below.

### Optional — profile photos (Firebase Storage)

**Skip this entire section to stay on the free Spark plan.** Enabling Storage can require a paid Blaze plan. The rest of NoctuList (wizard, join, sync, guest list, volunteers, scanner, ticketing) works without Storage. Circles still show initials.

If you want profile photos later:

1. Firebase Console → **Build → Storage** → Get started (same project).
2. **Storage → Rules** (URL must contain `/storage/rules`, not Firestore) → paste [`firebase/storage.rules`](firebase/storage.rules) → **Publish**. Republish if you already published an older copy: members must be allowed to **delete** profile photos (a single `write` rule with `request.resource` size/type checks blocks Remove).
3. In NoctuList **Settings → Firebase**, turn on **Enable profile photos** (off by default). This setting syncs to every device in the organization.

Without that toggle, there is no upload UI and no Storage `put`. You can copy the same rules from the in-app Firebase help (`?`).

### Optional: volunteer portal

**Skip this section unless volunteers should get their own web space.** Needs the public form
site (see the guest form hosting guide in the app). Storage is only needed for photos.

1. **Authentication, Sign-in method:** enable **Email/Password** (leave "Email link" off). Keep
   **Email enumeration protection** on (Authentication, Settings, User actions).
2. **Firestore, Rules** and **Storage, Rules:** publish the latest files
   ([`firebase/firestore.rules`](firebase/firestore.rules) v16 and
   [`firebase/storage.rules`](firebase/storage.rules)).
3. **Hosting:** export the form site from the app again and redeploy it. It adds `/s/` (registration)
   and `/v/` (volunteer space) and sends strict security headers. Redeploy it after updating
   NoctuList: the headers now allow the volunteer space's service worker (offline use).
4. In NoctuList **Settings, Firebase**, an org admin turns on **Volunteer portal**. The sign-in
   address `https://<site>/v/<orgId>` is shown there. **Show the QR code in the volunteer space**
   is on by default; turn it off if volunteers should not see their QR code in the portal.
5. Optional, for "Send me my QR code": either deploy the automatic processing below, or keep at
   least one NoctuList device with Gmail set up (Email settings) running. Without the server,
   requests wait until a device is online.

How it stays safe:

- A volunteer only ever reads `orgs/{orgId}/volunteerPortal/{uid}`, a filtered copy NoctuList
  publishes for them. NFC data and the admin flag are never published. The volunteer id (which is
  also their wallet QR code) is not in that copy; it only reaches its own non-admin volunteer, by
  e-mail or through the separate QR document below.
- Reading requires a verified e-mail address. Changes go through `portalRequests`, which the rules
  check field by field and throttle; a NoctuList device validates and applies them.
- The QR code is published separately in `orgs/{orgId}/volunteerPortalQr/{uid}`, only for
  non-admin volunteers, and only its owner can read it. The space works offline once installed; the
  QR code stays on the device until the volunteer signs out.
- E-mail/password accounts can never become team members.
- Turning the setting off closes everything in the rules, and NoctuList removes the published pages.

Admins never see passwords. When access is opened for a volunteer or a permanent guest, NoctuList
generates a first password and shows it once; no e-mail is sent. Later, use **Send a password reset
link** on the profile so the person can choose their own.

### Optional: guest space

**Skip this unless the association wants permanent guests and temporary guest lists to have their
own space on the portal.** It builds on the volunteer portal above.

1. **Firestore, Rules:** publish the new [`firebase/firestore.rules`](firebase/firestore.rules)
   (version 22). Storage rules are unchanged.
2. **Hosting and functions:** export the form site again and redeploy both
   (`firebase deploy --only hosting,functions` from the exported folder). Redeploy the functions
   with this version: the old ones drop guest signups.
3. In NoctuList **Settings, Firebase**, turn on the two settings: `guest_portal_enabled` (permanent
   guests) and `temp_guest_portal_enabled` (temporary guest lists). Both need the volunteer portal
   to be on.
4. No new Authentication provider is needed.

With the guest space off, guest requests wait (`PENDING`) until it is turned on again.

One address is one account: a volunteer, a permanent guest and the contact of temporary guest lists
who share an address see all their profiles in the same space. Lists show until 8:00 the morning
after the event. Invitations from the portal are opened event by event in the guest space window
and need guest forms to be on; their answers arrive with the other guest form answers for review.
Guest list access is given from the profile's portal access card, for a date, a period or without
end, or by a shift type to the volunteers of its shifts. The person picks a day in their space; the
changes they make are applied by a NoctuList device that is online.

### Optional: volunteer certificate

**Skip this unless volunteers should be able to ask for a volunteer certificate from their space.**
It builds on the volunteer portal above and on automatic processing (Cloud Functions) below: the
PDF is made and mailed by the server, so without it nothing is sent.

1. **Firestore, Rules:** publish the new [`firebase/firestore.rules`](firebase/firestore.rules)
   (version 22). Storage rules are unchanged.
2. **Hosting and functions, together:** export the form site again and run
   `firebase deploy --only hosting,functions` from the exported folder. This also deploys the
   `onCertificateApprovalCreated` function, which sends a certificate once the team approves it.
   The functions now depend on `pdf-lib` and `@pdf-lib/fontkit` and ship their fonts under
   `functions/assets`; Cloud Build installs the dependencies from the lock file during the deploy.
   Deploying only one of the two leaves the portal button and the server out of step.
3. In NoctuList **Settings, Firebase, Volunteer portal**, turn on **Volunteer certificate**, then
   edit the texts, logo and signature in the certificate editor (five languages: fr, en, de, it,
   es). Turning the switch on before any template was saved opens the editor. Volunteers see the
   request in the portal only once a template is saved and the switch is on.
4. Update every NoctuList device. Older versions reject the new request type, so the release is
   mandatory.

A volunteer asks from the portal. The team reviews the request in NoctuList, can edit the text, then
approves it (the PDF is e-mailed to the volunteer) or refuses it with a note shown in the portal.
Admins can also generate a certificate from a volunteer's panel. Two requests must be at least 10
minutes apart. Nothing is sent without a request or an approval. The PDF is not stored; the
approved text stays in Firestore until the server has sent it or, for a certificate generated from a
volunteer's panel whose send failed, until an admin dismisses it (Dismiss) or sends it again.

### Optional: sign in with an association Google account

**Skip this unless the association has Google Workspace and wants volunteers to open their space
with an account like `jean@asso.ch`.** It builds on the volunteer portal above; the personal e-mail
and password sign-in stays available.

1. **Authentication, Sign-in method:** the **Google** provider is already enabled for the team, so
   there is nothing to add. If the portal is served from a custom domain, add that domain under
   **Authentication, Settings, Authorized domains**.
   The portal signs in through its own site (`authDomain` is the site's host), so Google must
   accept that site as a redirect. In [Google Cloud Console, APIs and Services,
   Credentials](https://console.cloud.google.com/apis/credentials), open the **Web application**
   OAuth client used by Firebase and add under **Authorized redirect URIs**:
   - `https://<project>.web.app/__/auth/handler`
   - `https://<project>.firebaseapp.com/__/auth/handler`
   - `https://<custom portal domain>/__/auth/handler` for each custom domain, if any
2. **Firestore, Rules** and **Storage, Rules:** publish the new files (version 16). Both change.
3. **Hosting and functions:** export the form site again and redeploy it (`firebase deploy --only
   hosting,functions` from the exported folder). The site gets new security headers and the
   functions get a new trigger on `portalGoogleClaims`.
4. In NoctuList **Settings, Firebase, Volunteer portal**, add the association's Google Workspace
   domains. Each one is checked with a DNS MX lookup (through dns.google); `gmail.com` is refused.
   This list is separate from the team's allowed domains. Then turn on **Connexion avec un compte
   Google**, which needs at least one verified domain.
5. Linking an account, either way:
   - The admin types the **Compte Google associatif** on the volunteer record ("Accès plateforme"
     card). The volunteer links it automatically at their first Google sign-in.
   - If no address is set, the volunteer opens **Mon compte** on the portal and uses **Associer
     mon compte Google**. They can remove only a link they made themselves.

The Google account stays a separate Firebase account, linked to the volunteer through
`portalGoogleAccounts`. A staff member who is also a volunteer keeps their staff rights.

Security headers: portal pages (`/v/**` and `/portal.html`) use
`Cross-Origin-Opener-Policy: same-origin-allow-popups` so the Google window can talk back, and their
Content-Security-Policy also allows `https://apis.google.com` and frames from the site itself.
Firebase's reserved `/__/` paths may be framed by the site itself only. Every other page keeps the
strict policy.

Known limits:

- Storage rules can read only 2 documents. While a link exists, the linked Google account can still
  see and change its own volunteer's photo, even after the option or its domain is turned off.
- Turning the option off signs out a live Google session only when its page next refreshes from the
  server.
- Like other portal requests, linking depends on the Cloud Functions or on a NoctuList device being
  online.

**To check once on the real site after deploying** (the Google window was only tested on the
emulators): open `https://<site>/v/<orgId>` and try **Se connecter avec Google** with an association
account, then **Associer mon compte Google** from **Mon compte**. Do it on a computer and on an
iPhone. If the Google window fails to open or stays blank, the headers on Firebase's `/__/auth/`
paths are the first place to look. If Google shows `redirect_uri_mismatch`, the redirect URI of
step 1 is missing for that site.

If the sign-in then fails with `auth/invalid-credential`, the client secret saved in Firebase does
not match the OAuth client (its ID is the same, its secret is not). Google Cloud only shows a secret
once, so: open the client in Credentials, press **Add secret** and copy it, **without** disabling or
deleting the old one (team devices still use it). Paste the new secret in Firebase, Authentication,
Sign-in method, Google, **Web SDK configuration**, **Web client secret**, and save.

The setup assistant has the same instructions in its optional step **Google sign-in for
volunteers**, in both the Automatic and Manual tabs, with the addresses to copy.

### Optional: automatic processing (Cloud Functions)

**Skip this section unless requests and QR e-mails should be handled within seconds, even when no
NoctuList device is online.** Needs the form site (Node.js and `firebase login` done) and the
volunteer portal above.

1. **Paid plan.** Firebase Console, click **Spark** at the bottom left, then **Upgrade**, then
   **Blaze**. Then in Google Cloud Console, open **Billing**, then **Budgets & alerts**, and create
   a 5 EUR budget with e-mail alerts. An association usually stays within the free quotas.
2. **Gmail app password.** Sign in to the association's Gmail account and turn on 2-step
   verification. Open https://myaccount.google.com/apppasswords, create an app password named
   `NoctuList` and keep the 16 letters it shows.
3. **Region.** Firebase Console, **Firestore Database**: the location is shown at the top.
   `eur3` means `europe-west1`, `nam5` means `us-central1`, `europe-west6` (Zurich) stays
   `europe-west6`.
4. **Fresh export.** In NoctuList, click **Export the form site** again and unzip it. The folder
   now contains a `functions` folder.
5. **Deploy.** Open Terminal in that folder (type `cd `, drag the folder into the window, press
   Enter), then paste (replace `YOUR_PROJECT_ID`; the in-app guide fills it in for you):
   ```bash
   cd functions
   npm install
   cd ..
   firebase functions:secrets:set GMAIL_APP_PASSWORD --project YOUR_PROJECT_ID
   firebase deploy --only hosting,functions --project YOUR_PROJECT_ID
   ```
   The secret line asks for the app password first (paste it, nothing shows while typing). It
   also turns on Secret Manager, which the deploy needs. If it says the Secret Manager API is not
   enabled, open the link it prints, click Enable, wait 2 minutes and run it again.

   The first deploy then asks:
   - `GMAIL_USER`: the association's Gmail address.
   - `REGION`: press Enter to keep `europe-west1`, or type the region from step 3.
   - `MAIL_PER_HOUR` and `MAIL_PER_DAY`: press Enter to keep 100 and 400. They cap the e-mails the
     server sends for the whole project (QR codes, certificates, mails sent for devices without
     Gmail). Over the cap a mail is refused and the app or the portal says to try again in an hour.
     A device with its own Gmail account is not counted.

   Answer `Y` if it asks to enable Google Cloud services. If it ends with an Eventarc or
   permission error, wait 5 minutes and run the last line again.
6. **Cleanup, once.** So old builds are deleted automatically (change the region if needed):
   ```bash
   firebase functions:artifacts:setpolicy --location europe-west1 --force --project YOUR_PROJECT_ID
   ```

**Settings, Firebase** shows "Automatic processing is on" once the server has handled a first
registration or request, not right after the deploy.

What runs where:

- The server handles volunteer signups, profile edits, account links and QR e-mails.
- NoctuList devices keep publishing the volunteer pages and the other data.
- When no server is deployed, devices take over after 2 minutes, as before.
- Limitation: the server's QR e-mail has no Wallet passes. E-mails sent from a device keep them.

### Optional — import shifts from Google Docs/Sheets (Desktop)

A shorter operator-facing copy of this section lives in [GOOGLE_DRIVE_IMPORT_SETUP.md](GOOGLE_DRIVE_IMPORT_SETUP.md).

**Skip this section unless you want to create shifts from a planning document or meeting minutes.**
With it enabled, an admin opens **Admin → Shifts → Add Shift → Import**, picks a Google Doc or
Sheet, and NoctuList extracts every person mentioned in it (contact smart chips and plain
`@Name` text), matches each one to a volunteer, and creates the shifts in one pass.

This is **Desktop only** for now. Android discards the OAuth refresh token during sign-in, so
there is no durable credential to call the Google APIs with; the entry point simply does not
appear there.

1. Google Cloud Console (**the same project as your Web OAuth client**) → **APIs & Services →
   Library** → enable all four: **Google Drive API**, **Google Docs API**, **Google Sheets API**,
   **People API**.
2. **APIs & Services → OAuth consent screen → Data access** → add the four scopes:

   | Scope | Google class | Used for |
   | --- | --- | --- |
   | `.../auth/documents.readonly` | Sensitive | Reading a Google Doc |
   | `.../auth/spreadsheets.readonly` | Sensitive | Reading a Google Sheet |
   | `.../auth/contacts.readonly` | Sensitive | Phone/birthday enrichment, which sharpens matching |
   | `.../auth/drive.metadata.readonly` | **Restricted** | The "Recent documents" list only |

3. In NoctuList **Settings → Firebase**, turn on **Import shifts from Google documents** (off by
   default). The setting syncs to every device in the organization.
4. **Sign out and sign in again.** The extra scopes are requested as part of Google Sign-In, so an
   existing session does not have them. If you skip this, the import dialog offers a *Grant Google
   Drive access* button that runs the consent flow on its own.

Notes on the scopes:

- `drive.metadata.readonly` is a **restricted** scope. If you publish the consent screen to
  *External / In production*, Google requires a (paid) third-party security assessment for
  restricted scopes. Two ways to avoid that: keep the app in **Testing** with your admins as test
  users, or use an **Internal** consent screen if you have Google Workspace. You can also simply
  not grant it — everything still works, the **Recent documents** tab disappears, and admins paste
  a document link instead.
- Google may grant a subset of what was requested. NoctuList records what it actually received and
  enables only the matching parts of the import.
- If the whole authorization is rejected (typically because the APIs above are not enabled),
  **sign-in is retried automatically with the basic identity scopes so login never breaks**. The
  reason is shown under the toggle in Settings → Firebase.
- Sheets person chips carry only an email address, with no display name — that is a Sheets API
  limitation. The People API enrichment fills the name back in; without the contacts scope, the
  review list shows the email's local part instead.

### Android Sign-In (Web OAuth loopback — no SHA-1 per institution)

Phones and tablets use **Chrome Custom Tabs** with your institution **Web OAuth client** — the **same localhost redirect URIs as Desktop**. You do **not** register an Android app or SHA-1 in each institution Firebase project.

1. Confirm step 6 redirect URIs are present on the institution **Web application** OAuth client (same list as Desktop).
2. In NoctuList on the device: paste **Web client ID** and **Web client secret** (join QR includes both for team devices).
3. Tap **Sign in with Google** — Chrome opens briefly; NoctuList listens on `http://localhost:PORT/Callback` and completes sign-in.

**Do not** add Firebase → Android app `com.eventmanager.app` + SHA-1 for Sign-In. That path conflicts with other Google Cloud projects and causes `DEVELOPER_ERROR`.

**Do not** use custom-scheme redirect URIs (`com.eventmanager.app:/…`) on a Web OAuth client — Google returns `invalid_request`.

**Google Play:** Play App Signing SHA-1 is unrelated to Firebase Sign-In with this flow.

Redirect URI constant in code: `InstitutionGoogleWebOAuth.kt`.

---

## Admin device only

In Admin → Sync (Firebase) or Setup wizard → “Set up new Firebase”:

1. Paste web config **or** fill fields (secrets masked by default).
2. Enter institution **Web client ID** + **Web client secret** (required on Desktop and Android).
3. Set **Org ID**, Sign in with Google.
4. Show / copy the **join QR** (includes project options + Web client credentials + invitation code).
5. Sheets→Firebase migration dual-announces options so peers can follow without retyping.
6. If the invitation code is missing on the admin device, use **Create invitation code** in Settings before sharing the QR.

Gmail OAuth stays in Email settings (developer Desktop JSON) — never put that file in the join QR.

## Other devices (join)

- **New install** → Setup → Firebase → **Join existing institution (QR)** → Sign-In only. One full v1 scan is enough.
- Older v2 QRs omit the OAuth secret and/or invitation — those need manual entry and often cause “Permission denied” on first sync.
- **Already on Sheets** after migration → follow dialog applies options silently → Sign-In → Connect.

Treat the join QR as a physical deployment secret.

## Example `google-services.json`

Copy [`app/google-services.json.example`](app/google-services.json.example) to
`app/google-services.json` and replace placeholders. Do **not** commit real secrets.

## Auth summary

1. Enable Google provider in Firebase Authentication.
2. Institution Web client ID (+ secret on Desktop).
3. Joiners: Sign-In after QR/follow.
4. First admin sign-in upserts `orgs/{orgId}/members/{uid}` as admin.
5. **Optional — allowed email domains** (Admin → Firebase Sync). Republish
   [`firebase/firestore.rules`](firebase/firestore.rules) so rules include `emailDomainAllowed`.

## Release smoke checklist (staging org)

1. Admin configures once → QR → second device joins → Sign-In → first pull OK.
2. Peer follow after Sheets→Firebase: secrets hidden; Connect succeeds.
3. CRUD guest / job / temp guest → second device.
4. POS sale → transfer + balance.
5. Soft-lock + follow still works.

Only then migrate a real institution.

## GDPR / data protection (institution responsibilities)

This app syncs **personal data** (guest/volunteer identity, NFC, POS ledger with holder names,
member emails) to Google Firestore under your `orgId`. Sheets remains optional and, if you use
the mirror exporter, creates a **second copy**.

### Who is responsible

- The **institution** (event organizer) is the controller (responsable de traitement) for how
  guest, volunteer, and staff data are collected and used.
- Google acts as a processor for Firebase/Firestore under Google’s Cloud / Firebase terms and
  [Data Processing Addendum (DPA)](https://cloud.google.com/terms/data-processing-addendum).
  Accept/sign the DPA in Google Cloud/Firebase Console for your project before production use.
- NoctuList does not replace your privacy notice, consent/base légale assessment, or DPIA.

### Region and residency

- Prefer a Firebase/Firestore location in the **EU** (or another region required by your policy)
  when creating the database. Location is fixed at creation — choose carefully.
- Document the chosen region in your processing register.

### Deploy security rules (required)

Access control is enforced by [`firebase/firestore.rules`](firebase/firestore.rules). After any
rules change (or first setup):

1. Open Firebase Console → **Firestore** → **Rules** (URL must contain `/firestore/rules`, not
   Realtime Database).
2. Paste the exact file contents (or deploy via Firebase CLI) and **Publish**.
3. Confirm the in-app tutorial clipboard still matches the repo file
   (`shared/.../composeResources/files/firestore.rules`).

**Google Workspace projects:** publishing needs `firebaserules.releases.create` — Owner, Editor,
or *Firebase Rules Admin* on the Google Cloud project. When the Workspace organization owns the
project and the person doing the setup only has a limited role, **Publish** is unavailable, the
database keeps the production-mode default (`allow read, write: if false`), and every NoctuList
write fails with `PERMISSION_DENIED`. Have the organization grant that role before the first
migration — the app never deploys rules on its own.

Hardened expectations (post–GDPR audit remediations):

- Only **org members** can read `members` (not every signed-in Google user who knows `orgId`).
- Member `role` must be one of `admin` | `door` | `pos`; first bootstrap self-create is **admin**
  only while `metadata/config` does not exist; later invites require an existing admin.
- `transfers` stay **append-only** (no update/delete via admin catch-all).
- **Institution settings** (`orgs/{orgId}/institutionSettings/*` — currency, email templates,
  purchase credit buffer, profile photos flag, Sheets mirror, etc.) are **writable only by
  Firebase org admins** (`members.role == admin`). Local admins and POS `member` devices can
  still **read** them. Republish rules after this change; the catch-all write path must also
  exclude `institutionSettings`.

### Erasure and portability limits

- Factory reset / local wipe clears **device** data only — not Firestore.
- The ledger (`transfers`) is append-only by design; the app does **not** guarantee subject
  erasure or anonymization of historical transfers (`holderName`, amounts, etc.).
- Plan an institution process for access/portability requests and, if needed, manual Console
  edits or a future admin anonymization tool. Retention should be defined in your policy.
- Optional Sheets mirror = extra copy to delete or restrict separately.

### Desktop session token

Desktop stores an OpenID `id_token` under the app data directory to restore Firebase Auth.
Treat the machine as trusted; Sign out clears the file. File permissions are restricted to the
owner where the OS allows it — this is not full at-rest encryption.
