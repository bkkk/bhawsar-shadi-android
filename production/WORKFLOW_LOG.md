# Bhawsar Shadi — Workflow / Change Log

This is the chronological engineering and owner-action log for product design, architecture, implementation, cloud setup, CI, security, testing and release work. New work must be appended here and summarized in [PROJECT_DASHBOARD.md](../PROJECT_DASHBOARD.md).

## 26 December 2026 — Project dashboard and cloud connection verification

### Verified connections
- GitHub MCP is available; repository `bkkk/bhawsar-shadi-android` is accessible with push/admin permissions.
- Supabase MCP is available; project `bhawsar-shadi` (`skpllabqjtapfooeygsk`) is `ACTIVE_HEALTHY` in Mumbai.
- Vercel MCP is available. Team `Bhawsar Shadi` was discovered on the Hobby plan.
- No Google Cloud management MCP tools are available in this ChatGPT connection.
- Firebase plugin search returned Firebase as available but not installed; no Firebase MCP tools are exposed.

### Vercel deployment attempt
- Attempted to create/link Vercel project `bhawsar-shadi-admin` to GitHub repository `bkkk/bhawsar-shadi-android`, root directory `admin-web`.
- Vercel rejected the request: GitHub integration must first be installed/authorized.
- No Vercel project or deployment was created by this attempt.
- Next owner action: install Vercel's GitHub integration for this repository, then retry. Do not claim the admin console is deployed until a production URL is returned and sign-in is tested.

### Google OAuth setup state
- Owner reports creating a Google Cloud project through the mobile Google Cloud Console.
- This is an owner-reported state only; the project ID and OAuth client have not been independently inspected through Google Cloud MCP.
- Still required: configure Google Auth Platform consent screen and test user; create a Web application OAuth client; add Supabase callback URI; enable Google provider in Supabase; add Android deep-link URI to Supabase allow-list; test browser OAuth PKCE end-to-end.
- Existing Android implementation is browser-based Supabase OAuth + PKCE. Use Web OAuth client, not Android client, for this current flow.
- Never put Google Client Secret in Android, GitHub, Vercel public variables or chat.

### Supabase verification
- Project status: `ACTIVE_HEALTHY`, PostgreSQL 17, Mumbai region.
- Migration history returned 28 entries, 27 unique migration files (migration `20261226001900_secure_photo_registration_and_settings` appears twice idempotently).
- Only deployed Edge Function: authenticated `delete-account` (JWT verification enabled).
- Current security advisor returned:
  - 30 authenticated-callable SECURITY DEFINER functions.
  - 6 RLS-enabled tables without direct policies: admin_audit_logs, admin_users, moderation_actions, platform_settings, swipes, user_restrictions. These are intentionally accessed through privileged RPCs where applicable; verify expected direct-client denial.
  - Leaked-password protection disabled on the Free plan.
- These findings are not proof of an exploit, but each exposed RPC requires role/ownership tests. Do not indiscriminately revoke EXECUTE from required app functions.
- No critical advisor issue was included in the returned security findings; this is not a production security certification.

### Existing implementation baseline carried forward
- Android Kotlin/Jetpack Compose member app; latest known debug build #62 passed GitHub Actions. Debug APK is not a Play Store release and device tests remain pending.
- Admin Next.js console build/typecheck previously passed GitHub Actions; live Vercel deployment pending.
- First Super Admin bootstrap completed previously; never rerun one-time bootstrap.
- Bhawsar-only registration and discovery policies configured.
- Private profile photo bucket and owner-bound storage/RPC policies exist.
- Matching, messaging, moderation, reporting, blocking, family-managed adult profiles, profile editing and partner preferences implemented in source/database; multi-account acceptance testing remains outstanding.
- Staging environment has not been created because branch/project cost needs owner review.
- FCM, retention cleanup, backups/restore, legal sign-off, signed release and Play closed testing remain outstanding.

## Change-log rules
For every future update, record:
1. Date and area.
2. What changed (files, migrations, cloud settings, workflows).
3. Why it changed / decision.
4. CI or runtime evidence (link/run ID).
5. Security, privacy and cost impact.
6. Remaining blockers and owner actions.

Never record secrets, passwords, OAuth client secrets, private keys, service-role keys or identifiable member records in this log.

### Dashboard documentation committed
- Added root `PROJECT_DASHBOARD.md` as the current status overview.
- Added this `production/WORKFLOW_LOG.md` as the dated engineering/change history.
- Updated `production/README.md` to link both tracking documents.
- Dashboard commit: `a514fd0a6f274566e5f0e284889631fa4fe07823`.
- Workflow log commit: `a0c79b87adb0f7d26c2e2fbbdb4b113f2a221282`.
- Production README link commit: `b85f2f4bbdfe5cc4c58eefe4d1e2a44a702feab7`.

## 26 December 2026 — Vercel GitHub integration connected; admin deployment started
- After the owner installed/authorized Vercel's GitHub integration, repository linking succeeded.
- Created Vercel project `bhawsar-shadi-admin`, project id `prj_Fo3kwjcmO155H0C6cjYOllsJG9n2`, team `Bhawsar Shadi`, repository `bkkk/bhawsar-shadi-android`, root directory `admin-web`.
- Added production-only `NEXT_PUBLIC_SUPABASE_URL` and `NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY` variables using the project's public publishable key. No service-role key or secret was added.
- Triggered production redeployment from main commit `c9c80c78465b27c12065f7d76eeeca9332547a84`.
- Latest status lookup: `BUILDING`; deployment URL: https://bhawsar-shadi-admin-o6isy3909-bhawsar-shadi.vercel.app. Do not mark deployed/ready until Vercel reports READY and the admin sign-in test passes.

## 26 December 2026 — Google Cloud MFA access gate
- Owner shared screenshots showing Google Cloud project selector `Bhawsar Shadi` and message “Google Cloud access blocked” requiring 2-Step Verification (MFA).
- Guidance: enable 2-Step Verification on the same Google account, allow a few minutes for propagation, refresh Cloud Console.
- This is an account access requirement; OAuth credentials and Supabase Google provider setup remain pending.


## 26 December 2026 — Admin console is live; push provider decision

### Vercel completion
- Production deployment `dpl_Hh9iwNvzS7oF39BYGKT3SiJXNghC` reached `READY`.
- Stable production URL: https://bhawsar-shadi-admin.vercel.app
- Live fetch returned HTTP 200 and the expected administrator sign-in form.
- Production env vars confirmed present: `NEXT_PUBLIC_SUPABASE_URL`, `NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY`; no service-role key.
- Changed Vercel SSO protection to **Preview only** so invited Supabase administrators can reach production login without joining the Vercel team. Preview deployments remain protected. Application access continues to be checked through Supabase authentication and `has_admin_role`.
- Owner must test sign-in with the existing Super Admin account. Deployment readiness does not itself prove authentication works.

### Google OAuth state
- Owner screenshots confirm Google Cloud project `Bhawsar Shadi`, project ID `bhawsar-shadi`, project number `327834788670`.
- Google Auth Platform OAuth branding configured; External audience/Testing mode shown.
- Web application OAuth client `Bhawsar Shadi Supabase OAuth` created with Supabase callback URI.
- Owner explicitly instructed us to keep the existing client unchanged. No client secret or credential JSON value has been written into GitHub docs, Vercel variables, or this workflow.
- Remaining manual Supabase tasks: enable Google provider using the existing Web client ID/secret, add `bhawsarshadi://login-callback` as an Additional Redirect URL, and test on Android APK. Add the owner's Google account to OAuth Test users while app remains in Testing.

### Notification provider investigation
- Looked for OneSignal and Pushwoosh ChatGPT plugins; none were available in the plugin directory results.
- Official OneSignal Android setup requires both an FCM service-account private key and Android Firebase config file. AWS SNS Android push setup also requires FCM credentials.
- Decision: do not add another notification vendor. Keep native Firebase Cloud Messaging as the Android transport and complete Firebase configuration manually in Firebase Console. Installing the Firebase ChatGPT plugin is optional and not a project prerequisite.
- Google Cloud project has been created; Firebase app registration, `google-services.json`, service-account credentials, Android client integration and server-side sender remain pending.
- Live aggregate counts checked: 1 Auth account, 1 active admin, 0 profiles, 0 matches, 0 messages, 0 device tokens.

### Remaining acceptance tasks
- Owner: enable Google provider in Supabase and add Android and Vercel redirect URLs.
- Owner: sign into the production admin console with the existing Super Admin account.
- Owner: register the Android app in Firebase Console and obtain the FCM configuration files/credentials.
- Engineering: implement FCM token lifecycle + trusted server sender only after credentials are supplied through the appropriate secure consoles.
- Engineering/owner: two-account security tests, staging, retention policy, privacy/legal approval and signed release remain outstanding.


## 26 December 2026 — Admin password recovery localhost redirect fix
- Root cause: password recovery used `window.location.origin` for the Supabase `redirectTo`; when the request was made from the local dev server, the emailed recovery link returned to `http://localhost:3000`.
- Updated `admin-web/app/page.tsx` to use the stable production redirect `https://bhawsar-shadi-admin.vercel.app/?mode=reset`.
- Commit: `6e617369ae88438bcca1ab3f8da7a1283be0c583`.
- Vercel production deployment `dpl_9MUkBizTnCag9VNPBWwtsJBYZ6Cx` reached **READY** on the stable production alias.
- Owner action: set Supabase Auth Site URL to `https://bhawsar-shadi-admin.vercel.app` and add `https://bhawsar-shadi-admin.vercel.app/**` to allowed Redirect URLs. Resend the recovery email from the production dashboard; old emails retain the old localhost redirect.
- End-to-end email click and password update must still be verified by the owner. No account password, admin role, or OAuth secret was changed.


## 26 December 2026 — Android debug APK made available for controlled QA
- GitHub Android debug build #62 passed; run: https://github.com/bkkk/bhawsar-shadi-android/actions/runs/51915336279
- Artifact `bhawsar-shadi-debug-apk` contains `app-debug.apk` (16,833,883 bytes). APK config in source: applicationId `com.bhawsarshadi.app`, versionName `0.3.0`, versionCode `3`, minSdk `26` (Android 8.0+).
- This artifact is for internal/multi-device QA only; it is a debug-signed APK, not a production release. Artifact retention expires 9 January 2027.
- Live project baseline: ACTIVE_HEALTHY; 1 Auth account (admin), 0 member profiles, 0 matches, 0 messages, 0 device tokens.
- New member signup requests email confirmation. The hosted built-in Auth email sender recently returned `429 over_email_send_rate_limit`; multi-device signup must use custom SMTP or confirmed synthetic test accounts provisioned through Auth administration. Keep confirmation enabled for production.
- Remaining before pilot/release: Google provider/redirect QA, multiple confirmed member accounts, end-to-end profile and moderation/match/chat tests, role/RPC security review, FCM if needed, staging, privacy/terms/grievance approval, retention/backups, signed release APK/AAB and Play closed testing.
