# Bhawsar Shadi Android

Native Android app built with Kotlin, Jetpack Compose and Supabase.

## Current implementation
- Supabase Kotlin 3.9.0 client with PKCE auth and Android deep-link handling.
- Email/password sign-up and sign-in.
- Google OAuth via Supabase Kotlin browser OAuth + PKCE; Android deep-link callback is `bhawsarshadi://login-callback`. Provider credentials still need to be configured. See `../production/GOOGLE_AUTH_SETUP.md`.
- Adult profile creation through the owner-bound `create_my_profile` RPC. New profiles stay in draft for admin review.
- Live discovery via the `discover_profiles` RPC.
- Interested / Uninterested decisions via the transactional `record_swipe` RPC.
- No service-role key or database password is included in the app.

## Configure a local build
1. Copy `local.properties.example` to `local.properties` inside this folder.
2. Fill in `SUPABASE_URL` and `SUPABASE_PUBLISHABLE_KEY`.
3. Open the `android/` directory in Android Studio or run `gradle -p android assembleDebug`. Both root and app-module Gradle scripts read the two Supabase values from `local.properties`; CI can override them with Gradle `-P` properties.

Use only the Supabase publishable key in the Android app. Do not add a secret/service-role key here.

## Authentication configuration still required
Add `bhawsarshadi://login-callback` to Supabase Auth > URL Configuration > Redirect URLs. Email/password auth is available when the Email provider is enabled. For the existing browser-based OAuth flow, create a Google Web application OAuth client and add its Client ID and Client Secret in Supabase Auth > Providers > Google. Add the Supabase callback URI in Google Cloud and add `bhawsarshadi://login-callback` to Supabase's redirect allow-list. This flow does not require an Android OAuth client or SHA-1. A future native Credential Manager implementation would require a separate Android OAuth client and SHA-1. Follow `../production/GOOGLE_AUTH_SETUP.md`.

## Profile approval and discovery
The app creates draft profiles. New profiles require Super Admin/Moderator approval before discovery. Registration and discovery are currently configured as `bhawsar_only`. Creating a profile for an adult family member requires an explicit permission attestation.

## Build
GitHub Actions builds a debug APK on pushes affecting `android/` and compiles it with the connected project's URL and publishable key. The publishable key is intended for client apps; never put a service-role or secret key in this file. The uploaded APK is a debug artifact, not a Play Store-signed release. Check the latest successful run at https://github.com/bkkk/bhawsar-shadi-android/actions.


## Verified-user onboarding flow — 26 December 2026
- Email/password registration continues to require email confirmation. The existing sign-up call redirects confirmation to `bhawsarshadi://login-callback`; after Supabase completes the PKCE callback, the app observes the authenticated session and opens profile creation.
- Google OAuth now explicitly sets the same Android callback using `redirectUrl = SupabaseClientProvider.AUTH_REDIRECT_URL` (commit `f7a610786b61b73f43a27861dd123d15f07822c3`). Install the build from Android workflow #63 or later to test this callback.
- Backend migration `20261226002800_activate_verified_member_profiles` is applied. `create_my_profile` now requires `auth.users.email_confirmed_at` and creates eligible profiles as `active`, without routine admin profile approval. This covers Supabase-confirmed Google/email identities.
- The profile's `is_verified` remains false: email/provider verification proves control of an identity provider, not real-world identity verification. Community policy, 18+ age check, family-member consent and safety/moderation controls remain in force. Photo review and admin suspension/report controls are not removed.
- Existing draft profiles are not bulk-promoted by this migration; admins can review existing drafts separately. New verified-account profile submissions are active immediately and app default landing is Discover.
