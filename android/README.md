# Bhawsar Shadi Android starter

Native Android project using Kotlin and Jetpack Compose. Open the \`android/\` folder in Android Studio.

## Included now
- Compose application shell and bottom navigation.
- Swipe discovery card prototype with expandable details.
- “Interested” and “Uninterested” UI actions.
- A local “My decisions” list that lets the user change a previous decision in either direction.
- Supabase Auth, PostgREST, Storage, Realtime and Functions dependencies.

## Not connected yet
Cards and decisions are **local demo state only**. They are not loaded from Supabase and do not create a real match. Login, profile onboarding, real photos, server RPC repositories, mutual matches and chat are the next implementation phases. Matches, Chats and Profile are placeholder screens.

## Build configuration
The starter targets JDK 17, AGP 9.5.0, Gradle 9.6.0, Kotlin 2.2.21, Compose BOM 2026.09.00, Supabase Kotlin 3.5.0 and Ktor 3.6.3. Verify compatibility with the current Android Studio toolchain before upgrading.

Add these Gradle properties in your user-level \`~/.gradle/gradle.properties\` or pass them on the command line:

\`\`\`properties
SUPABASE_URL=https://YOUR_PROJECT.supabase.co
SUPABASE_PUBLISHABLE_KEY=YOUR_PUBLISHABLE_KEY
\`\`\`

Only the publishable key may be present in a mobile build. Never add a service-role key, database password, FCM service-account file or OAuth client secret.

The Supabase project must have the migrations applied and the discovery policy configured before live discovery can work. This starter has not applied any migration to a live project.
