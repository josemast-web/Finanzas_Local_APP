package app.finanzas.capture

import android.content.pm.PackageManager
import android.os.Build
import app.finanzas.parser.AmountFormat

/** Exact bank packages observed on the owner's device; only installed packages are enrolled. */
object InstalledBankApps {
    val observedSms = listOf(
        EnrolledSource(CaptureRoute.SMS, "85540", "Bancolombia", SupportedBanks.BANCOLOMBIA, AmountFormat.US),
        EnrolledSource(CaptureRoute.SMS, "85784", "Bancolombia", SupportedBanks.BANCOLOMBIA, AmountFormat.US),
        EnrolledSource(CaptureRoute.SMS, "87400", "Bancolombia", SupportedBanks.BANCOLOMBIA, AmountFormat.US),
        EnrolledSource(CaptureRoute.SMS, "85286", "Bancolombia", SupportedBanks.BANCOLOMBIA, AmountFormat.US)
    )

    val known = listOf(
        EnrolledSource(
            CaptureRoute.NOTIFICATION,
            "co.com.bancolombia.personas.superapp",
            "Bancolombia",
            SupportedBanks.BANCOLOMBIA,
            AmountFormat.US
        ),
        EnrolledSource(
            CaptureRoute.NOTIFICATION,
            "com.nequi.MobileApp",
            "Nequi",
            SupportedBanks.NEQUI,
            AmountFormat.CO
        ),
        EnrolledSource(
            CaptureRoute.NOTIFICATION,
            "com.nu.production",
            "Nu",
            SupportedBanks.NU,
            AmountFormat.CO
        )
    )

    fun installed(packageManager: PackageManager): Set<String> = known.mapNotNull { source ->
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(source.key, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(source.key, 0)
            }
            source.key
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }.toSet()
}
