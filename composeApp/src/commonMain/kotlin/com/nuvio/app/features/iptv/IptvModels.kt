package com.nuvio.app.features.iptv

enum class IptvSourceType {
    M3U,
    XTREAM,
}

data class IptvSubscription(
    val id: String,
    val name: String,
    val type: IptvSourceType,

    // M3U playlist URL
    val playlistUrl: String? = null,

    // Xtream Codes connection details
    val serverUrl: String? = null,
    val username: String? = null,
    val password: String? = null,

    val addedAt: Long = 0L,
) {
    fun isValid(): Boolean {
        if (id.isBlank() || name.isBlank()) return false

        return when (type) {
            IptvSourceType.M3U ->
                !playlistUrl.isNullOrBlank() &&
                    (playlistUrl.startsWith("http://", true) ||
                     playlistUrl.startsWith("https://", true))

            IptvSourceType.XTREAM ->
                !serverUrl.isNullOrBlank() &&
                    !username.isNullOrBlank() &&
                    !password.isNullOrBlank() &&
                    (serverUrl.startsWith("http://", true) ||
                     serverUrl.startsWith("https://", true))
        }
    }
}

data class IptvPlaylistData(
    val subscriptionId: String,
    val channels: List<IptvChannel>,
) {
    val categories: List<IptvCategory>
        get() = IptvPlaylistParser.groupByCategory(channels)
}
