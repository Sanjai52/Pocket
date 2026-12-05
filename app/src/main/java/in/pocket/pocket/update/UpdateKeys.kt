package `in`.marxen.pocket.update

import java.util.Base64

/**
 * Release update-signing keys.
 *
 * This intentionally fails closed until the release key is provisioned. The value must be the
 * Base64 encoding of the raw 32-byte Ed25519 public key, not an X.509 SubjectPublicKeyInfo blob.
 */
object UpdateKeys {
    const val KEY_ID = "pocket-update-2026-01"

    private const val PUBLIC_KEY_BASE64 = "h6DvZtk7rmx+yP0KsADwObgg8fw7GkdPdC/CHXVGDqU="

    fun publicKeys(): Map<String, ByteArray> {
        if (PUBLIC_KEY_BASE64.isBlank()) return emptyMap()
        return runCatching {
            mapOf(KEY_ID to Base64.getDecoder().decode(PUBLIC_KEY_BASE64))
        }.getOrDefault(emptyMap())
    }
}
