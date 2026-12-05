@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.nuvio.app.features.iptv

import kotlinx.cinterop.CFTypeRefVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.addressOf
import platform.CoreFoundation.CFDictionaryRef
import platform.Foundation.NSData
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

internal actual object IptvCredentialStorage {

    private const val SERVICE = "com.nuvio.noir.iptv.credentials"

    actual fun load(subscriptionId: String): String? {
        if (subscriptionId.isBlank()) return null

        val query = mapOf(
            kSecClass to kSecClassGenericPassword,
            kSecAttrService to SERVICE,
            kSecAttrAccount to subscriptionId,
            kSecReturnData to true,
            kSecMatchLimit to kSecMatchLimitOne,
        )

        return memScoped {
            val result = alloc<CFTypeRefVar>()

            val status = SecItemCopyMatching(
                query as CFDictionaryRef,
                result.ptr,
            )

            if (status != errSecSuccess) {
                return@memScoped null
            }

            val data = result.value as? NSData
                ?: return@memScoped null

            val length = data.length.toInt()
            if (length == 0) return@memScoped ""

            val bytes = data.bytes
                ?.readBytes(length)
                ?: return@memScoped null

            bytes.decodeToString()
        }
    }

    actual fun save(
        subscriptionId: String,
        credentials: String,
    ) {
        require(subscriptionId.isNotBlank()) {
            "Subscription ID cannot be empty"
        }

        require(credentials.isNotEmpty()) {
            "Credentials cannot be empty"
        }

        remove(subscriptionId)

        val bytes = credentials.encodeToByteArray()

        val data = bytes.usePinned { pinned ->
            NSData.create(
                bytes = pinned.addressOf(0),
                length = bytes.size.toULong(),
            )
        }

        val query = mapOf(
            kSecClass to kSecClassGenericPassword,
            kSecAttrService to SERVICE,
            kSecAttrAccount to subscriptionId,
            kSecAttrAccessible to
                kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly,
            kSecValueData to data,
        )

        val status = SecItemAdd(
            query as CFDictionaryRef,
            null,
        )

        check(status == errSecSuccess) {
            "Failed to save IPTV credentials to Keychain: $status"
        }
    }

    actual fun remove(subscriptionId: String) {
        if (subscriptionId.isBlank()) return

        val query = mapOf(
            kSecClass to kSecClassGenericPassword,
            kSecAttrService to SERVICE,
            kSecAttrAccount to subscriptionId,
        )

        val status = SecItemDelete(
            query as CFDictionaryRef,
        )

        check(
            status == errSecSuccess ||
                status == errSecItemNotFound
        ) {
            "Failed to remove IPTV credentials from Keychain: $status"
        }
    }
}
