# Android integration plan

The production Android client will remain native Kotlin/Jetpack Compose. Do not embed AWS credentials or Cognito app-client secrets in the APK.

## Authentication
- Configure a Cognito User Pool for passwordless SMS OTP.
- Use a public mobile app client with no client secret.
- Implement the Cognito challenge flow in the Android sign-in screen.
- Store refresh/session tokens using Android Keystore-backed encrypted storage.
- Attach the Cognito access token as `Authorization: Bearer <token>` to API calls.
- Clear local tokens on sign-out and account deletion.

## Networking
- Retrofit + OkHttp with TLS.
- Configure base URL by build variant (local/staging/production).
- Add bounded connection/read timeouts, safe retry only for idempotent requests, and pagination.
- Never log OTPs, tokens, phone numbers, or profile private fields.
- Parse API errors into user-friendly states; do not silently fall back to demo data.

## Screens
1. OTP phone entry and verification.
2. Profile setup/edit.
3. Discover profiles with server-side filters and pagination.
4. Profile detail with privacy-aware fields.
5. Send/receive interest and shortlist.
6. Preferences.
7. Notifications and device registration.
8. Report/block and account deletion.

## Release gates
- No production build points to localhost or demo fixtures.
- Tokens are not stored in plain SharedPreferences.
- Profile and photo privacy tests pass.
- Android API contract tests pass against staging.
- Release APK is signed with the owner's release key (never commit the key).
