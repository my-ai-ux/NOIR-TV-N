package com.nuvio.app.features.iptv

import com.nuvio.app.core.network.API_RESPONSE_MAX_BYTES
import com.nuvio.app.core.network.createApiHttpClient
import com.nuvio.app.core.network.readBoundedResponseBody
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.URLBuilder
import io.ktor.http.appendPathSegments
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

object XtreamPlaylistLoader {

    private val httpClient = createApiHttpClient()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun loadLiveChannels(
        subscription: IptvSubscription,
    ): List<IptvChannel> {

        require(subscription.type == IptvSourceType.XTREAM) {
            "نوع الاشتراك يجب أن يكون Xtream Codes"
        }

        require(subscription.isValid()) {
            "بيانات اشتراك Xtream غير مكتملة"
        }

        val server = subscription.serverUrl!!.trimEnd('/')
        val username = subscription.username!!
        val password = subscription.password!!

        val categoriesUrl = buildApiUrl(
            server,
            username,
            password,
            "get_live_categories",
        )

        val streamsUrl = buildApiUrl(
            server,
            username,
            password,
            "get_live_streams",
        )

        val categories = fetchJson(categoriesUrl)
            .jsonArray
            .associate { element ->
                val item = element.jsonObject
                val id = item["category_id"]
                    ?.jsonPrimitive
                    ?.contentOrNull
                    .orEmpty()

                val name = item["category_name"]
                    ?.jsonPrimitive
                    ?.contentOrNull
                    ?: "غير مصنف"

                id to name
            }

        val streams = fetchJson(streamsUrl).jsonArray

        return streams.mapNotNull { element ->
            val item = element.jsonObject

            val streamId = item["stream_id"]
                ?.jsonPrimitive
                ?.contentOrNull
                ?: return@mapNotNull null

            val name = item["name"]
                ?.jsonPrimitive
                ?.contentOrNull
                ?.takeIf { it.isNotBlank() }
                ?: "قناة بدون اسم"

            val categoryId = item["category_id"]
                ?.jsonPrimitive
                ?.contentOrNull

            val category = categories[categoryId]
                ?: "غير مصنف"

            val logo = item["stream_icon"]
                ?.jsonPrimitive
                ?.contentOrNull
                ?.takeIf { it.isNotBlank() }

            val tvgId = item["epg_channel_id"]
                ?.jsonPrimitive
                ?.contentOrNull
                ?.takeIf { it.isNotBlank() }

            val streamUrl = URLBuilder(server).apply {
                appendPathSegments(
                    "live",
                    username,
                    password,
                    "$streamId.ts",
                )
            }.buildString()

            IptvChannel(
                id = streamId,
                name = name,
                streamUrl = streamUrl,
                logoUrl = logo,
                category = category,
                tvgId = tvgId,
            )
        }.distinctBy { it.id }
    }

    private fun buildApiUrl(
        server: String,
        username: String,
        password: String,
        action: String,
    ): String {
        return URLBuilder("$server/player_api.php").apply {
            parameters.append("username", username)
            parameters.append("password", password)
            parameters.append("action", action)
        }.buildString()
    }

    private suspend fun fetchJson(
        url: String,
    ) = run {
        val response = httpClient.get(url)

        if (response.status.value !in 200..299) {
            throw IllegalStateException(
                "فشل الاتصال بخادم Xtream: HTTP ${response.status.value}"
            )
        }

        val contentLength = response.headers[HttpHeaders.ContentLength]
            ?.toLongOrNull()

        val content = readBoundedResponseBody(
            channel = response.bodyAsChannel(),
            contentLength = contentLength,
            maxBytes = API_RESPONSE_MAX_BYTES,
        )

        json.parseToJsonElement(content)
    }
}
