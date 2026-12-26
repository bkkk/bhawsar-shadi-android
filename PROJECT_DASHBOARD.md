# Bhawsar Shadi — Project Dashboard

**Last verified:** 26 December 2026 (Asia/Kolkata)  
**Repository:** https://github.com/bkkk/bhawsar-shadi-android  
**Default branch:** `main`  
**Pilot target:** Closed Bhawsar-community pilot, approximately 400 profiles  
**Current release posture:** Implementation in progress — **not ready for public launch**

> This dashboard is the project status source of truth. Each implementation, configuration change, decision, test result, blocker and owner action must be recorded in `production/WORKFLOW_LOG.md` and reflected here.

## Executive status

| Area | Status | Verified position |
|---|---|---|
| Android application | Build passed; device QA pending | Latest known debug APK build #62 passed; debug only, not Play Store signed |
| GitHub source / CI | Connected | Repository accessible through GitHub MCP |
| Supabase backend | Connected / healthy | Project `bhawsar-shadi`, Mumbai, PostgreSQL 17, ACTIVE_HEALTHY |
| Database migrations | Applied | 28 history rows; 27 unique migration files (migration 019 recorded twice) |
| Bhawsar-only policy | Configured | Registration and discovery policy set to `bhawsar_only` |
| Admin bootstrap | Complete | First Super Admin bootstrap completed; do not rerun |
| Admin web console | Build passed; deployment blocked | Vercel team exists, but Vercel GitHub integration must be installed before repo import |
| Google sign-in | Owner setup in progress | Owner reports Google Cloud project created; Web OAuth client and Supabase provider setup not yet verified |
| Firebase / FCM | Not connected | Firebase MCP/plugin not installed; FCM code and server sender not implemented |
| Staging | Not created | No staging project/branch; branch creation cost approval not completed |
| Security acceptance | Incomplete | 30 authenticated-callable SECURITY DEFINER functions remain flagged; two-account role tests outstanding |
| Privacy / legal / safety | Draft only | Contact details, retention policy and legal review outstanding |
| Play Store release | Not started | Release signing, AAB and closed testing outstanding |

## Live service connections

### GitHub
- MCP: **Available**
- Repository: `bkkk/bhawsar-shadi-android`
- Default branch: `main`
- Repository access includes push/admin permissions.

### Supabase
- MCP: **Available**
- Project: `bhawsar-shadi`
- Project ref: `skpllabqjtapfooeygsk`
- Region: `ap-south-1` (Mumbai)
- Status: `ACTIVE_HEALTHY`
- Dashboard: https://supabase.com/dashboard/project/skpllabqjtapfooeygsk
- Active Edge Functions: authenticated `delete-account` only.
- Current database contains no pilot profiles/matches/messages in the last recorded baseline; re-check counts before onboarding.

### Vercel
- MCP: **Available**
- Team found: `Bhawsar Shadi` (Hobby plan)
- No Vercel project named for this app was found.
- Attempted repository-linked project creation for `admin-web`; Vercel rejected it because the **Vercel GitHub integration is not installed**.
- Required: install/authorize Vercel's GitHub integration for `bkkk/bhawsar-shadi-android`, then retry linking the repository with root directory `admin-web`.
- Do not add service-role keys or private credentials to Vercel browser environment variables.

### Google Cloud / Google OAuth
- Google Cloud Console project: owner reports it has now been created; exact project ID and OAuth client have not been verified through an MCP connector.
- Google Cloud management MCP: **Not available in this ChatGPT connection**.
- Required manual work:
  1. Google Auth Platform → Branding/Audience; app name Bhawsar Shadi, audience External; add owner account as test user while in Testing.
  2. Clients → Create client → Web application.
  3. Authorized redirect URI: `https://skpllabqjtapfooeygsk.supabase.co/auth/v1/callback` (confirm exact value on Supabase Google provider page).
  4. Enter Web Client ID and Client Secret in Supabase → Authentication → Sign In / Providers → Google.
  5. Add `bhawsarshadi://login-callback` to Supabase Auth → URL Configuration → Additional Redirect URLs.
  6. Never paste the Client Secret into chat, Android code, GitHub or public environment variables.
- Detailed guide: [GOOGLE_AUTH_SETUP.md](GOOGLE_AUTH_SETUP.md)

### Firebase / FCM
- Firebase connector/plugin: **Not installed / no Firebase MCP tools available**.
- Owner action: connect Firebase app through ChatGPT Settings → Apps if available.
- Manual fallback: create/select Firebase project, add Android app package `com.bhawsarshadi.app`, download `google-services.json` into `android/app/` locally, then configure trusted server credentials only in Supabase Edge Function secrets.
- FCM app code and trusted server sender remain unimplemented.
- Guide: [FIREBASE_FCM_SETUP.md](FIREBASE_FCM_SETUP.md)

## Product implementation snapshot

### Android member experience
- Email/password authentication and browser-based Google OAuth code path (Google provider setup pending).
- Adult self/family-managed profiles with explicit family consent.
- Profile editor and partner preferences.
- Two-way preference filtering (age, height, gender, marital status, community/sub-community, location, education, occupation and income).
- Search by name/keyword, age and city; paginated discovery.
- Interested / Uninterested decisions; one-sided likes private; mutual match required for chat.
- Private photo upload/management, moderation state, visibility and signed previews.
- Report, block, hide-from-discovery and typed account deletion.
- Realtime chat subscriptions; physical two-account/device tests outstanding.

### Admin experience
- Next.js admin console in `admin-web/`.
- Profile, swipe, match, conversation, report, photo moderation, restrictions, admin roles, audit and settings areas.
- Support Admin is restricted from chat content; Moderator/Super Admin chat access is reason-bound and audited.
- First Super Admin exists and can sign in after deployment.
- Latest known admin CI passed; Vercel deployment not completed.

## Database and security snapshot

- 28 migration history rows; 27 unique migration files.
- Six SECURITY DEFINER authorization helper implementations moved into a non-exposed `private` schema; public wrappers are SECURITY INVOKER.
- Current Supabase security advisor: **30** authenticated-callable SECURITY DEFINER functions flagged; six RLS-enabled internal tables with no direct policies (direct client access is denied by default); leaked-password protection disabled on Free plan.
- No critical advisor issue was returned in the previous verified snapshot. This is **not** a security certification.
- Set Auth password minimum length to at least 8 and require upper/lower/digit/symbol in Supabase Auth settings as a Free-plan mitigation.
- Perform role-by-role and ownership testing before onboarding users; do not blindly revoke required application RPCs.

## Immediate next actions

| Priority | Action | Owner | Exit evidence |
|---|---|---|---|
| P0 | Install Vercel GitHub integration for the repository | Owner | Vercel can import repo |
| P0 | Create Web OAuth client and configure Google in Supabase | Owner | Google browser sign-in returns to app and Auth user appears |
| P0 | Add Android deep-link redirect allow-list in Supabase | Owner | `bhawsarshadi://login-callback` saved |
| P1 | Connect Firebase and add Android app | Owner | Firebase app registered; config file available locally |
| P1 | Implement FCM token lifecycle and trusted Edge Function sender | Engineering | Token registration and test push verified |
| P1 | Create staging backend / branch after cost review | Owner + Engineering | Separate test environment exists |
| P1 | Create two independent test users and moderator/support test accounts | Owner | Role matrix can be executed |
| P1 | Test all 30 flagged SECURITY DEFINER RPCs for ownership/role enforcement | Engineering | Test evidence and remediation list |
| P1 | Set password policy and decide retention period | Owner | Auth settings and retention decision documented |
| P2 | Complete privacy, terms, community safety and grievance contacts | Owner / legal reviewer | Approved published documents |
| P2 | Physical device QA, signed AAB and Play closed test | Engineering / Owner | Release acceptance checklist passed |

## Cost and safety guardrails
- Current Supabase organization is on Free plan. Do not create paid resources or staging branches without showing the cost and obtaining owner approval.
- Vercel team currently reports Hobby plan; check deployment protections and usage before production use.
- Never commit Supabase service-role keys, database passwords, OAuth Client Secrets, FCM service-account keys or real member data.
- Do not onboard real members until matching, chat authorization, photo privacy, admin roles and account deletion pass on staging.
- Keep the pilot restricted to Bhawsar community registration/discovery as configured.

## Vercel update — 26 December 2026
- Vercel GitHub integration is now authorized sufficiently to link repository `bkkk/bhawsar-shadi-android`.
- Created Vercel project `bhawsar-shadi-admin` (project id `prj_Fo3kwjcmO155H0C6cjYOllsJG9n2`) under team `Bhawsar Shadi`, root directory `admin-web`.
- Added production environment variables `NEXT_PUBLIC_SUPABASE_URL` and `NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY`. No service-role key was used.
- Triggered production deployment from main commit `c9c80c78465b27c12065f7d76eeeca9332547a84`. Latest check: **BUILDING**; deployment is not yet confirmed ready.
- Deployment URL: https://bhawsar-shadi-admin-o6isy3909-bhawsar-shadi.vercel.app
- After READY, test admin sign-in and set Supabase Auth Site URL / redirect allow-list to the confirmed production URL.

## Google Cloud access blocker — 26 December 2026
- Owner screenshots show the selected Google Cloud project named `Bhawsar Shadi` and an access-blocked notice requiring 2-Step Verification (MFA).
- Owner must enable 2-Step Verification on the Google account used for Cloud Console, wait a few minutes, refresh and retry.
- This is an account-security gate, not an OAuth configuration error. No OAuth client or Supabase Google provider has been created/verified yet.


## Verified updates — 26 December 2026 (latest)

### Admin console deployment
- Vercel production deployment is **READY**.
- Production URL: https://bhawsar-shadi-admin.vercel.app
- Live HTTP check: **200 OK**; the page renders the secure administrator sign-in form.
- Production-only environment variables are configured: `NEXT_PUBLIC_SUPABASE_URL` and `NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY`.
- Vercel SSO protection is now set to **Preview only**. Production sign-in is reachable by authorized moderators/support staff who are not Vercel team members. Preview deployments remain Vercel-SSO-protected.
- The app requires an existing Supabase login and checks `has_admin_role` before granting console access. No open admin registration is present.
- The console's login was not tested with the owner credentials; that remains an owner acceptance test.

### Google OAuth client
- Google Cloud project is confirmed by owner screenshots: project name `Bhawsar Shadi`, project ID `bhawsar-shadi`, project number `327834788670`.
- Google Auth Platform branding/OAuth consent configuration was created; audience selected External and Testing mode is active.
- One Web application OAuth client named `Bhawsar Shadi Supabase OAuth` was created and its callback URI was set to the Supabase OAuth callback.
- Owner explicitly chose to keep the existing OAuth client unchanged. No credential values are stored in this repository/dashboard/workflow.
- Supabase Google provider enablement and Android redirect allow-list are **not yet verified**. Complete these directly in Supabase Dashboard; do not paste the Client Secret into chat or commit it.

### Push provider decision
- Firebase ChatGPT plugin installation is **not required** to use Firebase Cloud Messaging.
- Research confirms common push orchestration alternatives do not replace Android's transport: OneSignal requires an FCM service-account private key and Android Firebase config; Amazon SNS also requires FCM credentials for Android. Use native FCM directly through the Firebase/Google consoles to avoid an extra vendor/account and unnecessary integration complexity.
- The Google Cloud project exists, but Firebase project registration, Android app registration, FCM credentials, Android SDK, token registration and server sender are still pending.
- Current live counts: 1 Auth user, 1 active admin, 0 profiles, 0 matches, 0 messages, 0 device tokens.


## Password recovery redirect fix — 26 December 2026
- Fixed the admin password-reset request so its `redirectTo` is always the production URL `https://bhawsar-shadi-admin.vercel.app/?mode=reset`; it no longer derives the redirect from `window.location.origin`, which sent local requests to `localhost:3000`.
- Production Vercel deployment from commit `6e617369ae88438bcca1ab3f8da7a1283be0c583` reached **READY**.
- Owner action: in Supabase Authentication → URL Configuration, set Site URL to `https://bhawsar-shadi-admin.vercel.app` and allow `https://bhawsar-shadi-admin.vercel.app/**`. Then request a fresh reset email from the production dashboard; previously sent links still contain their original localhost redirect.
- Actual email-click and password-update acceptance test remains pending.


## Android multi-device test build — 26 December 2026
- Android debug workflow run #62 completed successfully: https://github.com/bkkk/bhawsar-shadi-android/actions/runs/51915336279
- Artifact: `bhawsar-shadi-debug-apk`, APK `app-debug.apk`, 16,833,883 bytes; versionName `0.3.0`, versionCode `3`, applicationId `com.bhawsarshadi.app`, minSdk 26 (Android 8.0+).
- Download artifact available until 9 January 2027. This is a debug build for controlled QA, not a signed Play Store release.
- Current backend check: 1 Auth account (Super Admin), 0 member profiles, 0 matches, 0 messages and 0 device tokens.
- Multi-device QA can install the APK now. To test matching/chat, create at least two separate confirmed test member accounts; hosted Auth email confirmation currently encounters the built-in email rate limit, so configure custom SMTP or create confirmed synthetic test users through Supabase Auth administration. Do not disable email confirmation for production.
- Google OAuth provider, FCM, staging, device QA, security acceptance, legal approval and signed AAB/Play closed test remain pending.
