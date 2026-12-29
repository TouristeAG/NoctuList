package com.eventmanager.app.data.sync

/**
 * Keys and row model for the shared institution [GoogleSheetsConfig.SETTINGS_SHEET] tab.
 * Synced across devices of the same spreadsheet; logo stays device-local.
 */
object InstitutionSettingsKeys {
    const val CURRENCY_CODE = "currency_code"
    const val DATE_CHANGE_OFFSET_HOURS = "date_change_offset_hours"
    const val PURCHASE_CREDIT_BUFFER = "purchase_credit_buffer"
    const val EMAIL_QR_SUBJECT = "email_qr_subject"
    const val EMAIL_QR_HEADER = "email_qr_header"
    const val EMAIL_QR_CONTENT_BEFORE = "email_qr_content_before"
    const val EMAIL_QR_CONTENT_AFTER = "email_qr_content_after"
    const val EMAIL_INCLUDE_QR = "email_include_qr"
    const val GUEST_EMAIL_SUBJECT = "guest_email_subject"
    const val GUEST_EMAIL_HEADER = "guest_email_header"
    const val GUEST_EMAIL_CONTENT_BEFORE = "guest_email_content_before"
    const val GUEST_EMAIL_CONTENT_AFTER = "guest_email_content_after"
    const val GUEST_EMAIL_INCLUDE_QR = "guest_email_include_qr"
    const val EMAIL_SIGNATURE = "email_signature"
    const val EMAIL_ASSOCIATION_NAME = "email_association_name"

    /** Institution-wide remote backend — synced so all devices stay on the same database. */
    const val BACKEND_TYPE = "backend_type"
    const val BACKEND_MIGRATION_ID = "backend_migration_id"
    const val BACKEND_MIGRATION_AT = "backend_migration_at"
    const val BACKEND_MIGRATION_BY = "backend_migration_by"
    const val FIREBASE_ORG_ID = "firebase_org_id"
    /** JSON list of [{orgId, colorArgb}] — multi-org Firebase config (synced across devices). */
    const val FIREBASE_CONFIGURED_ORGS = "firebase_configured_orgs"
    /**
     * JSON list of [com.eventmanager.app.data.remote.FirebaseOrgInvitation]: orgs an admin added
     * for every device of this org, with what a device needs to join them. Firebase only.
     */
    const val FIREBASE_ORG_INVITATIONS = "firebase_org_invitations"
    const val SHEETS_SPREADSHEET_ID_HINT = "sheets_spreadsheet_id_hint"
    /** Client Firebase options for peer follow (includes institution Web OAuth client; not Gmail). */
    const val FIREBASE_PROJECT_ID = "firebase_project_id"
    const val FIREBASE_APPLICATION_ID = "firebase_application_id"
    const val FIREBASE_API_KEY = "firebase_api_key"
    const val FIREBASE_WEB_CLIENT_ID = "firebase_web_client_id"
    /** Institution Web OAuth client secret (Desktop Firebase Sign-In code exchange). Not Gmail OAuth. */
    const val FIREBASE_WEB_CLIENT_SECRET = "firebase_web_client_secret"
    /** Comma-separated email domains allowed for Google Sign-In (e.g. `school.ch,asso.ch`). Empty = any. */
    const val ALLOWED_EMAIL_DOMAINS = "allowed_email_domains"

    /** Opt-in Firebase Storage profile photos — synced so every org device shows the same upload UI. */
    const val PROFILE_PHOTOS_ENABLED = "profile_photos_enabled"

    /**
     * Opt-in shift import from Google Docs/Sheets. Off by default: it makes Google Sign-In request
     * Drive/Docs/Sheets/People scopes, which only works once the institution enabled those APIs
     * and declared the scopes on its own OAuth consent screen.
     */
    const val DRIVE_IMPORT_ENABLED = "drive_import_enabled"

    /** Allow billeterie/ticket-check interfaces to send venue announcements (synced across org devices). */
    const val ANNOUNCEMENTS_NON_ADMIN_SEND_ENABLED = "announcements_non_admin_send_enabled"
    /** How long door entries are kept: an EntriesAge name, or FOREVER. */
    const val ENTRIES_RETENTION = "entries_retention"

    /** Quick messages of the announcement window, one per line; blank means the default list. */
    const val ANNOUNCEMENT_QUICK_MESSAGES = "announcement_quick_messages"

    /** Billetterie space on the welcome screen and everywhere else. On by default. */
    const val SPACE_TICKETING_ENABLED = "space_ticketing_enabled"

    /** POS space, and its buttons, reports and settings in the other spaces. On by default. */
    const val SPACE_POS_ENABLED = "space_pos_enabled"

    /** Vestiaire space (Firebase only). Off by default. */
    const val SPACE_CLOAKROOM_ENABLED = "space_cloakroom_enabled"

    /** PhotoBooth space (Firebase only). Off by default. */
    const val SPACE_PHOTOBOOTH_ENABLED = "space_photobooth_enabled"

    /** Intégration space, the board of new people (Firebase only). Off by default. */
    const val SPACE_ONBOARDING_ENABLED = "space_onboarding_enabled"

    /** Months after which archived people of the Intégration board are deleted; 0 means never. Default 12. */
    const val ONBOARDING_ARCHIVE_MONTHS = "onboarding_archive_months"

    /** The server also checks the linked Google Form or Sheet, every 15 minutes (Firebase only). Off by default. */
    const val ONBOARDING_SERVER_CHECK = "onboarding_server_check"

    /** The account-creation form sent from a card is prefilled (Firebase only). On by default. */
    const val ONBOARDING_PREFILL_ENABLED = "onboarding_prefill_enabled"

    /** An admin on a computer can create a card's Google Workspace account. Off by default. */
    const val ONBOARDING_WORKSPACE_ENABLED = "onboarding_workspace_enabled"

    /** Address rule of the Workspace accounts; "" means the NoctuSpace rule [VOLUNTEER_PORTAL_GOOGLE_TEMPLATE]. */
    const val ONBOARDING_WORKSPACE_TEMPLATE = "onboarding_workspace_template"

    /** Welcome mail of a new Workspace account; "" means the built-in text. */
    const val ONBOARDING_WORKSPACE_MAIL = "onboarding_workspace_mail"

    /** Groups ticked by default when a Workspace account is created: a JSON list of `{email, name}`, "" for none. */
    const val ONBOARDING_WORKSPACE_GROUPS = "onboarding_workspace_groups"

    /** Organisational unit of a new Workspace account, as a path; "" means the root "/". */
    const val ONBOARDING_WORKSPACE_ORGUNIT = "onboarding_workspace_orgunit"

    /** Fields ticked by default in the send window, comma separated `PrefillField` names, `NONE` for none (Firebase only). */
    const val ONBOARDING_PREFILL_FIELDS = "onboarding_prefill_fields"

    /** A card whose e-mail or phone belongs to a volunteer says so (Firebase only). On by default. */
    const val ONBOARDING_DUPLICATES_ENABLED = "onboarding_duplicates_enabled"

    /** An account created by a volunteer form waits for an admin's validation (Firebase only). On by default. */
    const val VOLUNTEER_SIGNUP_REVIEW_ENABLED = "volunteer_signup_review_enabled"

    /** The booth's configuration, one JSON object (`PhotoBoothConfig`). Firebase only. */
    const val PHOTOBOOTH_CONFIG = "photobooth_config"

    /** How long the gallery keeps photos, like "30:D" (`PhotoBoothAutoDelete`); empty means never. Firebase only. */
    const val PHOTOBOOTH_AUTO_DELETE = "photobooth_auto_delete"

    /** JSON list of [{category, name}] — admin-defined POS sub-categories (Firebase backend only). */
    const val POS_SUBCATEGORIES = "pos_subcategories"

    /** JSON object of the association's own rank names ([com.eventmanager.app.data.models.CustomRankNames]); empty means built-in names. */
    const val RANK_NAMES = "rank_names"

    /** JSON list of [{id, venue, name}] — special accesses a temporary guest can get (Firebase only). */
    const val TEMP_GUEST_VENUE_ACCESSES = "temp_guest_venue_accesses"

    /** Opt-in credit accounts for temporary guests; off by default (Firebase backend only). */
    const val TEMP_GUEST_CREDITS_ENABLED = "temp_guest_credits_enabled"

    /** Mail template sent with every QR of a grouped or temporary guest list (Firebase only). */
    const val TEMP_GUEST_EMAIL_SUBJECT = "temp_guest_email_subject"
    const val TEMP_GUEST_EMAIL_HEADER = "temp_guest_email_header"
    const val TEMP_GUEST_EMAIL_CONTENT_BEFORE = "temp_guest_email_content_before"
    const val TEMP_GUEST_EMAIL_CONTENT_AFTER = "temp_guest_email_content_after"
    const val TEMP_GUEST_EMAIL_INCLUDE_QR = "temp_guest_email_include_qr"

    /** Opt-in public guest list forms filled in by artists; off by default (Firebase backend only). */
    const val GUEST_FORMS_ENABLED = "guest_forms_enabled"

    /**
     * When on, the read-only billeterie guest list can accept or refuse pending forms.
     * Off by default (Firebase backend only, synced across org devices).
     */
    const val GUEST_FORMS_BILLETERIE_VALIDATE_ENABLED = "guest_forms_billeterie_validate_enabled"

    /**
     * When on, a portal user with guest list access can accept or refuse pending forms.
     * Off by default (Firebase backend only, synced across org devices).
     */
    const val GUEST_FORMS_PORTAL_VALIDATE_ENABLED = "guest_forms_portal_validate_enabled"

    /** Overrides the derived `https://<projectId>.web.app` origin when a custom domain is used. */
    const val GUEST_FORM_BASE_URL = "guest_form_base_url"

    /**
     * Base64 PNG of the institution logo. Lives here rather than on each device so every device
     * — and every public guest form — shows the same logo without a re-upload.
     */
    const val INSTITUTION_LOGO_PNG = "institution_logo_png"

    /**
     * Opt-in volunteer portal (registration links + personal web space); off by default and
     * Firebase only. The Firestore rules read this document as a server-side kill switch.
     */
    const val VOLUNTEER_PORTAL_ENABLED = "volunteer_portal_enabled"

    /**
     * Lets volunteers sign in with an association Google account. The Firestore rules read both
     * documents; the domains value is only ever the comma-joined list of VERIFIED domains.
     */
    const val VOLUNTEER_PORTAL_GOOGLE_ENABLED = "volunteer_portal_google_enabled"
    const val VOLUNTEER_PORTAL_GOOGLE_DOMAINS = "volunteer_portal_google_domains"

    /**
     * `"true"`: every Google account may sign in (personal ones too), the domain list is ignored.
     * Missing or `"false"`: only the verified domains above. The Firestore rules read it too.
     */
    const val VOLUNTEER_PORTAL_GOOGLE_ANY_ACCOUNT = "volunteer_portal_google_any_account"

    /** `"true"`: every volunteer added in the app gets portal access right away. Off by default. */
    const val VOLUNTEER_PORTAL_AUTO_ACCESS = "volunteer_portal_auto_access"

    /**
     * `"true"`: a newly opened portal access gets its Google address from
     * [VOLUNTEER_PORTAL_GOOGLE_TEMPLATE] (see `PortalGoogleAddressTemplate`). Off by default.
     */
    const val VOLUNTEER_PORTAL_GOOGLE_AUTO = "volunteer_portal_google_auto"
    const val VOLUNTEER_PORTAL_GOOGLE_TEMPLATE = "volunteer_portal_google_template"

    /** Show the association logo next to its name at the top of the volunteer portal. On by default. */
    const val VOLUNTEER_PORTAL_SHOW_LOGO = "volunteer_portal_show_logo"

    /** Let each volunteer see their own QR code in the volunteer portal. On by default. */
    const val VOLUNTEER_PORTAL_QR_ENABLED = "volunteer_portal_qr_enabled"

    /** Volunteers can request their volunteering certificate from the portal. Off by default. */
    const val VOLUNTEER_PORTAL_CERTIFICATE_ENABLED = "volunteer_portal_certificate_enabled"

    /** Full certificate template as JSON. Kept on disk locally, synced as the complete JSON. */
    const val VOLUNTEER_PORTAL_CERTIFICATE_TEMPLATE = "volunteer_portal_certificate_template"

    /** Volunteers see the association's benefits text in the portal. Off by default. */
    const val VOLUNTEER_PORTAL_BENEFITS_INFO_ENABLED = "volunteer_portal_benefits_info_enabled"

    /** The benefits text as InfoDoc JSON. Kept on disk locally, synced as the complete JSON. */
    const val VOLUNTEER_PORTAL_BENEFITS_INFO_DOC = "volunteer_portal_benefits_info_doc"

    /** Permanent guests get their own space in the portal. Off by default. */
    const val GUEST_PORTAL_ENABLED = "guest_portal_enabled"

    /** Temporary guests get their own space in the portal. Off by default. */
    const val TEMP_GUEST_PORTAL_ENABLED = "temp_guest_portal_enabled"

    /** Everything driving the Firebase-only artist guest list forms. */
    val GUEST_FORM_KEYS: List<String> = listOf(
        GUEST_FORMS_ENABLED,
        GUEST_FORMS_BILLETERIE_VALIDATE_ENABLED,
        GUEST_FORMS_PORTAL_VALIDATE_ENABLED,
        GUEST_FORM_BASE_URL,
        INSTITUTION_LOGO_PNG,
    )

    /** Everything driving the Firebase-only temporary guest features. */
    val TEMP_GUEST_KEYS: List<String> = listOf(
        TEMP_GUEST_VENUE_ACCESSES,
        TEMP_GUEST_CREDITS_ENABLED,
        TEMP_GUEST_EMAIL_SUBJECT,
        TEMP_GUEST_EMAIL_HEADER,
        TEMP_GUEST_EMAIL_CONTENT_BEFORE,
        TEMP_GUEST_EMAIL_CONTENT_AFTER,
        TEMP_GUEST_EMAIL_INCLUDE_QR,
    )

    /** Optional one-way Sheets mirror while Firebase is the live backend (synced across admin devices). */
    const val SHEETS_MIRROR_ENABLED = "sheets_mirror_enabled"
    const val SHEETS_MIRROR_SPREADSHEET_ID = "sheets_mirror_spreadsheet_id"
    const val SHEETS_MIRROR_INTERVAL_MINUTES = "sheets_mirror_interval_minutes"
    const val SHEETS_MIRROR_LAST_EXPORT_AT = "sheets_mirror_last_export_at"

    /** Tab names used by the Sheets mirror export (same keys as local sheet prefs). */
    const val GUEST_LIST_SHEET = "guest_list_sheet"
    const val VOLUNTEER_SHEET = "volunteer_sheet"
    const val JOBS_SHEET = "jobs_sheet"
    const val JOB_TYPES_SHEET = "job_types_sheet"
    const val VENUES_SHEET = "venues_sheet"
    const val SALES_ITEMS_SHEET = "sales_items_sheet"
    const val TRANSFERS_SHEET = "transfers_sheet"
    const val TEMP_GUEST_LIST_SHEET = "temp_guest_list_sheet"
    const val SETTINGS_SHEET = "settings_sheet"

    val SHEETS_MIRROR_KEYS: List<String> = listOf(
        SHEETS_MIRROR_ENABLED,
        SHEETS_MIRROR_SPREADSHEET_ID,
        SHEETS_MIRROR_INTERVAL_MINUTES,
        SHEETS_MIRROR_LAST_EXPORT_AT,
        GUEST_LIST_SHEET,
        VOLUNTEER_SHEET,
        JOBS_SHEET,
        JOB_TYPES_SHEET,
        VENUES_SHEET,
        SALES_ITEMS_SHEET,
        TRANSFERS_SHEET,
        TEMP_GUEST_LIST_SHEET,
        SETTINGS_SHEET,
    )

    val BACKEND_KEYS: List<String> = listOf(
        BACKEND_TYPE,
        BACKEND_MIGRATION_ID,
        BACKEND_MIGRATION_AT,
        BACKEND_MIGRATION_BY,
        FIREBASE_ORG_ID,
        SHEETS_SPREADSHEET_ID_HINT,
        FIREBASE_PROJECT_ID,
        FIREBASE_APPLICATION_ID,
        FIREBASE_WEB_CLIENT_ID,
    )

    val ALL: List<String> = listOf(
        CURRENCY_CODE,
        DATE_CHANGE_OFFSET_HOURS,
        PURCHASE_CREDIT_BUFFER,
        EMAIL_QR_SUBJECT,
        EMAIL_QR_HEADER,
        EMAIL_QR_CONTENT_BEFORE,
        EMAIL_QR_CONTENT_AFTER,
        EMAIL_INCLUDE_QR,
        GUEST_EMAIL_SUBJECT,
        GUEST_EMAIL_HEADER,
        GUEST_EMAIL_CONTENT_BEFORE,
        GUEST_EMAIL_CONTENT_AFTER,
        GUEST_EMAIL_INCLUDE_QR,
        EMAIL_SIGNATURE,
        EMAIL_ASSOCIATION_NAME,
        RANK_NAMES,
        ALLOWED_EMAIL_DOMAINS,
        FIREBASE_CONFIGURED_ORGS,
        FIREBASE_ORG_INVITATIONS,
        PROFILE_PHOTOS_ENABLED,
        ANNOUNCEMENTS_NON_ADMIN_SEND_ENABLED,
        ENTRIES_RETENTION,
        ANNOUNCEMENT_QUICK_MESSAGES,
        SPACE_TICKETING_ENABLED,
        SPACE_POS_ENABLED,
        SPACE_CLOAKROOM_ENABLED,
        SPACE_PHOTOBOOTH_ENABLED,
        SPACE_ONBOARDING_ENABLED,
        ONBOARDING_ARCHIVE_MONTHS,
        ONBOARDING_SERVER_CHECK,
        ONBOARDING_PREFILL_ENABLED,
        ONBOARDING_WORKSPACE_ENABLED,
        ONBOARDING_WORKSPACE_TEMPLATE,
        ONBOARDING_WORKSPACE_MAIL,
        ONBOARDING_WORKSPACE_GROUPS,
        ONBOARDING_WORKSPACE_ORGUNIT,
        ONBOARDING_PREFILL_FIELDS,
        ONBOARDING_DUPLICATES_ENABLED,
        VOLUNTEER_SIGNUP_REVIEW_ENABLED,
        PHOTOBOOTH_CONFIG,
        PHOTOBOOTH_AUTO_DELETE,
        POS_SUBCATEGORIES,
        DRIVE_IMPORT_ENABLED,
        VOLUNTEER_PORTAL_ENABLED,
        VOLUNTEER_PORTAL_GOOGLE_ENABLED,
        VOLUNTEER_PORTAL_SHOW_LOGO,
        VOLUNTEER_PORTAL_QR_ENABLED,
        VOLUNTEER_PORTAL_CERTIFICATE_ENABLED,
        VOLUNTEER_PORTAL_CERTIFICATE_TEMPLATE,
        VOLUNTEER_PORTAL_BENEFITS_INFO_ENABLED,
        VOLUNTEER_PORTAL_BENEFITS_INFO_DOC,
        VOLUNTEER_PORTAL_GOOGLE_DOMAINS,
        VOLUNTEER_PORTAL_GOOGLE_ANY_ACCOUNT,
        VOLUNTEER_PORTAL_AUTO_ACCESS,
        VOLUNTEER_PORTAL_GOOGLE_AUTO,
        VOLUNTEER_PORTAL_GOOGLE_TEMPLATE,
        GUEST_PORTAL_ENABLED,
        TEMP_GUEST_PORTAL_ENABLED,
    ) + TEMP_GUEST_KEYS + GUEST_FORM_KEYS + BACKEND_KEYS + SHEETS_MIRROR_KEYS

    /**
     * Settings that exist only on the Firebase backend. They are still synced between Firebase
     * devices, but never written to (nor read back from) the Sheets Settings tab: a Sheets
     * round-trip would blank them out for an organization that switches backends.
     */
    val FIREBASE_ONLY_KEYS: Set<String> = setOf(
        // Holds the secret that lets a member join another org: never in a spreadsheet.
        FIREBASE_ORG_INVITATIONS,
        // The Vestiaire only exists on Firebase.
        SPACE_CLOAKROOM_ENABLED,
        SPACE_PHOTOBOOTH_ENABLED,
        SPACE_ONBOARDING_ENABLED,
        ONBOARDING_ARCHIVE_MONTHS,
        ONBOARDING_SERVER_CHECK,
        ONBOARDING_PREFILL_ENABLED,
        ONBOARDING_WORKSPACE_ENABLED,
        ONBOARDING_WORKSPACE_TEMPLATE,
        ONBOARDING_WORKSPACE_MAIL,
        ONBOARDING_WORKSPACE_GROUPS,
        ONBOARDING_WORKSPACE_ORGUNIT,
        ONBOARDING_PREFILL_FIELDS,
        ONBOARDING_DUPLICATES_ENABLED,
        VOLUNTEER_SIGNUP_REVIEW_ENABLED,
        PHOTOBOOTH_CONFIG,
        PHOTOBOOTH_AUTO_DELETE,
        POS_SUBCATEGORIES,
        DRIVE_IMPORT_ENABLED,
        VOLUNTEER_PORTAL_ENABLED,
        VOLUNTEER_PORTAL_GOOGLE_ENABLED,
        VOLUNTEER_PORTAL_SHOW_LOGO,
        VOLUNTEER_PORTAL_QR_ENABLED,
        VOLUNTEER_PORTAL_CERTIFICATE_ENABLED,
        VOLUNTEER_PORTAL_CERTIFICATE_TEMPLATE,
        VOLUNTEER_PORTAL_BENEFITS_INFO_ENABLED,
        VOLUNTEER_PORTAL_BENEFITS_INFO_DOC,
        VOLUNTEER_PORTAL_GOOGLE_DOMAINS,
        VOLUNTEER_PORTAL_GOOGLE_ANY_ACCOUNT,
        VOLUNTEER_PORTAL_AUTO_ACCESS,
        VOLUNTEER_PORTAL_GOOGLE_AUTO,
        VOLUNTEER_PORTAL_GOOGLE_TEMPLATE,
        GUEST_PORTAL_ENABLED,
        TEMP_GUEST_PORTAL_ENABLED,
    ) + TEMP_GUEST_KEYS + GUEST_FORM_KEYS

    fun isSyncedToSheets(key: String): Boolean = key !in FIREBASE_ONLY_KEYS
}

data class InstitutionSettingRow(
    val key: String,
    val value: String,
    val lastModified: Long,
)
