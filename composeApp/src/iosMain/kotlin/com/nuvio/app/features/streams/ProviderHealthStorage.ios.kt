package com.nuvio.app.features.streams

import platform.Foundation.NSUserDefaults

internal actual object ProviderHealthStorage {
    private const val payloadKey = "morrow_provider_health_payload"

    actual fun loadPayload(): String? = NSUserDefaults.standardUserDefaults.stringForKey(payloadKey)

    actual fun savePayload(payload: String) {
        NSUserDefaults.standardUserDefaults.setObject(payload, forKey = payloadKey)
    }
}
