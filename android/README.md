# Bhawsar Shadi Android

Native Android app built with Kotlin, Jetpack Compose and Supabase.

## Current implementation
- Supabase Kotlin 3.9.0 client with PKCE auth and Android deep-link handling.
- Email/password sign-up and sign-in.
- Google OAuth code path (requires provider credentials in Supabase first).
- Adult profile creation through the owner-bound `create_my_profile` RPC. New profiles stay in draft for admin review.
- Live discovery via the `discover_profiles` RPC.
- Interested / Uninterested decisions via the transactional `record_swipe` RPC.
- No service-role key or database password is included in the app.

## Configure a local build
1. Copy `local.properties.example` to `local.properties` inside this folder.
2. Fill in `SUPABASE_URL` and `SUPABASE_PUBLISHABLE_KEY`.
3. Open the `android/` directory in Android Studio or run `gradle -p android assembleDebug`.

Use only the Supabase publishable key in the Android app. Do not add a secret/service-role key here.

## Authentication configuration still required
Add `bhawsarshadi://login-callback` to Supabase Auth > URL Configuration > Redirect URLs. Email/password auth is available when the Email provider is enabled. Google sign-in requires creating a Google OAuth web client and adding its client ID and secret in Supabase Auth > Providers > Google. The Android package is `com.bhawsarshadi.app`.

## Profile approval and discovery
The app creates draft profiles. A Super Admin must be bootstrapped for the first administrator and approve a profile before discovery. The discovery policy is intentionally left as `not_configured` until the product owner selects the community access rule.

## Build
GitHub Actions builds a debug APK on pushes affecting `android/` and compiles it with the connected project's URL and publishable key. The publishable key is intended for client apps; never put a service-role or secret key in this file. The uploaded APK is a debug artifact, not a Play Store-signed release. Check the latest successful run at https://github.com/bkkk/bhawsar-shadi-android/actions.
