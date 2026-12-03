package com.nuvio.app.features.streams

import com.nuvio.app.core.storage.DesktopStorage

internal actual object ProviderHealthStorage {
    private const val payloadKey = "provider_health_payload"
    private val store = DesktopStorage.store("morrow_provider_health")

    actual fun loadPayload(): String? = store.getString(payloadKey)

    actual fun savePayload(payload: String) {
        store.putString(payloadKey, payload)
    }
}
