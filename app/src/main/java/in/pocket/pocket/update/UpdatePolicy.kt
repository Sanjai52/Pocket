package `in`.marxen.pocket.update

class UpdatePolicy {
    fun evaluate(feed: UpdateFeed, device: UpdateDeviceState): UpdateDecision {
        if (feed.paused) return UpdateDecision.Paused(feed.message)

        if (feed.serial <= device.lastSerial) {
            return UpdateDecision.Rejected("Update feed serial is not newer")
        }

        val version = feed.version ?: return UpdateDecision.Rejected("Update feed has no version")
        if (version.versionCode <= device.currentVersionCode) return UpdateDecision.UpToDate

        if (version.minSupportedVersionCode > device.currentVersionCode) {
            return UpdateDecision.Rejected("This update requires a manual installation")
        }

        val asset = selectAsset(feed.assets, device.supportedAbis)
            ?: return UpdateDecision.Rejected("No compatible APK for this device")

        if (!asset.signerSha256.equals(device.installedSignerSha256, ignoreCase = true)) {
            return UpdateDecision.Rejected("APK signer does not match the installed app")
        }

        return UpdateDecision.Available(feed, version, asset)
    }

    private fun selectAsset(assets: List<UpdateAsset>, supportedAbis: List<String>): UpdateAsset? {
        supportedAbis.forEach { abi ->
            assets.firstOrNull { it.abi.equals(abi, ignoreCase = true) }?.let { return it }
        }
        return assets.firstOrNull { it.abi.equals("universal", ignoreCase = true) }
    }
}
