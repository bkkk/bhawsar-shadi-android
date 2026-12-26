# Bhawsar Shadi — production implementation plan

## Product definition

Native Android matrimonial app for Bhawsar community discovery, with a separate secure web admin console. Initial target is a closed pilot of approximately 400 profiles.

### User experience
- Email and Google sign-in (Google OAuth configuration still pending).
- An account can create and manage its own adult profile or adult family-managed profiles.
- Detailed matrimonial profile, photos, partner preferences, education, occupation, income range and location.
- Swipe/card discovery: photo and concise information first; expand for full public matrimonial details.
- User chooses Interested or Uninterested. Both decisions can be changed later.
- A user's one-sided decision is private: no receiver inbox, no incoming-like notification and no inbound swipe query.
- A match is created only when both users independently have the current decision interested.
- Only active mutual matches can chat.
- Changing a decision to uninterested ends an active match and disables chat for both participants.
- A later mutual re-like creates a new match and new conversation; old conversation history is retained only for the configured safety/moderation retention period.
- Block, report, hide, delete account, recently joined profiles and push notifications.

### Admin experience
- Separate web console; admins do not participate in matching.
- Roles: super_admin, moderator, support_admin.
- Admin profile management, manual profile creation tied to an existing Auth account, verify/hide/suspend/restore, reports, photo review, restrictions and platform settings.
- Authorized admins can inspect current swipe decisions, match history and conversations.
- Message review is restricted to Moderator and Super Admin, requires a case/reason on every read, and writes to an append-only audit log.
- Configurable per-profile limits include discovery/like/chat permissions, daily swipe count, daily message count, maximum active matches and optional expiry.
- Users must be informed in privacy disclosures that authorized moderators can inspect chats for safety investigations. Set a concrete retention policy before real users join.

## Production architecture

| Layer | Selected technology | Responsibility |
|---|---|---|
| Android | Kotlin, Jetpack Compose, Material 3 | Matrimonial user experience |
| Authentication | Supabase Auth | Email and Google sign-in |
| Database | Supabase PostgreSQL | Profiles, preferences, decisions, matches, chat, reports and restrictions |
| Authorization | PostgreSQL RLS + role-gated RPCs | Enforce user/admin boundaries server-side |
| API | Supabase Data API + PostgreSQL RPC | Discovery, swipes, messages and admin operations |
| Photos | Private Supabase Storage | User photos; approved, authorized signed access |
| Realtime | Supabase Realtime | Active-match chat and user-owned updates |
| Server operations | Supabase Edge Functions | Authenticated account deletion, FCM, retention cleanup and workflows needing server secrets |
| Push | Firebase Cloud Messaging | Android push, delivered from trusted server code |
| Admin console | Separate Next.js web application | Moderation, support and audited operations |
| Source / CI | GitHub + GitHub Actions | Code review, SQL checks, Android build and release pipeline |

Do not deploy the legacy AWS/NestJS experiment in parallel. Supabase is the selected backend for the first release.

## Database migrations

Migrations originally authored in the repository and follow-on hardening migrations have been applied to the connected `bhawsar-shadi` project. This was an empty project; no user profiles or matches existed. Before onboarding users, repeat validation on a separate staging project or branch and run the RLS/security test matrix below. Applied migration names:

1. 20261225000100_initial_schema.sql — foundational profiles, private data, photos, preferences, reports, chat and legacy interest structures.
2. 20261225000200_interest_rpcs.sql — legacy interest RPCs (retired by migration 007).
3. 20261225000300_photo_safety_and_chat_blocking.sql — photo approval and verification protection, block-aware chat policies.
4. 20261225000400_mutual_swipes_and_moderation.sql — private swipe decisions, mutual matches, chat/message RPC, admin roles, audit logs, restrictions and initial admin operations.
5. 20261225000500_safe_discovery_and_profile_apis.sql — safe profile/discovery RPCs, two-way preference filtering and owner-only decision retrieval.
6. 20261225000600_admin_operations.sql — admin conversation/report management, admin roster and platform settings.
7. 20261225000700_retire_legacy_interest_flow.sql — preserve accepted historical interests as reciprocal matches and disable the old accept/decline model.
8. 20261225000800_match_reads_and_policy_hardening.sql — participant-only match reads, owner-safe profile/photo access and the user's match-list RPC.
9. 20261225000900_block_and_suspension_chat_safety.sql — end active matches when a participant blocks or a profile is suspended; disable their chat.
10. 20261226001000_revoke_trigger_function_execute.sql — remove direct client execution from internal trigger functions.
11. 20261226001100_create_my_profile_rpc.sql — authenticated owner-bound profile creation (later hardened by 014).
12. 20261226001200_admin_console_read_apis.sql — audited admin list reads for pending photos, admin users and platform settings.
13. 20261226001300_hide_chat_history_after_match_end.sql — participants cannot read chat history after a match ends.
14. 20261226001400_enforce_registration_policy.sql — block profile creation until registration policy is configured and revoke direct profile insert privileges.
15. 20261226001500_harden_default_client_privileges.sql — remove client TRUNCATE/REFERENCES/TRIGGER privileges and tighten future object defaults for the postgres migration role.
16. 20261226001600_partner_preferences_rpc.sql — owner-bound, validated preference save API for age, height and preferred genders.
17. 20261226001700_optimize_auth_rls_initplans.sql — use statement-stable auth.uid() evaluation in three RLS policies to avoid per-row initplan overhead.
18. 20261226001800_owner_profile_edit_rpc.sql — owner-bound profile edit API that does not expose moderation, verification, ownership or community controls.
19. 20261226001900_secure_photo_registration_and_settings.sql — remove direct profile-photo metadata insert/update and add owner-checked registration, visibility and approved-primary APIs.
20. 20261226002000_harden_photo_path_and_limit_concurrency.sql — tighten JPEG path validation and lock the owner profile while enforcing the five-photo limit. Migration 019 was applied idempotently twice; its functions and grants were replaced with the same definition.
21. 20261226002100_enable_private_chat_realtime.sql — publish messages, matches and conversations only; existing SELECT RLS controls Realtime delivery.
22. 20261226002200_owner_discovery_visibility_and_profile_update_lockdown.sql — add a reversible owner hide flag, filter hidden profiles from discovery, expose an owner-bound setter and revoke direct client UPDATE on profiles.
23. 20261226002300_require_family_profile_consent.sql — require an explicit family-member permission attestation for profiles created for adult relatives and disable the old RPC overload.
24. 20261226002400_expand_partner_preferences_rpc.sql — owner-bound save API for age/height/gender plus marital status, communities/sub-communities, city/state, education, occupation and income.
25. 20261226002500_apply_complete_case_insensitive_partner_filters.sql — apply all preference dimensions in both directions with case-insensitive text matching.
26. 20261226002600_scope_are_connected_to_user.sql — prevent probing active-match state for pairs that do not include a profile owned by the caller.
27. 20261226002700_move_security_helpers_to_private_schema.sql — move six SECURITY DEFINER authorization helpers to a non-exposed private schema and replace their public entry points with SECURITY INVOKER wrappers.

Migration 008 grants narrow reads only where owner/participant RLS permits access; discovery and private decisions remain behind allow-list RPCs.

The migrations are applied to a currently empty project, but this is not a production security certification. Run the two-account and admin-role test matrix on a separate staging project before real users are onboarded. Review SECURITY DEFINER warnings, SQL semantics, RLS, storage access, edge cases, concurrency and rollback strategy.

## Core database rules

- swipes stores one current decision per directed profile pair. It is not client-readable as a whole.
- Users see only their own outbound decisions through get_my_swipes().
- record_swipe() owns decision changes and mutual match lifecycle transactionally.
- matches stores active and ended match history. At most one active match exists for a pair.
- Each match has its own conversation. Never reactivate an old conversation after rematching.
- Client inserts/updates/deletes on matches and conversations are revoked.
- send_match_message() checks account ownership, active match, participant membership, blocks and restrictions.
- Participants can read chat only while that match is active. Admin chat review is via a separate role-checked RPC with audit.
- Discovery returns an explicit public-safe field allow-list and filters blocks, suspensions, restrictions and both users' preferences.
- Registration and discovery policies are both configured as `bhawsar_only` (26 December 2026). Profile creation rejects non-Bhawsar community values, and discovery returns only profiles whose community is Bhawsar.
- Private contact fields, exact DOB and private notes must never be returned by discovery.
- No client app may hold a service-role key, database password, FCM credential or OAuth client secret.

## Connected Supabase project status (26 December 2026)

The initial Supabase project has been created in the Mumbai region:
- Project: `bhawsar-shadi`, ref `skpllabqjtapfooeygsk`, PostgreSQL 17.
- Twenty-eight migration history entries are applied (27 unique migration files; migration 019 was applied twice idempotently), including owner-bound profile creation, registration-policy enforcement, audited admin reads and active-match-only participant chat access.
- The private `profile-photos` Storage bucket exists (3 MB cap; JPEG, PNG and WebP accepted). Owner-folder Storage policies and private signed URLs protect images. Photo metadata changes go through owner-checked RPCs; users cannot set moderator status or verification. Migration 022 also revokes direct client UPDATE on profiles; validated owner changes use `update_my_profile()` and the owner hide toggle RPC.
- Migration 015 removed authenticated/anon TRUNCATE, REFERENCES and TRIGGER table privileges and tightened default grants for future objects created by the `postgres` migration role. The provider-controlled `supabase_admin` default ACL was not changed. Migration 017 cleared the three Auth RLS initplan performance warnings.
- Database health checks report no health warnings. Security lint still reports 36 authenticated-callable SECURITY DEFINER functions; these have role/ownership checks and require further manual security review and two-account tests.
- Registration and discovery policies are now `bhawsar_only`. Public profile creation is limited to Bhawsar community profiles; discovery is restricted to Bhawsar profiles and still applies each user's mutual preference filters.

## Android implementation status

The Android source in `android/` now includes:
- Supabase Kotlin client with PKCE setup and Android callback handling.
- Email/password sign-up and sign-in; Google OAuth code path (provider setup remains outstanding).
- Adult profile creation for self or family-managed profiles using `create_my_profile`; one account can switch among managed profiles and add more family profiles; family profile creation requires explicit permission attestation recorded server-side; all new profiles remain draft for moderation.
- Live discovery and private Interested/Uninterested decisions through database RPCs.
- Decision history with reversible choices, active mutual-match list and chat screens.
- Partner Preferences editor for age/height/gender, marital status, community/sub-community, city/state, education, occupation and income; saved through an owner-checked RPC and applied in both directions by `discover_profiles()`.
- Discovery search controls for name/keyword, min/max age and city; the backend query orders by newest profile first.
- Profile Editor for basic details, location, education, occupation, income range, about and family summary. An owner-checked RPC cannot update community, owner, approval or verification fields.
- Photo manager for compressed JPEG upload to private Storage, at most five photos, pending moderation display, per-photo privacy and approved-primary selection. Discovery uses expiring signed URLs for approved primary photos.
- Report and Block actions directly from discovery; database policies verify reporter/blocker ownership and blocking ends active matches.
- Owner-controlled reversible hide-from-discovery toggle; hidden profiles are filtered server-side.
- Realtime publication is enabled for messages/matches/conversations; conversation message subscriptions compile in CI; physical-device delivery tests remain outstanding.
- Typed account-deletion action invokes the JWT-protected Edge Function for active, draft and pre-profile accounts; the server refuses admin self-deletion, deletes Auth/cascading DB data and attempts private photo cleanup. No live user deletion test has been run.\n- Draft Privacy Policy, Terms of Use and Community Guidelines are in production/ for owner/legal review.\n- No service-role key or database password is placed in the client.

**Not complete:** push notifications, device acceptance tests, account-deletion test on a real test account and production privacy/legal review. CI compile/package success does not mean device testing or Play Store signing is complete.

## Admin console status

The Next.js console now includes Supabase email/password login, active role checking, profile/match/swipe/report/photo/restriction/admin/audit/settings views and audited chat review. Profile create and moderation actions call role-checked RPCs. The admin typecheck and production build workflow passed on 26 December 2026 (run #8); pending-photo rows now include five-minute signed image previews for Moderator/Super Admin only. The console is not deployed; follow `production/ADMIN_VERCEL_DEPLOYMENT.md` after connecting the owner's Vercel account. The initial Super Admin can now sign in once deployment is complete.

The first Super Admin has now been bootstrapped for the project's only email-confirmed Auth account and the bootstrap was recorded in the audit log. Never expose public self-promotion to admin.

## Delivery phases

### Phase 0 — Connect services
- Connect GitHub and Supabase integrations.
- Create separate staging and production Supabase projects.
- Connect Firebase and follow `production/FIREBASE_FCM_SETUP.md` when implementing push notifications.
- Configure Auth email provider and Google OAuth using `production/GOOGLE_AUTH_SETUP.md`; the current Kotlin code uses browser OAuth + PKCE and an Android deep link, not Credential Manager.
- Store secrets only in environment secret stores; keep only project URL and publishable key in Android config.

### Phase 1 — Database hardening
- Apply migrations in order to staging.
- Add missing update timestamp triggers, safe owner profile update APIs, production discovery pagination/cursor design and rate limits.
- Add Edge Functions for notifications and expired-data cleanup; authenticated account deletion is now deployed.
- Verify Storage paths, signed URL access and photo moderation.
- Run database lint and automated RLS/authorization tests.

### Phase 2 — Android user app
- Implement Auth and session restore.
- Profile onboarding/editing for self and family-managed adults.
- Partner preferences and photo upload/privacy.
- Discover/search card and expanded details.
- Connect record_swipe() and get_my_swipes(); test decision changes and private one-sided likes.
- Match list and match-specific chat with Realtime.
- Block/report/hide/delete and notifications.

### Phase 3 — Admin console
- Secure sign-in and server-side role enforcement.
- Profile, swipe, match, conversation, report, photo and restriction screens.
- Case/reason prompt for chat review.
- Audit history and admin roster.
- Restrict support staff from chat reading and admin management.

### Phase 4 — Production operations
- Configure FCM, email sender, domain, monitoring, alerting and incident response.
- Complete account data export and test deployed account deletion plus Storage object cleanup.
- Set chat retention duration and implement scheduled cleanup.
- Set backup and tested restore process.
- Complete and publish the Privacy Policy, Terms, Community Guidelines, safety process and support contact after legal review.

### Phase 5 — Closed pilot and release
- Test with a small group of consenting adult users before inviting 400 profiles.
- Test two unrelated accounts, family-managed profiles, concurrent reciprocal likes, changing decisions, unmatch/rematch, blocks, suspensions, restrictions and admin actions.
- Test all RLS and Storage policies with distinct user accounts and admin roles.
- Perform Android internal and closed Play testing before production rollout.
- Do not call the service production-ready until security, privacy, backups/restore, deletion, operations and release checks pass.

## Environment and budget guardrails

- Local: synthetic fixtures only.
- Staging: test accounts and synthetic data, not production profiles.
- Production: real users, private photos and conversations.
- Keep Supabase Free for local development/initial closed pilot only. A public production service needs a plan with adequate uptime, backups/restore, storage, egress and Realtime capacity; verify current provider pricing and limits before choosing it.
- ₹2,000 is a planning constraint, not a confirmed total cost. Play Console registration, domain, production hosting, backups, email and ongoing operations may be additional.
- Compress images, cap photo count and paginate feeds. Monitor actual usage.

## Release checklist

- [ ] Staging migration and rollback review completed.
- [ ] RLS tests cover regular user, family owner, moderator, support admin and super admin.
- [ ] One-sided likes are not exposed or notified to the other user.
- [ ] Mutual match is atomic; unmatch blocks chat; rematch creates a new conversation.
- [ ] Admin chat access always records reason, actor and timestamp.
- [ ] User restrictions are enforced server-side.
- [ ] Photo access, account deletion and retention cleanup are tested.
- [ ] Backups and restore have been exercised.
- [ ] Privacy notice and user disclosure cover moderation chat access.
- [ ] Signed Android release has passed internal/closed testing.
