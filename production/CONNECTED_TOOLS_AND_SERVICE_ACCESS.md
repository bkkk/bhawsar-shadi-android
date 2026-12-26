# External connections needed for Bhawsar Shadi

## Already connected and used
- GitHub: repository bkkk/bhawsar-shadi-android, source changes and GitHub Actions builds.
- Supabase: project skpllabqjtapfooeygsk, database migrations, security checks, Storage and Auth account administration.

## Connections the owner needs to approve

### 1. Vercel app connection — needed to deploy admin-web

Connect the Vercel app in ChatGPT Settings → Apps (or the app directory). Authorize the Vercel team that should own the deployment, with permissions to:
- Read/import the GitHub repository.
- Create/manage the Vercel project and deployments.
- Configure project environment variables.
- View build/deployment logs and domains.

Deployment settings are documented in production/ADMIN_VERCEL_DEPLOYMENT.md:
- Root directory: admin-web
- Framework: Next.js
- Environment variables: NEXT_PUBLIC_SUPABASE_URL and NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY only.

Do not grant or place Supabase service-role keys in Vercel browser environment variables.

### 2. Firebase app connection — needed for FCM push notifications

Connect the Firebase app in ChatGPT Settings → Apps (or the app directory). Authorize the Google account and Firebase project that will own the app. Needed permissions:
- Create/select the Firebase project.
- Add/manage the Android app com.bhawsarshadi.app.
- Enable and configure Firebase Cloud Messaging.
- Manage Firebase service accounts or the credentials needed for server-side FCM.

Do not paste service-account private keys into chat or commit them to GitHub. Use a trusted secret store / Supabase Edge Function secrets.

Detailed steps are in production/FIREBASE_FCM_SETUP.md.

### 3. Google Cloud Console — manual owner action for Google sign-in

No connected Google Cloud OAuth administration app is available in this session. Create the Google Web OAuth client manually and enter its ID/secret in Supabase Auth. The exact steps and project callback are in production/GOOGLE_AUTH_SETUP.md.

## Cost-controlled staging

Supabase project branching can incur charges and requires explicit cost confirmation. I have not created a staging branch. Before doing so, inspect the estimated cost and ask the owner to approve it. Until a staging project exists, do not run destructive acceptance tests against the only live project.
