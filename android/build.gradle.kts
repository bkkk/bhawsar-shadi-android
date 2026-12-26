import java.util.Properties

plugins {
    id("com.android.application") version "9.4.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.5.0" apply false
}

// Android's local.properties is not automatically exposed as Gradle project properties.
// Read the two client-safe Supabase values explicitly; CI can still override them with -P.
val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localPropertiesFile.inputStream().use { input -> localProperties.load(input) }
}

val supabaseUrl = providers.gradleProperty("SUPABASE_URL")
    .orElse(localProperties.getProperty("SUPABASE_URL", ""))
    .get()
val supabasePublishableKey = providers.gradleProperty("SUPABASE_PUBLISHABLE_KEY")
    .orElse(localProperties.getProperty("SUPABASE_PUBLISHABLE_KEY", ""))
    .get()
