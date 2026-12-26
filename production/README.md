# Bhawsar Shadi — implementation entry point

## Selected architecture
- Android: Kotlin + Jetpack Compose
- Authentication: Supabase Auth (email/password; Google OAuth setup pending)
- Database/API: Supabase PostgreSQL, RLS and transactional RPCs
- Photos: private Supabase Storage bucket
- Chat: active-mutual-match-only database authorization; Realtime messages/matches/conversations publication and message subscription enabled
- Server operations: Supabase Edge Functions (authenticated account deletion deployed; push/retention functions pending)
- Push: Firebase Cloud Messaging (not yet connected)
- Admin: separate Next.js web console
- Source/CI: GitHub and GitHub Actions

## Live Supabase project
- Project: `bhawsar-shadi`
- Region: Mumbai (`ap-south-1`)
- Project ref: `skpllabqjtapfooeygsk`
- Dashboard: https://supabase.com/dashboard/project/skpllabqjtapfooeygsk

Twenty-eight migration history entries are applied (27 unique migration files; migration 019 was applied twice idempotently) to the newly created, currently empty database. The private `profile-photos` bucket exists. No critical database advisor issues are reported. Security lint now reports 30 authenticated-callable SECURITY DEFINER app/admin RPCs; six RLS helper implementations were moved to a non-exposed private schema with SECURITY INVOKER public wrappers. There are zero critical advisor issues. Leaked-password screening remains disabled because this organization is on the Supabase Free plan.

## Repository areas
- `android/` — native Android app with email auth, draft profile creation, live discovery/swipes, decisions, matches and chat source code. Android GitHub Actions run 51915336279 passed (run #62) and uploaded the latest debug APK. It includes advanced two-way Partner Preferences (age, height, gender, marital status, community/sub-community, city/state, education, occupation and income), name/keyword, age and city discovery search, Profile Editor, managed-family-profile switching, family-consent enforcement, private photo management, Report/Block, hide-from-discovery, typed account deletion and Realtime chat subscriptions. Artifact expires 9 January 2027 at 07:26 UTC. Device testing and a signed release are still pending.
- `admin-web/` — Supabase-authenticated admin console; latest CI typecheck/build passed (run #8), including private photo previews for Moderator/Super Admin. It is not deployed yet.
- `supabase/migrations/` — migrations and security hardening applied to the connected project.
- `production/` — implementation plan, architecture, bootstrap guide, Vercel deployment guide, Privacy Policy/Terms/Community Guidelines drafts and pilot acceptance/security test plan.
- `production/backend/` — legacy AWS/NestJS exploration only; do not deploy in parallel.

## Latest implementation updates (26 December 2026)
- Added an Android Partner Preferences screen for age, height, gender, marital status, community/sub-community, city/state, education, occupation and income. Preferences are saved through an owner-checked RPC and checked in both directions during discovery.
- Added discovery search controls for name/keyword, age range and city, plus 20-profile paginated batches; backend sorts profiles newest-first.
- Added migration 015 to remove client TRUNCATE/REFERENCES/TRIGGER privileges and tighten future-object defaults for the postgres migration role.
- Added migration 016 for validated, owner-bound basic preference updates.
- Added migration 024 for owner-bound advanced preference updates and migration 025 to apply case-insensitive two-way filters for marital status, community/sub-community, location, education, occupation and income.
- Added migration 018 and Android profile editing, preserving community, ownership and moderator-controlled fields.
- Added migration 019 for owner-bound photo metadata and visibility controls, plus migration 020 for strict JPEG path validation and serialized photo-count enforcement.
- Added Android photo upload/management with compression, a five-photo cap, moderation status, visibility selection and signed private previews; discovery displays approved primary photos.
- Added Report and Block actions to discovery.
- Added managed-profile switcher and add-family-profile flow. New profiles are selected after submission and stay pending approval until reviewed.
- Added migration 023 and an explicit adult-family-member permission checkbox; the backend rejects family-profile creation unless the confirmation is included.
- Added Moderator/Super Admin private photo previews in the admin photo queue using five-minute signed URLs; Support Admin remains excluded by the existing Storage RLS policy.
- Added migration 021 to publish only messages, matches and conversations for RLS-filtered Realtime; app-side chat subscription compiles in CI.
- Deployed authenticated `delete-account` Edge Function and added a typed DELETE confirmation action for all signed-in states (including pre-profile and draft accounts); real-user deletion testing remains outstanding.
- Added migration 022 to revoke direct client UPDATE on profiles and add reversible owner-controlled hide-from-discovery.
- Added an audited first Super Admin bootstrap for the project's only email-confirmed Auth account. The role check was verified; admin console deployment is still pending.

## Product and security rules
- One-sided Interested decisions remain private.
- Only reciprocal current Interested choices create a match.
- Users can change Interested ↔ Uninterested.
- Uninterested or blocking ends an active match and disables participant chat reads.
- A later reciprocal like creates a new match and a new conversation.
- Moderator/Super Admin chat review is audited and reason-bound; Support Admin cannot read chat content.
- Registration and discovery policies are configured as `bhawsar_only`. Profile creation is limited to Bhawsar community profiles and discovery is restricted to Bhawsar profiles. Profile approval/moderation still applies.

## Required owner setup before a pilot
1. Add `bhawsarshadi://login-callback` to Supabase Auth redirect URLs.
2. The first Super Admin is already bootstrapped. Sign in with the Auth account you created; do not rerun the one-time bootstrap SQL.
3. Configure Google OAuth using `production/GOOGLE_AUTH_SETUP.md` (Web OAuth client + Supabase provider + Android redirect allow-list).
4. Follow `production/ADMIN_VERCEL_DEPLOYMENT.md` to deploy the admin app and configure its Supabase Auth URL.
5. Connect Firebase and configure FCM using `production/FIREBASE_FCM_SETUP.md` before enabling push notifications.
6. Use `production/CONNECTED_TOOLS_AND_SERVICE_ACCESS.md` to connect Vercel and Firebase apps to ChatGPT.

See `production/ADMIN_VERCEL_DEPLOYMENT.md` for hosting steps, `production/GOOGLE_AUTH_SETUP.md` for Google login, and `production/PILOT_ACCEPTANCE_TEST_PLAN.md` for the staging security and end-to-end test matrix. `production/PRIVACY_POLICY_DRAFT.md`, `TERMS_DRAFT.md` and `COMMUNITY_GUIDELINES_DRAFT.md` are drafts only; complete contacts, retention periods and legal review before publishing.

## Remaining release work
FCM, retention jobs, staging validation, formal security tests, backups/restore, privacy/terms/safety review, real-account deletion test and Play Store signing/release are still outstanding. This is not a production-ready service.

Never commit Supabase service-role keys, database passwords, OAuth client secrets, FCM service-account credentials or real user data. Only the Supabase URL and publishable key may be present in a client build.

## Project tracking

- Live status dashboard: [PROJECT_DASHBOARD.md](../PROJECT_DASHBOARD.md)
- Chronological engineering and owner-action log: [WORKFLOW_LOG.md](WORKFLOW_LOG.md)

Update both records whenever implementation, cloud configuration, security, CI, testing, cost or release status changes. The dashboard is the current summary; the workflow log is the dated history.


## Current deployment and provider notes (26 December 2026)
- Admin console production deployment is READY at https://bhawsar-shadi-admin.vercel.app. It has a public login page; Supabase authentication and active admin-role checks gate access. Preview deployments remain SSO-protected.
- Google Auth Platform Web OAuth client has been created. Supabase Google provider configuration and the Android redirect allow-list remain owner setup tasks; see `GOOGLE_AUTH_SETUP.md`.
- Firebase ChatGPT plugin is optional. Native Android push still uses FCM; other providers such as OneSignal/Amazon SNS also require FCM credentials for Android. Complete FCM manually through Firebase Console; see `FIREBASE_FCM_SETUP.md`.
