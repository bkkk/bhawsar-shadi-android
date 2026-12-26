package com.bhawsarshadi.app

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.result.PostgrestResult
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.serializer

@PublishedApi
internal val rpcJson = Json { encodeDefaults = true }

/**
 * Serializes a typed request model to the JsonObject required by supabase-kt 3.x RPC.
 */
internal suspend inline fun <reified T : Any> SupabaseClient.rpcWithParams(
    function: String,
    parameters: T
): PostgrestResult {
    val body = rpcJson.encodeToJsonElement(serializer<T>(), parameters).jsonObject
    return postgrest.rpc(function, body)
}
