package `in`.marxen.pocket.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

class UpdateFeedVerifierTest {

    private val keyPair: KeyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
    private val rawPublicKey: ByteArray = keyPair.public.encoded.takeLast(32).toByteArray()
    private val keyId = "test-key"
    private val keys = mapOf(keyId to rawPublicKey)
    private val verifier = UpdateFeedVerifier(JdkEd25519Verifier())

    @Test
    fun `valid signed envelope is accepted`() {
        val feed = verifier.verify(envelope(payload()), keys)

        assertEquals(1, feed.schema)
        assertEquals("stable", feed.channel)
        assertEquals(100L, feed.serial)
        assertEquals(9L, feed.version?.versionCode)
    }

    @Test
    fun `production tink verifier accepts a valid ed25519 signature`() {
        val message = "pocket-update-payload".toByteArray()

        assertTrue(TinkEd25519Verifier().verify(rawPublicKey, message, sign(message)))
    }

    @Test
    fun `production tink verifier rejects a tampered signature`() {
        val message = "pocket-update-payload".toByteArray()
        val signature = sign(message).copyOf()
        signature[0] = (signature[0].toInt() xor 1).toByte()

        assertFalse(TinkEd25519Verifier().verify(rawPublicKey, message, signature))
    }

    @Test
    fun `tampered payload is rejected`() {
        val original = payload(versionCode = 9)
        val tampered = payload(versionCode = 99)

        val exception = assertThrows(FeedVerificationException.InvalidSignature::class.java) {
            verifier.verify(envelope(tampered, signaturePayload = original), keys)
        }

        assertTrue(exception.message!!.contains("signature"))
    }

    @Test
    fun `unknown signing key is rejected`() {
        assertThrows(FeedVerificationException.UnknownKey::class.java) {
            verifier.verify(envelope(payload(), keyId = "unknown-key"), keys)
        }
    }

    @Test
    fun `unsupported schema is rejected`() {
        assertThrows(FeedVerificationException.InvalidFeed::class.java) {
            verifier.verify(envelope(payload(schema = 2)), keys)
        }
    }

    @Test
    fun `non https asset url is rejected`() {
        assertThrows(FeedVerificationException.InvalidFeed::class.java) {
            verifier.verify(
                envelope(payload(assets = listOf(asset("arm64-v8a", url = "http://example.com/a.apk")))),
                keys,
            )
        }
    }

    @Test
    fun `malformed sha256 is rejected`() {
        assertThrows(FeedVerificationException.InvalidFeed::class.java) {
            verifier.verify(
                envelope(payload(assets = listOf(asset("arm64-v8a", sha256 = "not-a-hash")))),
                keys,
            )
        }
    }

    @Test
    fun `asset above safety bound is rejected`() {
        assertThrows(FeedVerificationException.InvalidFeed::class.java) {
            verifier.verify(
                envelope(payload(assets = listOf(asset("arm64-v8a", sizeBytes = UpdateConfig.MAX_APK_BYTES + 1)))),
                keys,
            )
        }
    }

    @Test
    fun `arm64 asset is preferred when device supports it`() {
        val feed = verifier.verify(
            envelope(payload(assets = listOf(asset("universal"), asset("armeabi-v7a"), asset("arm64-v8a")))),
            keys,
        )

        val decision = UpdatePolicy().evaluate(feed, deviceState(abis = listOf("arm64-v8a", "armeabi-v7a")))

        assertTrue(decision is UpdateDecision.Available)
        assertEquals("arm64-v8a", (decision as UpdateDecision.Available).asset.abi)
    }

    @Test
    fun `universal asset is used when no abi specific asset exists`() {
        val feed = verifier.verify(
            envelope(payload(assets = listOf(asset("universal"), asset("arm64-v8a")))),
            keys,
        )

        val decision = UpdatePolicy().evaluate(feed, deviceState(abis = listOf("x86_64")))

        assertTrue(decision is UpdateDecision.Available)
        assertEquals("universal", (decision as UpdateDecision.Available).asset.abi)
    }

    @Test
    fun `no compatible asset is rejected`() {
        val feed = verifier.verify(
            envelope(payload(assets = listOf(asset("x86_64")))),
            keys,
        )

        val decision = UpdatePolicy().evaluate(feed, deviceState(abis = listOf("arm64-v8a")))

        assertTrue(decision is UpdateDecision.Rejected)
    }

    @Test
    fun `same or older version is up to date`() {
        val feed = verifier.verify(envelope(payload(versionCode = 8)), keys)

        val decision = UpdatePolicy().evaluate(feed, deviceState(currentVersionCode = 8))

        assertTrue(decision is UpdateDecision.UpToDate)
    }

    @Test
    fun `serial replay is rejected`() {
        val feed = verifier.verify(envelope(payload(serial = 100)), keys)

        val decision = UpdatePolicy().evaluate(feed, deviceState(lastSerial = 100))

        assertTrue(decision is UpdateDecision.Rejected)
    }

    @Test
    fun `paused feed is reported as paused`() {
        val feed = verifier.verify(envelope(payload(paused = true)), keys)

        val decision = UpdatePolicy().evaluate(feed, deviceState())

        assertTrue(decision is UpdateDecision.Paused)
    }

    @Test
    fun `asset signed by a different apk signer is rejected`() {
        val feed = verifier.verify(
            envelope(payload(assets = listOf(asset("arm64-v8a", signerSha256 = "c".repeat(64))))),
            keys,
        )

        val decision = UpdatePolicy().evaluate(
            feed,
            deviceState(installedSignerSha256 = "b".repeat(64)),
        )

        assertTrue(decision is UpdateDecision.Rejected)
    }

    private fun deviceState(
        currentVersionCode: Long = 8,
        lastSerial: Long = 99,
        abis: List<String> = listOf("arm64-v8a"),
        installedSignerSha256: String = "b".repeat(64),
    ) = UpdateDeviceState(
        currentVersionCode = currentVersionCode,
        lastSerial = lastSerial,
        supportedAbis = abis,
        installedSignerSha256 = installedSignerSha256,
    )

    private fun envelope(
        payload: String,
        keyId: String = this.keyId,
        signaturePayload: String = payload,
    ): String {
        val signature = sign(signaturePayload.toByteArray())
        return """
            {
              "keyId": "$keyId",
              "payload": "${Base64.getEncoder().encodeToString(payload.toByteArray())}",
              "signature": "${Base64.getEncoder().encodeToString(signature)}"
            }
        """.trimIndent()
    }

    private fun sign(payload: ByteArray): ByteArray {
        val signer = Signature.getInstance("Ed25519")
        signer.initSign(keyPair.private)
        signer.update(payload)
        return signer.sign()
    }

    private fun payload(
        schema: Int = 1,
        versionCode: Long = 9,
        serial: Long = 100,
        paused: Boolean = false,
        assets: List<String> = listOf(asset("universal"), asset("arm64-v8a")),
    ): String {
        return """
            {
              "schema": $schema,
              "channel": "stable",
              "generatedAt": "2026-12-04T12:00:00Z",
              "serial": $serial,
              "paused": $paused,
              "version": {
                "versionName": "1.8",
                "versionCode": $versionCode,
                "minSupportedVersionCode": 8,
                "releaseNotesUrl": "https://github.com/Sanjai52/Pocket/releases"
              },
              "assets": [${assets.joinToString(",")}]
            }
        """.trimIndent()
    }

    private fun asset(
        abi: String,
        url: String = "https://github.com/Sanjai52/Pocket/releases/download/v1.8/Pocket-$abi.apk",
        sha256: String = "a".repeat(64),
        sizeBytes: Long = 34_000_000,
        signerSha256: String = "b".repeat(64),
    ): String {
        return """
            {
              "abi": "$abi",
              "url": "$url",
              "sha256": "$sha256",
              "sizeBytes": $sizeBytes,
              "signerSha256": "$signerSha256"
            }
        """.trimIndent()
    }

    private class JdkEd25519Verifier : Ed25519Verifier {
        override fun verify(publicKey: ByteArray, message: ByteArray, signature: ByteArray): Boolean {
            return runCatching {
                val encoded = ED25519_SPKI_PREFIX + publicKey
                val key = KeyFactory.getInstance("Ed25519")
                    .generatePublic(X509EncodedKeySpec(encoded))
                val verifier = Signature.getInstance("Ed25519")
                verifier.initVerify(key)
                verifier.update(message)
                verifier.verify(signature)
            }.getOrDefault(false)
        }

        private companion object {
            val ED25519_SPKI_PREFIX = byteArrayOf(
                0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70, 0x03, 0x21, 0x00,
            )
        }
    }
}
