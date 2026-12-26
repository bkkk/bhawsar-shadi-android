# Firebase Cloud Messaging setup — Bhawsar Shadi

**Status:** FCM is not connected yet. Android push code and trusted server delivery are still pending. Do not put Firebase service-account credentials in the Android app.

## 1. Create or select a Firebase project

1. Open https://console.firebase.google.com/.
2. Create a project named Bhawsar Shadi or select the project you intend to own this app.
3. In Project settings → General → Your apps, add an Android app:
   - Package name: com.bhawsarshadi.app
   - App nickname: Bhawsar Shadi Android
   - SHA certificate fingerprints: add the debug and release fingerprints if using Google services that require them.
4. Download google-services.json and place it at android/app/google-services.json.
5. Keep this file out of source control unless you have reviewed its contents and repository policy. The root .gitignore already excludes local secrets but check that this file is not committed accidentally.

## 2. Enable Cloud Messaging

1. Open Firebase Console → Project settings → Cloud Messaging.
2. Confirm Firebase Cloud Messaging is enabled for the project.
3. Use an Android test device with Google Play services for the first test.

## 3. Configure trusted server-side sending

The Android client must never contain a Firebase service-account JSON key or private key.

For production FCM HTTP v1 delivery:
1. Use a dedicated least-privilege service account for sending messages through Firebase Cloud Messaging.
2. Store its service-account credentials in a trusted secret store, not in GitHub source, Android assets, local.properties, or any NEXT_PUBLIC_ environment variable.
3. Configure Supabase Edge Function secrets for the push sender. Suggested names:
   - FCM_PROJECT_ID
   - FCM_SERVICE_ACCOUNT_JSON
4. Implement and deploy an authenticated server-side push function that verifies the event and recipient before sending. The function must not accept arbitrary device tokens or arbitrary payloads from an unauthenticated caller.
5. Store per-device FCM tokens in the existing owner-bound device_tokens table. Support token refresh, sign-out and deletion.

## 4. Android implementation still needed

After the Firebase project and google-services.json exist:
- Add the Firebase BoM and Firebase Messaging dependency with current compatible versions.
- Configure the Google Services Gradle plugin.
- Add a FirebaseMessagingService for token refresh and notification handling.
- Register the token against the currently selected account/profile through an owner-checked server API.
- Handle notification taps and deep links without exposing one-sided likes or private chat content.

## 5. Notification privacy rules

Only send notifications for legitimate events such as a mutual match, a message in an active match, or a moderation/status update intended for the recipient. Never notify a user about a one-sided Interested decision. Push payloads should contain minimal data; fetch protected content after the app authenticates.

## 6. Acceptance tests

- Token register/update/delete is bound to the signed-in account.
- A token from User A cannot be attached to User B.
- A signed-out or blocked device token is not used.
- A/B receive active-match messages; User C receives nothing.
- No incoming-like notification is sent for a one-sided decision.
- Server rejects attempts to send to arbitrary tokens or spoof recipients.


## ChatGPT plugin and alternative-provider note — 26 December 2026
The Firebase ChatGPT plugin is optional and is not required to configure or use Firebase Cloud Messaging. The Firebase project and FCM can be configured manually in Firebase Console.

A different push orchestration vendor does not eliminate FCM for ordinary Android devices with Google Play services:
- OneSignal's official Android setup requires an FCM service-account private key and an Android Firebase configuration file: https://documentation.onesignal.com/docs/en/android-firebase-credentials
- OneSignal's mobile setup checklist names FCM as the Android platform credential: https://documentation.onesignal.com/docs/en/mobile-push-setup
- Amazon SNS Android mobile push also requires FCM credentials: https://docs.aws.amazon.com/push-notifications/latest/userguide/mobile-push.html

**Project decision:** use native FCM directly and avoid adding OneSignal/Pushwoosh/Amazon SNS for the initial low-cost pilot. This keeps the architecture simpler and avoids another provider account. The owner can later choose OneSignal as a management/analytics layer, but it will still require Firebase FCM credentials.

## Existing Google Cloud project
The owner created the Google Cloud project `Bhawsar Shadi` (`bhawsar-shadi`). In Firebase Console, select/add Firebase to this existing Google Cloud project rather than creating a second unrelated project. Then register Android package `com.bhawsarshadi.app` and download `google-services.json` locally to `android/app/`.
