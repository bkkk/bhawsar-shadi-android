package com.bhawsarshadi.app

import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.FlowType
import io.github.jan.supabase.functions.Functions
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.storage.Storage

object SupabaseClientProvider {
    val client by lazy {
        check(BuildConfig.SUPABASE_URL.isNotBlank()) {
            "Supabase URL is missing. Add SUPABASE_URL to android/local.properties."
        }
        check(BuildConfig.SUPABASE_PUBLISHABLE_KEY.isNotBlank()) {
            "Supabase publishable key is missing. Add SUPABASE_PUBLISHABLE_KEY to android/local.properties."
        }

        createSupabaseClient(
            supabaseUrl = BuildConfig.SUPABASE_URL,
            supabaseKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY
        ) {
            install(Auth) {
                flowType = FlowType.PKCE
                scheme = "bhawsarshadi"
                host = "login-callback"
            }
            install(Postgrest)
            install(Storage)
            install(Functions)
            install(Realtime)
        }
    }

    const val AUTH_REDIRECT_URL = "bhawsarshadi://login-callback"
}
