package `in`.marxen.pocket.update

import com.google.crypto.tink.subtle.Ed25519Verify
import kotlinx.serialization.SerializationException
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.net.URI
import java.security.GeneralSecurityException
import java.util.Base64

fun interface Ed25519Verifier {
    fun verify(publicKey: ByteArray, message: ByteArray, signature: ByteArray): Boolean
}

class TinkEd25519Verifier : Ed25519Verifier {
    override fun verify(publicKey: ByteArray, message: ByteArray, signature: ByteArray): Boolean {
        if (publicKey.size != 32 || signature.size != 64) return false
        return try {
            Ed25519Verify(publicKey).verify(signature, message)
            true
        } catch (_: GeneralSecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }
}

class UpdateFeedVerifier(
    private val verifier: Ed25519Verifier = TinkEd25519Verifier(),
    private val defaultKeys: Map<String, ByteArray> = UpdateKeys.publicKeys(),
) {
    private val json = Json {
        ignoreUnknownKeys = false
        explicitNulls = false
    }

    fun verify(envelopeJson: String, keys: Map<String, ByteArray> = defaultKeys): UpdateFeed {
        val envelope = try {
            json.decodeFromString<SignedFeedEnvelope>(envelopeJson)
        } catch (e: SerializationException) {
            throw FeedVerificationException.InvalidEnvelope("Malformed update feed envelope")
        } catch (e: IllegalArgumentException) {
            throw FeedVerificationException.InvalidEnvelope("Malformed update feed envelope")
        }

        if (envelope.keyId.isBlank() || envelope.payload.isBlank() || envelope.signature.isBlank()) {
            throw FeedVerificationException.InvalidEnvelope("Incomplete update feed envelope")
        }

        val publicKey = keys[envelope.keyId]
            ?: throw FeedVerificationException.UnknownKey(envelope.keyId)
        val payload = decodeBase64(envelope.payload, "payload")
        val signature = decodeBase64(envelope.signature, "signature")

        if (!verifier.verify(publicKey, payload, signature)) {
            throw FeedVerificationException.InvalidSignature()
        }

        val feed = try {
            json.decodeFromString<UpdateFeed>(payload.decodeToString())
        } catch (e: SerializationException) {
            throw FeedVerificationException.InvalidFeed("Malformed update feed payload")
        } catch (e: IllegalArgumentException) {
            throw FeedVerificationException.InvalidFeed("Malformed update feed payload")
        }

        validate(feed)
        return feed
    }

    private fun decodeBase64(value: String, field: String): ByteArray {
        return try {
            Base64.getDecoder().decode(value)
        } catch (e: IllegalArgumentException) {
            throw FeedVerificationException.InvalidEnvelope("Invalid $field encoding")
        }
    }

    private fun validate(feed: UpdateFeed) {
        if (feed.schema != UpdateConfig.SCHEMA) invalid("Unsupported feed schema")
        if (feed.channel != UpdateConfig.CHANNEL) invalid("Unsupported update channel")
        if (feed.generatedAt.isBlank()) invalid("Missing generatedAt")
        if (feed.serial <= 0) invalid("Invalid feed serial")

        if (!feed.paused) {
            val version = feed.version ?: invalid("Missing version")
            if (version.versionCode <= 0) invalid("Invalid versionCode")
            if (version.versionName.isBlank()) invalid("Missing versionName")
            if (version.minSupportedVersionCode < 0 || version.minSupportedVersionCode > version.versionCode) {
                invalid("Invalid minSupportedVersionCode")
            }
            version.releaseNotesUrl?.let { requireHttpsUrl(it, "releaseNotesUrl", requireDownloadHost = false) }
            if (feed.assets.isEmpty()) invalid("Feed has no APK assets")
        }

        val seenAbis = mutableSetOf<String>()
        feed.assets.forEach { asset ->
            if (asset.abi !in UpdateConfig.ALLOWED_ABIS) invalid("Unsupported ABI: ${asset.abi}")
            if (!seenAbis.add(asset.abi)) invalid("Duplicate ABI: ${asset.abi}")
            requireHttpsUrl(asset.url, "asset url", requireDownloadHost = true)
            if (!SHA256_PATTERN.matches(asset.sha256)) invalid("Invalid asset sha256")
            if (asset.sizeBytes !in 1..UpdateConfig.MAX_APK_BYTES) invalid("Asset size is outside the allowed range")
            if (!SHA256_PATTERN.matches(asset.signerSha256)) invalid("Invalid asset signerSha256")
        }
    }

    private fun requireHttpsUrl(value: String, field: String, requireDownloadHost: Boolean) {
        val uri = try {
            URI(value)
        } catch (e: Exception) {
            invalid("Invalid $field")
        }
        if (!uri.scheme.equals("https", ignoreCase = true)) invalid("$field must use HTTPS")
        val host = uri.host ?: invalid("$field has no host")
        if (host.isBlank()) invalid("$field has no host")
        if (requireDownloadHost && !UpdateConfig.isAllowedDownloadHost(host)) {
            invalid("$field uses an unapproved host")
        }
    }

    private fun invalid(message: String): Nothing {
        throw FeedVerificationException.InvalidFeed(message)
    }

    private companion object {
        val SHA256_PATTERN = Regex("^[0-9a-fA-F]{64}$")
    }
}
