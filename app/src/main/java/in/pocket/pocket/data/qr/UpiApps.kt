package `in`.marxen.pocket.data.qr

import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.Build
import java.util.Locale

data class UpiApp(
    val packageName: String,
    val label: String,
)

object UpiApps {
    private const val OWN_PACKAGE = "in.marxen.pocket"

    private val knownOrder = mapOf(
        "com.google.android.apps.nbu.paisa.user" to 0, // Google Pay
        "in.org.npci.upiapp" to 1, // BHIM
        "com.phonepe.app" to 2,
        "net.one97.paytm" to 3,
    )

    fun installed(packageManager: PackageManager): List<UpiApp> =
        resolveApps(packageManager, flags = 0) { it.activityInfo?.enabled != false }

    /**
     * Installed apps whose upi://pay handler is currently disabled, usually
     * until UPI registration finishes. They are still candidates for the QR
     * image picker because a separate image-share target may be enabled.
     */
    fun needingSetup(packageManager: PackageManager): List<UpiApp> {
        val enabledPackages = installed(packageManager).mapTo(mutableSetOf()) { it.packageName }
        return resolveApps(
            packageManager,
            flags = PackageManager.MATCH_DISABLED_COMPONENTS,
        ) { info ->
            val activity = info.activityInfo
            activity != null && !activity.enabled && activity.packageName !in enabledPackages
        }
    }

    /**
     * Apps that can actually receive the generated QR image. The candidate set
     * includes disabled upi:// handlers because those apps can still expose a
     * separate, enabled image-share target.
     */
    fun imageShareApps(packageManager: PackageManager): List<UpiApp> {
        val candidates = installed(packageManager) + needingSetup(packageManager)
        return onlyImageShareCapable(candidates) { packageName ->
            UpiShareIntent.canReceive(packageManager, packageName)
        }
    }

    internal fun onlyImageShareCapable(
        apps: List<UpiApp>,
        canReceive: (String) -> Boolean,
    ): List<UpiApp> = sortForDisplay(apps.filter { canReceive(it.packageName) })

    private fun resolveApps(
        packageManager: PackageManager,
        flags: Int,
        include: (ResolveInfo) -> Boolean,
    ): List<UpiApp> {
        val probe = Intent(Intent.ACTION_VIEW, Uri.parse("upi://pay"))
        // Do not require CATEGORY_DEFAULT: some UPI handlers expose the
        // upi://pay filter on a non-default activity. Direct package launches
        // below do not need a default handler either.
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(
                probe,
                PackageManager.ResolveInfoFlags.of(flags.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(probe, flags)
        }

        val apps = resolved.mapNotNull { info ->
            val packageName = info.activityInfo?.packageName ?: return@mapNotNull null
            if (packageName == OWN_PACKAGE || !include(info)) return@mapNotNull null
            val label = runCatching { info.loadLabel(packageManager).toString() }
                .getOrDefault(packageName)
                .ifBlank { packageName }
            UpiApp(packageName = packageName, label = label)
        }
        return sortForDisplay(apps)
    }

    internal fun sortForDisplay(apps: List<UpiApp>): List<UpiApp> =
        apps.distinctBy { it.packageName }
            .sortedWith(
                compareBy(
                    { knownOrder[it.packageName] ?: Int.MAX_VALUE },
                    { it.label.lowercase(Locale.ROOT) },
                ),
            )
}
