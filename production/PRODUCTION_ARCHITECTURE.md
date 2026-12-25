# Bhawsar Shadi — production architecture

**Status:** target production architecture / implementation baseline. This document is not proof of a deployed or security-certified production system.

## 1. Product invariants

1. An account can manage its own adult matrimonial profile or profiles for adult family members.
2. Discovery is card-based. The first card surface shows a primary approved photo and a small set of public fields; expanded detail contains the rest of the approved matrimonial profile.
3. A decision is always the latest decision for a directed profile pair: \`interested\` or \`uninterested\`. A user can change either decision at any time.
4. A one-sided decision is private. It must not create an inbox item, notification, or client-readable record for the other profile.
5. A match exists only while both directed decisions are \`interested\`.
6. Chat is enabled only for the conversation belonging to an active mutual match.
7. Withdrawing interest after a match ends that match and immediately disables chat for both users. Message history is retained for the configured moderation-retention period; it is not shown to either party after the match ends. A later mutual re-like creates a new match and a new conversation, not a reopening of the previous conversation.
8. Admin chat access is a privileged moderation action, not a normal client query. Every admin read must require a reason and create an immutable audit event.
9. No mobile or browser client receives the Supabase service-role key or other server secret.

## 2. System context

\`\`\`mermaid
flowchart TB
  Android[Android app\nKotlin + Jetpack Compose]
  Admin[Admin console\nNext.js web]
  Auth[Supabase Auth]
  DB[(Supabase PostgreSQL\nRLS + RPC)]
  Storage[Private Supabase Storage]
  Realtime[Supabase Realtime]
  Edge[Supabase Edge Functions]
  FCM[Firebase Cloud Messaging]
  Logs[Audit + operational logs]
  Android --> Auth
  Android --> DB
  Android --> Storage
  Android <--> Realtime
  Admin --> Auth
  Admin --> DB
  Admin --> Edge
  Edge --> DB
  Edge --> Storage
  Edge --> FCM
  DB --> Logs
  Edge --> Logs
\`\`\`

## 3. Runtime components

### Android application
- Kotlin, Jetpack Compose, Material 3, Navigation Compose.
- MVVM: screen -> ViewModel -> domain use case -> repository -> Supabase adapter.
- Coroutines/Flow for asynchronous work and Realtime subscriptions.
- Supabase Kotlin SDK modules: Auth, PostgREST, Storage, Realtime and Functions as needed.
- Local preferences store only non-sensitive UI state. Do not persist contact details, private chats or admin data in an unencrypted cache.
- Build-time configuration injects project URL and publishable key. The publishable key is not a secret; RLS is the access boundary.

### Admin console
- Separate web application; admin access is not a hidden route in the Android app.
- Admins sign in through Supabase Auth and are authorized by server-checked rows in \`admin_users\`.
- Screens: Overview, Profiles, Swipes, Matches, Conversations, Reports, Photos, Restrictions, Admin users, Audit log and Platform settings.
- All privileged work uses role-gated RPCs or Edge Functions. Do not give the browser a service-role key and do not grant direct table-wide reads.
- Roles: \`super_admin\`, \`moderator\`, \`support_admin\`. Super Admin manages admins/settings; Moderator handles safety and matching oversight; Support Admin handles profile/account support with no unrestricted chat access.

### Supabase backend
- PostgreSQL is the source of truth for profiles, preferences, swipes, matches, conversations, messages, reports, restrictions and audit records.
- RLS protects every user-facing table.
- Transactional RPCs enforce swipes, reciprocal matching, unmatching and messaging.
- Private Storage bucket stores photos. Profile photo metadata and approval state are stored separately; serve signed URLs only after authorization.
- Realtime is enabled only for chat/message events and user-owned notifications, with RLS still enforced.
- Edge Functions handle FCM delivery, account deletion and workflows requiring service credentials.

### Notifications
- One-sided likes generate no notification.
- A mutual match generates notifications to both participants.
- Ending a match sends a neutral “match ended” update; it does not expose private swipe history.
- New-message notifications are sent server-side. Do not send message bodies in push payloads.
- FCM credentials remain in Edge Function secrets.

## 4. Core data model

| Entity | Purpose | Visibility |
|---|---|---|
| profiles / profile_private | Matrimonial profile and private contact/identity data | Owner; approved public-safe fields through discovery RPC; admin by role |
| partner_preferences | Match criteria | Owning account only; backend matching function |
| profile_photos | Private photo metadata, visibility and moderation status | Owner and authorized viewers; moderation by admin |
| swipes | Current directed decision for each profile pair | Private to the acting account; admin reporting RPC only |
| matches | Historical match lifecycle and current active match | Both matched participants while active; admin role |
| conversations / messages | Chat for one specific match lifecycle | Participants only while match is active; audited admin read |
| blocks / reports | User safety actions | Reporter/blocker; moderators through role-gated RPC |
| user_restrictions | Per-profile action and usage limits | Admin only |
| admin_users | Admin identity and role | Admin-only function checks |
| moderation_actions | Safety actions and their reasons | Admin-only |
| admin_audit_logs | Append-only record of privileged reads and writes | Super Admin and authorized auditors |
| platform_settings | Registration/discovery and operational policy | Admin-only |

## 5. Transactional matching rules

The Android client calls one RPC, \`record_swipe(profile_id, target_profile_id, decision)\`. It cannot insert or query the \`swipes\` table directly.

- Validate account ownership, active profiles, age-eligible profiles, restrictions and both-way blocks.
- Lock the two profile rows in deterministic order to avoid concurrent double-match races.
- Upsert the current directed decision.
- On \`uninterested\`, end any active match and make that match's conversation inaccessible to participants.
- On \`interested\`, check the other direction. If it is also interested, create one active match and a fresh conversation atomically.
- Do not create an inbox event for a one-sided decision.
- Use a partial unique index to allow only one active match for a profile pair while retaining ended match history.
- Do not reuse old conversations after a rematch.

## 6. Admin moderation and access control

### Required controls
- Profile list/search, manual profile creation for an existing Auth account, edit/verify/hide/suspend/block.
- Read-only swipe overview: who expressed interest in whom, their current decision, and timestamps.
- Match list with participant identities, status and history.
- Conversation list and audited message review, without the admin being a participant.
- Report queue, photo review, restriction controls, account actions and audit log.
- Per-profile limits: daily swipe count, daily message count, maximum concurrent active matches, discovery/like/chat switches, expiry and reason.

### Chat access protocol
- No blanket admin SELECT policy on \`messages\`.
- \`admin_get_chat_messages\` checks an active moderator/super-admin role and a non-empty case reason, writes an audit event, then returns the requested message page.
- Support Admin cannot invoke chat-reading RPCs.
- Audit logs include admin ID, action, target, reason, timestamp and safe metadata. Logs must not store message bodies or secrets.
- Users must be told clearly in the privacy notice and in-app safety disclosure that authorized moderators may review chats for abuse/safety investigations. Define and publish the retention period before launch.

### Bootstrap
- Create the first Super Admin manually in the Supabase SQL editor after the admin has an Auth account. Never ship a public “make me admin” flow.
- Subsequent role changes use Super Admin-only RPCs and are audited.

## 7. Security boundaries

- RLS is enabled and tested for every exposed table.
- No direct client SELECT on private swipe data.
- No direct client INSERT/UPDATE/DELETE on matches or conversations.
- Messages can be sent only through a transactional RPC that checks active match, membership, blocks and restrictions.
- Admin reads are separate RPCs with role checks and audit trails.
- Use allow-list discovery RPC results; do not query the full \`profiles\` row for discovery.
- Keep contact details and exact DOB out of discovery responses.
- Enforce adult-only profiles server-side; do not trust client age fields.
- Validate MIME type, byte size, ownership and moderation state for photos.
- Add rate limiting for auth, swipes, messages, reports and profile creation.
- Use least-privilege roles and separate production/staging projects.
- Use TLS, secret rotation, database backups, tested restore procedures and operational alerting.

## 8. Environment strategy

| Environment | Purpose | Data |
|---|---|---|
| local | Developer testing / Supabase CLI | Synthetic fixtures only |
| staging | QA, RLS tests, moderator training | Synthetic or explicitly consented test data |
| production | Real users | Real profiles, private photos and chats |

Do not promote staging data into production. Apply migrations through reviewed Git commits and CI; do not manually edit production schema except documented emergency recovery.

### Production services
- Supabase production project in a region selected for latency, data residency and contractual requirements.
- Firebase project for Android FCM.
- GitHub repository and Actions for lint, unit tests, SQL checks and signed build pipeline.
- Admin web hosting (e.g. Vercel or equivalent) with environment-scoped secrets.
- Domain, transactional email sender, privacy/terms pages and support contact.
- Play Console for internal, closed and production testing tracks.

Supabase Free is suitable for development and a small closed pilot only. Before public launch, select a paid plan with backups/restore support sized to actual users, photos, Realtime usage and egress. Confirm current provider quotas and pricing at deployment time.

## 9. Release gates

1. Apply migrations to a disposable staging project and run SQL lint/tests.
2. Test two unrelated users, two family profiles under one account, two simultaneous likes, changed decisions, unmatch/rematch, block, suspended account and expired restrictions.
3. Verify a user cannot inspect another user's swipe, private profile fields, unapproved/private photo, ended chat or notification.
4. Verify Moderator can inspect a chat only with a reason and creates an audit event; Support Admin is denied; regular users are denied.
5. Verify admin suspension immediately prevents discovery, swiping and messaging.
6. Test account deletion including Auth, profile rows, Storage objects, FCM tokens and dependent audit/retention handling.
7. Exercise backup restore, incident response, export/deletion requests, privacy policy and Google Play Data safety disclosures.
8. Run internal and closed Play testing before public release.

## 10. Known decisions / configuration still required

- Community registration policy (open, invite/approval, or Bhawsar-only) is deliberately a configurable policy, not hard-coded, because final eligibility rules have not yet been confirmed.
- Publish exact admin chat-retention duration and legal/privacy copy before real users join.
- Confirm whether profile owners may delegate family-profile management to more than one account.
- Confirm production hosting budget and support/operational ownership.
