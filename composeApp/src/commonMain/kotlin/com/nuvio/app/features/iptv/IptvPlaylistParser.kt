
 
package com.nuvio.app.features.iptv

data class IptvChannel(
    val id: String,
    val name: String,
    val streamUrl: String,
    val logoUrl: String? = null,
    val category: String = "غير مصنف",
    val tvgId: String? = null,
    val headers: Map<String, String> = emptyMap(),
)

data class IptvCategory(
    val name: String,
    val channels: List<IptvChannel>,
)

object IptvPlaylistParser {

    fun parse(content: String): List<IptvChannel> {
        val channels = mutableListOf<IptvChannel>()

        var pendingName: String? = null
        var pendingLogo: String? = null
        var pendingCategory: String? = null
        var pendingTvgId: String? = null
        var pendingGroup: String? = null

        val attributeRegex = Regex("""([A-Za-z0-9_-]+)\s*=\s*"([^"]*)"""")

        content.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()

            if (line.isEmpty()) return@forEach

            when {
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val commaIndex = line.indexOf(',')

                    val metadata = if (commaIndex >= 0) {
                        line.substring(0, commaIndex)
                    } else {
                        line
                    }

                    val displayName = if (commaIndex >= 0) {
                        line.substring(commaIndex + 1).trim()
                    } else {
                        ""
                    }

                    val attributes = attributeRegex.findAll(metadata)
                        .associate {
                            it.groupValues[1].lowercase() to it.groupValues[2]
                        }

                    pendingName = attributes["tvg-name"]
                        ?.takeIf { it.isNotBlank() }
                        ?: displayName.takeIf { it.isNotBlank() }
                        ?: "قناة بدون اسم"

                    pendingLogo = attributes["tvg-logo"]
                        ?.takeIf { it.isNotBlank() }

                    pendingCategory = attributes["group-title"]
                        ?.takeIf { it.isNotBlank() }

                    pendingTvgId = attributes["tvg-id"]
                        ?.takeIf { it.isNotBlank() }
                }

                line.startsWith("#EXTGRP:", ignoreCase = true) -> {
                    pendingGroup = line.substringAfter(':')
                        .trim()
                        .takeIf { it.isNotBlank() }
                }

                line.startsWith("#") -> Unit

                pendingName != null &&
                    (line.startsWith("http://", ignoreCase = true) ||
                     line.startsWith("https://", ignoreCase = true)) -> {

                    val name = pendingName ?: "قناة بدون اسم"
                    val category = pendingCategory
                        ?: pendingGroup
                        ?: "غير مصنف"

                    channels.add(
                        IptvChannel(
                            id = pendingTvgId
                                ?: "channel_${line.hashCode()}",
                            name = name,
                            streamUrl = line,
                            logoUrl = pendingLogo,
                            category = category,
                            tvgId = pendingTvgId,
                        ),
                    )

                    pendingName = null
                    pendingLogo = null
                    pendingCategory = null
                    pendingTvgId = null
                    pendingGroup = null
                }
            }
        }

        return channels.distinctBy { it.streamUrl }
    }

    fun groupByCategory(
        channels: List<IptvChannel>,
    ): List<IptvCategory> {
        return channels
            .groupBy { it.category }
            .map { (name, items) ->
                IptvCategory(
                    name = name,
                    channels = items,
                )
            }
    }
}
