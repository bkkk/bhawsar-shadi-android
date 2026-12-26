# Bhawsar Shadi Admin Console

Next.js admin console backed by Supabase Auth and role-checked PostgreSQL RPCs.

## Local setup
1. Install Node.js 20.9+.
2. Copy `.env.example` to `.env.local`.
3. Add the Supabase project URL and publishable key.
4. Run `npm install`, then `npm run dev`.

Only the public publishable key belongs in this browser application. Never use a Supabase service-role/secret key in Next.js client code or expose it to the browser.

## Authentication and authorization
- Sign in with an existing Supabase Auth email/password account.
- The UI checks the authenticated user against `has_admin_role`.
- All data reads and writes go through SECURITY DEFINER RPCs which independently check role and ownership and require a reason for privileged actions.
- Support Admin cannot inspect swipe decisions, reports, photo moderation or chat content.
- Moderator and Super Admin can open chat only with a reason; `admin_get_chat_messages` writes the audit event before returning messages.
- Super Admin manages admin roles and platform settings.

## Bootstrap the first Super Admin
Create the first user through the Android email signup flow or Supabase Auth dashboard. Find the new user's UUID in Supabase Dashboard > Authentication > Users, then run the SQL from `production/BOOTSTRAP_FIRST_SUPER_ADMIN.md` in the SQL Editor. Never enable open self-registration for admin roles.

## Remaining production work
Use HTTPS deployment, set the environment variables in the hosting provider, configure the Android redirect URL and Email/Google providers, and add MFA/strong account protection for administrators. This console has no service-role key. Test role separation and audit behavior on staging before production.
