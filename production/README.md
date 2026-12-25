# Bhawsar Shadi — implementation entry point

## Current MVP architecture

The approved MVP architecture is documented in [SUPABASE_MVP_IMPLEMENTATION.md](./SUPABASE_MVP_IMPLEMENTATION.md).

- Android: Kotlin + Jetpack Compose
- Authentication: Supabase Auth (email and Google)
- Database: Supabase PostgreSQL
- Photos: private Supabase Storage
- Matching and transactional actions: PostgreSQL RPC / Supabase Edge Functions
- Chat: Supabase Realtime, only after an accepted interest
- Push: Firebase Cloud Messaging through a trusted server-side function
- Initial pilot: approximately 400 profiles
- Initial budget: ₹2,000; use free tiers during development and closed pilot

## Database migrations

Apply the SQL files in ../supabase/migrations/ in timestamp order:

1. 20261225000100_initial_schema.sql
2. 20261225000200_interest_rpcs.sql
3. 20261225000300_photo_safety_and_chat_blocking.sql

The schema separates private contact details from discoverable profile fields, supports accounts managing profiles for family members, and enables Row Level Security.

## Legacy AWS/NestJS starter

The production/backend folder contains an earlier AWS/NestJS exploration. It is **not the selected MVP backend** and should not be deployed alongside Supabase for the first release. Retain it only as a possible future migration reference.

## Before any public launch

- Connect and configure a Supabase project.
- Configure Google OAuth and email sign-in.
- Apply and test all migrations with multiple real test accounts.
- Complete server-side discovery and two-way matching RPCs.
- Complete FCM delivery using server-side credentials.
- Complete account deletion including Storage object cleanup.
- Test profile/photo privacy, blocks, reports, chat authorization and RLS.
- Add privacy policy, terms, community guidelines and Google Play Data safety disclosures.
- Run a closed pilot and review Supabase storage/egress limits.

Never commit Supabase service-role keys, database passwords, FCM service-account credentials, OAuth client secrets, production tokens or real user data.
