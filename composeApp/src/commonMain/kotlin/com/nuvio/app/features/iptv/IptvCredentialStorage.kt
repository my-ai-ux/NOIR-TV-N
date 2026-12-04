package com.nuvio.app.features.iptv

internal expect object IptvCredentialStorage {

    fun load(subscriptionId: String): String?

    fun save(
        subscriptionId: String,
        credentials: String,
    )

    fun remove(subscriptionId: String)
}
