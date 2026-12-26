# Bhawsar Shadi Admin Console — Vercel Deployment

**Current status:** The Next.js admin console and its GitHub Actions build are prepared. It has not been deployed because no Vercel project/account is connected yet.

## 1. Import the repository

1. Sign in to Vercel using the organization/account that should own the admin service.
2. Choose **Add New → Project** and import bkkk/bhawsar-shadi-android.
3. Set **Root Directory** to admin-web (not the repository root).
4. Framework preset: **Next.js**.
5. Install command: npm install.
6. Build command: npm run build.
7. Output directory: leave the Next.js default.

## 2. Set environment variables

Add these in Vercel → Project → Settings → Environment Variables:

| Name | Value |
|---|---|
| NEXT_PUBLIC_SUPABASE_URL | https://skpllabqjtapfooeygsk.supabase.co |
| NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY | The Supabase project's public publishable key |

Add the values to Production and Preview only when Preview is connected to an appropriate test backend. For now, do not point a public Preview deployment at production data unless you intend it.

**Never add** SUPABASE_SERVICE_ROLE_KEY, database passwords, OAuth client secrets or FCM service-account keys to this Next.js app. The browser console uses the publishable key and role-checked RPCs only.

## 3. Deploy and configure Supabase Auth

1. Deploy the project from Vercel.
2. Copy the actual HTTPS production domain assigned by Vercel.
3. In Supabase Dashboard → Authentication → URL Configuration:
   - Set **Site URL** to the production admin-console URL.
   - Add that exact HTTPS URL to the redirect allow-list.
   - Keep bhawsarshadi://login-callback in the allow-list for Android PKCE sign-in.
4. Test email/password sign-in with an existing administrator account.

Do not create an open admin-registration flow. The first Super Admin must be bootstrapped manually for a verified existing Auth user using production/BOOTSTRAP_FIRST_SUPER_ADMIN.md.

## 4. Verify authorization before inviting moderators

- Confirm a non-admin account is denied at sign-in and by direct RPC calls.
- Confirm Support Admin cannot inspect swipe decisions, report/photo moderation or chat content.
- Confirm Moderator can process moderation tasks but cannot manage admin roles/platform settings.
- Confirm chat review requires a case/reason on every request and creates an audit record.
- Confirm Super Admin can manage roles and settings.
- Verify audit logs and browser network requests; no service-role credential must appear in browser assets.

## 5. Production domain and operations

Before public launch:
- Connect a custom HTTPS domain and configure DNS.
- Configure MFA/strong authentication for every administrator where supported.
- Decide who receives privacy, grievance and support requests and publish those contact details.
- Set Vercel deployment protection/access rules for Preview deployments.
- Review Vercel and Supabase billing/limits and define uptime, backup and incident procedures.
- Use a separate Supabase staging project for Preview deployments and automated testing.

## Build status

The admin console passed its GitHub Actions typecheck/Next.js production build on 26 December 2026 (workflow run #6). This is a build check, not a live deployment or an authorization acceptance test.
