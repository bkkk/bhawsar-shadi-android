# Bhawsar Shadi — implementation entry point

## Production architecture

Read [Production Architecture](./PRODUCTION_ARCHITECTURE.md) for the system boundary, roles, data model, privacy rules, environments and release gates.

## Selected technology

- Android: Kotlin + Jetpack Compose
- Authentication: Supabase Auth (email and Google)
- Database/API: Supabase PostgreSQL, RLS and transactional RPC
- Photos: private Supabase Storage
- Chat: Supabase Realtime, only for active mutual matches
- Server operations: Supabase Edge Functions
- Push: Firebase Cloud Messaging from trusted server-side code
- Admin: separate Next.js web console
- Source/CI: GitHub and GitHub Actions

## Repository areas

- android/ — native Android Compose starter (currently demo/local state, not connected to Supabase).
- admin-web/ — admin console requirements and backend contract (UI not built yet).
- supabase/migrations/ — database schema and RPC migrations.
- production/ — architecture and implementation plan.
- production/backend/ — legacy AWS/NestJS exploration only; do not deploy in parallel.

## Database migrations

Apply to a staging Supabase project, in order, only after review:

1. 20261225000100_initial_schema.sql
2. 20261225000200_interest_rpcs.sql (legacy functions; retired by 007)
3. 20261225000300_photo_safety_and_chat_blocking.sql
4. 20261225000400_mutual_swipes_and_moderation.sql
5. 20261225000500_safe_discovery_and_profile_apis.sql
6. 20261225000600_admin_operations.sql
7. 20261225000700_retire_legacy_interest_flow.sql
8. 20261225000800_match_reads_and_policy_hardening.sql
9. 20261225000900_block_and_suspension_chat_safety.sql

No migration has been applied to a live Supabase project in this repository workflow. Validate SQL, permissions, RLS and migration rollback on staging first.

## Important product behaviour

- A one-sided like is private and does not create an incoming request or notification.
- Only reciprocal current “Interested” decisions create a match.
- Users may change Interested ↔ Uninterested.
- Withdrawing interest ends the active match and blocks participant chat.
- A later reciprocal like creates a new match and conversation.
- Moderator/Super Admin chat review requires a reason and creates an audit log.
- Discovery policy is not configured until an administrator chooses the intended community policy.

## Never commit secrets

Never commit Supabase service-role keys, database passwords, FCM service-account credentials, OAuth client secrets, production tokens or real profile/chat data. Only Supabase URL and publishable key may be included in Android runtime configuration; RLS remains mandatory.

## Current status

This is a starter and architecture implementation, not a released production app. Android live backend integration, the admin web UI, Edge Functions, FCM delivery, deletion/retention workflows, staging validation, security testing and Play Store release remain outstanding.
