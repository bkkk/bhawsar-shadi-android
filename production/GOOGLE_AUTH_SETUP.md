# Google sign-in setup — Bhawsar Shadi Android

**Current app flow:** Supabase Kotlin's browser-based OAuth + PKCE. The Google button calls `supabase.auth.signInWith(Google)`, which opens the system browser by default on Android; `MainActivity` receives the redirect through `handleDeeplinks(intent)`. This is not Google's native Credential Manager picker.

## Project identifiers

- Android application ID: `com.bhawsarshadi.app`
- Android callback: `bhawsarshadi://login-callback`
- Supabase project: `skpllabqjtapfooeygsk`
- Expected Google OAuth web callback: `https://skpllabqjtapfooeygsk.supabase.co/auth/v1/callback`

Always copy the exact callback shown in Supabase Dashboard → Authentication → Sign In / Providers → Google. Use that exact value in Google Cloud; do not substitute the Android deep link there.

## A. Create Google OAuth web credentials

For this existing browser OAuth flow, create a **Web application** OAuth client. You do not need an Android OAuth client or SHA-1 fingerprint for this flow. Supabase's native Android Credential Manager flow is a separate implementation and needs both Web and Android OAuth clients; that is not the current app code.

1. Open [Google Cloud Console](https://console.cloud.google.com/).
2. Select or create a Google Cloud project for Bhawsar Shadi.
3. Open Google Auth Platform and configure the consent screen:
   - App name: Bhawsar Shadi.
   - User support email: your support email.
   - Audience: External for public community members.
   - Developer contact: your monitored contact email.
   - Add only the basic OpenID, email and profile identity scopes required for sign-in.
4. While the consent screen is in Testing, add your own Google account under Test users. Only listed testers can use the provider while it remains in Testing.
5. Open Google Auth Platform → Clients → Create client → **Web application**.
6. Name it `Bhawsar Shadi Supabase Auth`.
7. Under **Authorized redirect URIs**, add the exact Supabase callback shown on the Google provider screen. For this project it should be:
   `https://skpllabqjtapfooeygsk.supabase.co/auth/v1/callback`
8. Create the OAuth client and copy the **Client ID** and **Client Secret**.

The Client Secret must only be entered in Supabase's provider settings. Never put it in Android source, Gradle properties, GitHub, Vercel public environment variables or an APK.

For browser-based Supabase OAuth, the Web application client above is the credential used by the current app code. A separate Android OAuth client with package name and SHA-1 is needed only if you later switch to native Credential Manager / ID-token sign-in. See the official native flow notes below.

## B. Enable Google in Supabase

1. Open [Supabase Auth Providers](https://supabase.com/dashboard/project/skpllabqjtapfooeygsk/auth/providers).
2. Select Google and enable it.
3. Paste the Google **Web Client ID** and **Client Secret**.
4. Save the provider.
5. Open [Supabase Auth URL Configuration](https://supabase.com/dashboard/project/skpllabqjtapfooeygsk/auth/url-configuration).
6. Add this exact URI to the Additional Redirect URLs allow-list:
   `bhawsarshadi://login-callback`
7. Save.

For Google OAuth consent configuration, add the OpenID, email and profile scopes required for sign-in. Keep the app in Testing and add your own Google account as a test user while validating. Before making sign-in available publicly, complete Google's consent-screen publication/verification requirements that apply to your chosen scopes and audience.

The app already sets PKCE, the `bhawsarshadi` scheme and `login-callback` host, and calls `handleDeeplinks(intent)` from both `onCreate` and `onNewIntent`. No Google secret or client ID needs to be embedded in Android for this browser OAuth flow.

## C. Test Google sign-in

1. Install the latest successful debug APK on an Android device with Google Play services and a browser.
2. Tap **Continue with Google**.
3. Choose a Google account. If the consent screen is still in Testing, use an account listed under Test users.
4. Complete consent. The browser should return to the app using `bhawsarshadi://login-callback`.
5. The app should load the signed-in state and prompt for profile creation if no profile exists.
6. Verify that the new user appears under Supabase Dashboard → Authentication → Users.
7. Try creating an adult Bhawsar profile. Non-Bhawsar values should still be rejected by the database policy.

If Google shows `redirect_uri_mismatch`, compare the exact redirect URI in Google Cloud with the callback displayed by Supabase's Google provider page. If the browser does not return to Android, check the Supabase Additional Redirect URLs allow-list and the Android manifest deep-link filter.

## D. Optional future native Google account picker

The present Android app uses browser OAuth, not Google's native Credential Manager sheet. If a native sheet is preferred later, implement the official Supabase Android native ID-token flow. That requires:
- A separate Android OAuth client configured with package `com.bhawsarshadi.app` and the SHA-1 signing fingerprints for debug and release certificates.
- The Web Client ID configured as the server client ID in Credential Manager.
- AndroidX Credential Manager and Google ID dependencies, nonce generation/hash and `signInWith(IDToken)` in Supabase Kotlin.
- Register all applicable client IDs in Supabase's Google provider (web client first).

Do not disable Supabase nonce validation to make a broken implementation work. Use the official guide and preserve nonce verification.

## Official references

- [Supabase Google sign-in guide](https://supabase.com/docs/guides/auth/social-sign-in/auth-google)
- [Supabase Kotlin OAuth sign-in](https://supabase.com/docs/reference/kotlin/auth-signinwithoauth)
- [Supabase Kotlin deep-link initialization](https://supabase.com/docs/reference/kotlin/initializing)


## Owner-confirmed progress — 26 December 2026
- Google Cloud project created: `Bhawsar Shadi` (`bhawsar-shadi`, project number `327834788670`).
- Google Auth Platform branding configured; External audience and Testing access were shown.
- Web application client `Bhawsar Shadi Supabase OAuth` created with the expected Supabase callback URI.
- Owner requested that the existing OAuth client remain unchanged. The secret is intentionally not copied into this repository or project records.
- Still to do in Supabase Dashboard:
  1. Authentication → Sign In / Providers → Google: enable Google and enter the existing Web Client ID and Client Secret.
  2. Authentication → URL Configuration → Additional Redirect URLs: add `bhawsarshadi://login-callback`.
  3. Add the owner's Google account to OAuth Test users in Google Auth Platform → Audience while testing.
  4. Test Google sign-in on the Android build and confirm a new Auth user is created.
