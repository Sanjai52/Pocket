package `in`.marxen.pocket.update

fun interface UpdateFeedSource {
    fun fetch(): String
}

class HttpUpdateFeedSource(
    private val feedUrl: String = UpdateConfig.FEED_URL,
) : UpdateFeedSource {
    override fun fetch(): String {
        return HttpFetcher.readBytes(feedUrl, UpdateConfig.MAX_FEED_BYTES).decodeToString()
    }
}

sealed interface UpdateCheckResult {
    data class Available(
        val feedSerial: Long,
        val version: UpdateVersion,
        val asset: UpdateAsset,
    ) : UpdateCheckResult

    data class UpToDate(val feedSerial: Long) : UpdateCheckResult

    data class Paused(val feedSerial: Long, val message: String?) : UpdateCheckResult

    data class Rejected(val message: String) : UpdateCheckResult

    data class Failed(val message: String) : UpdateCheckResult

    data object Skipped : UpdateCheckResult
}

class UpdateChecker(
    private val source: UpdateFeedSource = HttpUpdateFeedSource(),
    private val verifier: UpdateFeedVerifier = UpdateFeedVerifier(),
    private val policy: UpdatePolicy = UpdatePolicy(),
) {
    fun check(device: UpdateDeviceState): UpdateCheckResult {
        val feed = try {
            verifier.verify(source.fetch())
        } catch (e: FeedVerificationException) {
            return UpdateCheckResult.Failed(e.message ?: "Update feed verification failed")
        } catch (e: Exception) {
            return UpdateCheckResult.Failed(e.message ?: "Update check failed")
        }

        return when (val decision = policy.evaluate(feed, device)) {
            is UpdateDecision.Available -> UpdateCheckResult.Available(
                feedSerial = feed.serial,
                version = decision.version,
                asset = decision.asset,
            )
            is UpdateDecision.UpToDate -> UpdateCheckResult.UpToDate(feed.serial)
            is UpdateDecision.Paused -> UpdateCheckResult.Paused(feed.serial, decision.message)
            is UpdateDecision.Rejected -> UpdateCheckResult.Rejected(decision.reason)
        }
    }
}
