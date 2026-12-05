package `in`.marxen.pocket.update

import kotlinx.serialization.Serializable

@Serializable
data class SignedFeedEnvelope(
    val keyId: String,
    val payload: String,
    val signature: String,
)

@Serializable
data class UpdateFeed(
    val schema: Int,
    val channel: String,
    val generatedAt: String,
    val serial: Long,
    val paused: Boolean = false,
    val message: String? = null,
    val version: UpdateVersion? = null,
    val assets: List<UpdateAsset> = emptyList(),
)

@Serializable
data class UpdateVersion(
    val versionName: String,
    val versionCode: Long,
    val minSupportedVersionCode: Long = 0,
    val releaseNotesUrl: String? = null,
)

@Serializable
data class UpdateAsset(
    val abi: String,
    val url: String,
    val sha256: String,
    val sizeBytes: Long,
    val signerSha256: String,
)

data class StagedUpdate(
    val versionCode: Long,
    val versionName: String,
    val path: String,
    val sha256: String,
    val signerSha256: String,
    val feedSerial: Long,
)

data class UpdateDeviceState(
    val currentVersionCode: Long,
    val lastSerial: Long,
    val supportedAbis: List<String>,
    val installedSignerSha256: String,
)

sealed interface UpdateDecision {
    data object UpToDate : UpdateDecision

    data class Available(
        val feed: UpdateFeed,
        val version: UpdateVersion,
        val asset: UpdateAsset,
    ) : UpdateDecision

    data class Paused(val message: String?) : UpdateDecision

    data class Rejected(val reason: String) : UpdateDecision
}

object UpdateConfig {
    const val SCHEMA = 1
    const val CHANNEL = "stable"
    const val FEED_URL = "https://github.com/Sanjai52/Pocket/releases/download/update-feed/stable.json"
    const val MAX_FEED_BYTES = 64 * 1024
    const val MAX_APK_BYTES = 64L * 1024 * 1024
    const val CHECK_INTERVAL_HOURS = 12L
    const val UPDATE_JOB_ID = 7100

    val ALLOWED_ABIS = setOf("universal", "arm64-v8a", "armeabi-v7a", "x86_64", "x86")

    private val DOWNLOAD_HOST_SUFFIXES = listOf("github.com", "githubusercontent.com")

    fun isAllowedDownloadHost(host: String): Boolean {
        return DOWNLOAD_HOST_SUFFIXES.any { allowed ->
            host.equals(allowed, ignoreCase = true) ||
                host.endsWith(".$allowed", ignoreCase = true)
        }
    }
}

sealed class FeedVerificationException(message: String) : Exception(message) {
    class InvalidEnvelope(message: String) : FeedVerificationException(message)
    class UnknownKey(val keyId: String) : FeedVerificationException("Unknown update signing key: $keyId")
    class InvalidSignature : FeedVerificationException("Update feed signature verification failed")
    class InvalidFeed(message: String) : FeedVerificationException(message)
}
