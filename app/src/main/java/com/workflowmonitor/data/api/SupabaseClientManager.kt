package com.workflowmonitor.data.api

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime

object SupabaseClientManager {
    private var client: SupabaseClient? = null
    private var cachedUrl: String? = null
    private var cachedKey: String? = null

    fun getClient(url: String, key: String): SupabaseClient {
        if (client != null && cachedUrl == url && cachedKey == key) {
            return client!!
        }
        client = createSupabaseClient(url, key) {
            install(Postgrest)
            install(Realtime)
        }
        cachedUrl = url
        cachedKey = key
        return client!!
    }
}
