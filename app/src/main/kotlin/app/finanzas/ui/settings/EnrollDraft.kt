package app.finanzas.ui.settings

import app.finanzas.capture.CaptureRoute

/** Initial values for the enrollment dialog. Held in memory only, not in saved state. */
data class EnrollDraft(val route: CaptureRoute, val key: String)
