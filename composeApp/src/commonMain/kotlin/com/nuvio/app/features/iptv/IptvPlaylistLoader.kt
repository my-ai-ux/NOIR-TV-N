package com.nuvio.app.features.iptv

import com.nuvio.app.core.network.API_RESPONSE_MAX_BYTES
import com.nuvio.app.core.network.createApiHttpClient
import com.nuvio.app.core.network.readBoundedResponseBody
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders

object IptvPlaylistLoader {

    private val httpClient = createApiHttpClient()

    suspend fun loadM3u(
        playlistUrl: String,
    ): List<IptvChannel> {

        require(
            playlistUrl.startsWith("https://", ignoreCase = true) ||
                playlistUrl.startsWith("http://", ignoreCase = true)
        ) {
            "رابط قائمة القنوات غير صالح"
        }

        val response = httpClient.get(playlistUrl)

        if (response.status.value !in 200..299) {
            throw IllegalStateException(
                "فشل تحميل قائمة القنوات: HTTP ${response.status.value}"
            )
        }

        val contentLength = response.headers[HttpHeaders.ContentLength]
            ?.toLongOrNull()

        val content = readBoundedResponseBody(
            channel = response.bodyAsChannel(),
            contentLength = contentLength,
            maxBytes = API_RESPONSE_MAX_BYTES,
        )

        val channels = IptvPlaylistParser.parse(content)

        if (channels.isEmpty()) {
            throw IllegalStateException(
                "لم يتم العثور على قنوات في قائمة M3U"
            )
        }

        return channels
    }
}
