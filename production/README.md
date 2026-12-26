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

Twenty-six migration history entries are applied (25 unique migration files; migration 019 was applied twice idempotently) to the newly created, currently empty database. The private `profile-photos` bucket exists. No critical database advisor issues are reported. The advisor still reports 36 authenticated-callable SECURITY DEFINER functions: these include app/admin RPCs and RLS helpers with explicit search_path and owner/role checks, but must be independently tested before real-user launch.

## Repository areas
- `android/` — native Android app with email auth, draft profile creation, live discovery/swipes, decisions, matches and chat source code. Android GitHub Actions run 51911326145 passed (run #59) and uploaded the latest debug APK. It includes advanced two-way Partner Preferences (age, height, gender, marital status, community/sub-community, city/state, education, occupation and income), name/keyword, age and city discovery search, Profile Editor, managed-family-profile switching, family-consent enforcement, private photo management, Report/Block, hide-from-discovery, typed account deletion and Realtime chat subscriptions. Artifact expires 9 January 2027 at 06:49 UTC. Device testing and a signed release are still pending.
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
2. Create a normal Auth user, then bootstrap the first Super Admin using `production/BOOTSTRAP_FIRST_SUPER_ADMIN.md`.
3. Configure Google OAuth client credentials if Google sign-in is needed.
4. Follow `production/ADMIN_VERCEL_DEPLOYMENT.md` to deploy the admin app and configure its Supabase Auth URL.
5. Configure Firebase and deploy trusted server-side push functions before enabling push notifications.

See `production/ADMIN_VERCEL_DEPLOYMENT.md` for hosting steps and `production/PILOT_ACCEPTANCE_TEST_PLAN.md` for the staging security and end-to-end test matrix. `production/PRIVACY_POLICY_DRAFT.md`, `TERMS_DRAFT.md` and `COMMUNITY_GUIDELINES_DRAFT.md` are drafts only; complete contacts, retention periods and legal review before publishing.

## Remaining release work
FCM, retention jobs, staging validation, formal security tests, backups/restore, privacy/terms/safety review, real-account deletion test and Play Store signing/release are still outstanding. This is not a production-ready service.

Never commit Supabase service-role keys, database passwords, OAuth client secrets, FCM service-account credentials or real user data. Only the Supabase URL and publishable key may be present in a client build.
