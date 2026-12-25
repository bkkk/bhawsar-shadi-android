# Bhawsar Shadi — Supabase MVP implementation plan

## Product scope

Android-only matrimonial app for an initial pilot of approximately 400 profiles. The selected launch features are:

- Email and Google sign-in
- Self or family-managed profile creation
- Detailed matrimonial profiles
- Community and sub-community
- Education, occupation and income range
- Private profile photos and visibility settings
- Partner preferences
- Advanced search and paginated discovery
- Swipe-style discovery (interested / skip)
- Preferred and two-way matches
- Send, receive, accept and decline interests
- Recently joined profiles
- In-app notifications and Android push notifications
- Private one-to-one chat after accepted interest
- Block, report, hide profile and delete account

## Architecture decisions

| Layer | Decision |
|---|---|
| Android | Kotlin, Jetpack Compose, Navigation Compose, ViewModel, Coroutines |
| Authentication | Supabase Auth: email/password or email link, Google OAuth |
| Database | Supabase PostgreSQL |
| API | Supabase Data API + PostgreSQL RPC for transactional operations |
| Photo storage | Private Storage bucket `profile-photos` |
| Realtime | Supabase Realtime for chat and notification updates |
| Push | Firebase Cloud Messaging; send from a trusted server/Edge Function only |
| Admin | No custom dashboard in MVP; use Supabase dashboard for moderation operations |
| Hosting | Supabase Free during development and closed pilot |

Do not deploy the previous NestJS/AWS backend in parallel for this MVP. Keep it as a possible later migration path only.

## Important account/profile model

An authenticated account can manage more than one matrimonial profile (for example, a parent managing an adult child's profile). Every profile row therefore has an `account_user_id` owner and a `profile_for` relationship. Interests, shortlists, preferences and chats refer to the matrimonial profile, while authorization checks the authenticated account owner.

Private contact details and exact date of birth are kept in `profile_private`, separate from discoverable profile fields. Do not return this table from public profile/search queries.

## Database migration

Apply these migrations in timestamp order to a new Supabase project:
1. `supabase/migrations/20261225000100_initial_schema.sql`
2. `supabase/migrations/20261225000200_interest_rpcs.sql`
3. `supabase/migrations/20261225000300_photo_safety_and_chat_blocking.sql`

Together they create:
- profiles and private contact details
- partner preferences and photo metadata
- interests, shortlists and swipe skips
- blocks and reports
- conversations and messages
- in-app notifications and Android device tokens
- private photo bucket and baseline Storage policies
- Row Level Security policies and ownership helpers
- Transactional interest acceptance that creates a conversation
- Photo moderation protection and blocked-conversation access restrictions

The migrations are a starting baseline, not a completed production security review. Before public launch:
1. Add and test transactional RPC functions for sending/responding to interests and creating conversations.
2. Add a server-side discovery RPC that enforces both users' preferences and returns only an explicit allow-list of fields.
3. Add a trusted notification function for FCM; never put FCM service credentials in the APK.
4. Add account deletion workflow that removes Auth user, profile data, Storage objects, tokens and dependent records.
5. Add moderation workflow for photo approval and user reports.
6. Add rate limits, input validation, abuse controls and audit events.
7. Run RLS tests with two unrelated accounts, two family profiles under one account, blocked accounts and accepted/unaccepted connections.

## Screen and navigation map

1. Auth: welcome, email sign-in, Google sign-in, password reset.
2. Onboarding: profile owner, profile-for relation, basic details, community, education/occupation, family, photos, preferences.
3. Main tabs: Discover, Search, Interests, Shortlist, Messages, My Profile.
4. Profile detail: photo gallery, public matrimonial details, send interest, shortlist, report/block.
5. Interests: received, sent, accepted and declined.
6. Chat: one-to-one conversations only after acceptance.
7. Settings: profile visibility, photo visibility, contact privacy, hide profile, delete account.

## Implementation phases and acceptance criteria

### Phase 0 — Supabase project and secrets
- Create Supabase project in the closest suitable region.
- Configure Google OAuth redirect URIs and email sign-in.
- Apply the migration.
- Store URL and publishable key in local Android configuration; never embed service-role or database credentials.
- Confirm RLS is enabled on every exposed table.

### Phase 1 — Android foundation
- Set up Compose navigation, Material 3 theme, dependency injection and repositories.
- Implement Supabase Auth session persistence.
- Implement account/profile switching for family-managed profiles.
- Acceptance: sign up, sign in, sign out and session restore work on a physical Android device.

### Phase 2 — Profile and photos
- Build create/edit/preview profile.
- Validate age is 18+ and required fields.
- Upload compressed JPEG/WebP photos to a private bucket using profile-id folder paths.
- Add photo visibility and moderation state.
- Acceptance: user A cannot read or change user B's private profile fields or private photos.

### Phase 3 — Preferences, search and discovery
- Implement partner preference editor.
- Implement paginated search and recently joined profiles.
- Add swipe-like interested/skip actions and avoid repeating skipped profiles.
- Add preferred and two-way match filters.
- Acceptance: search is server-filtered and paginated; hidden, blocked and suspended profiles are excluded.

### Phase 4 — Interests and chat
- Implement transactional send/respond interest operations.
- Create a conversation only when the receiver accepts.
- Implement message pagination and Realtime updates.
- Acceptance: no message can be read or sent by a non-participant; declining an interest does not create a chat.

### Phase 5 — Notifications and safety
- In-app notification records.
- Register FCM device tokens and send push only from a trusted function.
- Block/report/hide flows.
- Account export/deletion and photo cleanup.
- Acceptance: blocking immediately removes discovery and chat access; deletion removes or schedules removal of all linked personal data.

### Phase 6 — Pilot and release
- Test with 20–30 consenting users before importing/onboarding 400 profiles.
- Test RLS with multiple accounts and family profiles.
- Test photo storage quotas, egress, Realtime and notification failures.
- Add privacy policy, terms, community guidelines, support contact and Google Play Data safety disclosures.
- Create signed release APK/AAB and internal testing track.
- Do not call the app production-ready until security, privacy, backup/export and restore procedures are tested.

## Free-tier and budget guardrails

Supabase Free has finite database, storage and egress allowances, no automatic backups, and may pause after inactivity. Treat it as a development/closed-pilot tier, not a guaranteed always-on public service. Compress images to a target of 150–250 KB, cap photo count, paginate all feeds, and monitor usage.

Keep the ₹2,000 unspent until the first working pilot is tested. Google Play registration, SMS OTP, paid hosting and production-grade backups are separate costs; do not promise these are covered by the free tier.

## Android configuration

Use local, untracked configuration for:
- `SUPABASE_URL`
- `SUPABASE_PUBLISHABLE_KEY`
- Google OAuth client configuration

Only the Supabase publishable/anon key belongs in the Android app. RLS is mandatory. Never ship:
- `service_role` key
- database password
- FCM service-account JSON
- OAuth client secret

## Release definition

The MVP is ready for a closed pilot only when all selected features work end-to-end on Android, all RLS and Storage tests pass, and the app has tested block/report/delete flows. A successful APK build alone is not a production release.
