package com.nuvio.app.features.streams

import android.content.Context
import android.content.SharedPreferences

internal actual object ProviderHealthStorage {
    private const val payloadKey = "provider_health_payload"
    private var preferences: SharedPreferences? = null

    fun initialize(context: Context) {
        preferences = context.getSharedPreferences("morrow_provider_health", Context.MODE_PRIVATE)
    }

    actual fun loadPayload(): String? = preferences?.getString(payloadKey, null)

    actual fun savePayload(payload: String) {
        preferences?.edit()?.putString(payloadKey, payload)?.apply()
    }
}
