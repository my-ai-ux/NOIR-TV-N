package com.nuvio.app.features.iptv

import com.nuvio.app.features.addons.httpGetText
import io.ktor.http.URLBuilder
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.encodeURLPathPart
import io.ktor.http.encodedPath
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class IptvXtreamException(message: String) : Exception(message)

object IptvXtreamClient {

    private val json = Json {
        ignoreUnknownKeys = true
    }

    suspend fun loadLiveChannels(
        subscription: IptvSubscription,
    ): IptvPlaylistData {
        if (subscription.type != IptvSourceType.XTREAM) {
            throw IptvXtreamException("نوع الاشتراك ليس Xtream Codes")
        }

        if (!subscription.isValid()) {
            throw IptvXtreamException("بيانات الاشتراك غير مكتملة")
        }

        val server = subscription.serverUrl.orEmpty().trim().trimEnd('/')
        val username = subscription.username.orEmpty()
        val password = subscription.password.orEmpty()

        val categoriesResponse = request(
            server = server,
            username = username,
            password = password,
            action = "get_live_categories",
        )

        val streamsResponse = request(
            server = server,
            username = username,
            password = password,
            action = "get_live_streams",
        )

        val categories = parseArray(categoriesResponse)
        val streams = parseArray(streamsResponse)

        val categoryNames = categories.mapNotNull { element ->
            val item = element.jsonObject
            val id = item.string("category_id")
            val name = item.string("category_name")

            if (id != null && name != null) {
                id to name
            } else {
                null
            }
        }.toMap()

        val channels = streams.mapNotNull { element ->
            val item = element.jsonObject

            val streamId = item.string("stream_id")
                ?: return@mapNotNull null

            val name = item.string("name")
                ?.takeIf { it.isNotBlank() }
                ?: "قناة $streamId"

            val categoryId = item.string("category_id")
            val category = categoryId
                ?.let { categoryNames[it] }
                ?: "غير مصنف"

            val extension = item.string("container_extension")
                ?.takeIf { it.matches(Regex("[A-Za-z0-9]{1,8}")) }
                ?: "ts"

            val streamUrl = buildStreamUrl(
                server = server,
                username = username,
                password = password,
                streamId = streamId,
                extension = extension,
            )

            IptvChannel(
                id = "xtream_$streamId",
                name = name,
                streamUrl = streamUrl,
                logoUrl = item.string("stream_icon")
                    ?.takeIf { it.isNotBlank() },
                category = category,
                tvgId = item.string("epg_channel_id"),
            )
        }

        return IptvPlaylistData(
            subscriptionId = subscription.id,
            channels = channels,
        )
    }

    private suspend fun request(
        server: String,
        username: String,
        password: String,
        action: String,
    ): String {
        val url = try {
            val base = Url(server)

            require(
                base.protocol == URLProtocol.HTTP ||
                    base.protocol == URLProtocol.HTTPS
            )

            require(base.host.isNotBlank())
            require(base.user.isNullOrEmpty() && base.password.isNullOrEmpty())

            URLBuilder(base).apply {
                encodedPath = base.encodedPath
                    .trimEnd('/') + "/player_api.php"

                parameters.clear()
                fragment = ""

                parameters.append("username", username)
                parameters.append("password", password)
                parameters.append("action", action)
            }.buildString()
        } catch (_: Exception) {
            throw IptvXtreamException("عنوان سيرفر Xtream غير صحيح")
        }

        return try {
            httpGetText(url)
        } catch (_: Exception) {
            throw IptvXtreamException("تعذر الاتصال بسيرفر Xtream")
        }
    }

    private fun parseArray(response: String): JsonArray {
        return try {
            val element = json.parseToJsonElement(response)

            element as? JsonArray
                ?: throw IptvXtreamException(
                    "استجابة سيرفر Xtream غير متوقعة"
                )
        } catch (error: IptvXtreamException) {
            throw error
        } catch (_: Exception) {
            throw IptvXtreamException(
                "تعذر قراءة بيانات القنوات من السيرفر"
            )
        }
    }

    private fun buildStreamUrl(
        server: String,
        username: String,
        password: String,
        streamId: String,
        extension: String,
    ): String {
        val base = Url(server)

        val path = buildString {
            append(base.encodedPath.trimEnd('/'))
            append("/live/")
            append(username.encodeURLPathPart())
            append("/")
            append(password.encodeURLPathPart())
            append("/")
            append(streamId.encodeURLPathPart())
            append(".")
            append(extension)
        }

        return URLBuilder(base).apply {
            encodedPath = path
            parameters.clear()
            fragment = ""
        }.buildString()
    }

    private fun JsonObject.string(key: String): String? =
        this[key]
            ?.jsonPrimitive
            ?.contentOrNull
}
