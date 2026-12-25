package app.finanzas.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import app.finanzas.parser.TxType

/** Asks once for notification permission (Android 13+). A denial keeps the notice inside the app. */
@Composable
fun PayrollPermission(alreadyAsked: Boolean, onAnswered: () -> Unit) {
    if (alreadyAsked || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onAnswered() }
    LaunchedEffect(Unit) {
        val permission = Manifest.permission.POST_NOTIFICATIONS
        if (ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED) {
            launcher.launch(permission)
        }
    }
}

/** New income form opened from the payroll notice: a raw argument without an evidence ID. */
fun payrollFormRoute(nowMs: Long): Route = Route(Dest.FORM, RAW_PREFIX + nowMs + PAYROLL_SUFFIX)

fun Route.isPayrollForm(): Boolean =
    dest == Dest.FORM && arg != null && arg.startsWith(RAW_PREFIX) && arg.endsWith(PAYROLL_SUFFIX)

private val PAYROLL_SUFFIX = "::" + TxType.INCOME.name
