package app.finanzas.capture

import android.app.Notification
import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.finanzas.FinanzasApp
import app.finanzas.data.db.AccountEntity
import app.finanzas.data.db.AccountType
import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.TimeBasis
import app.finanzas.parser.AmountFormat
import app.finanzas.parser.CaptureSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationCaptureTest {
    private suspend fun setProbeBank(bankId: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(context.packageName == "app.finanzas.probe")
        val sources = (context.applicationContext as FinanzasApp).container.sources
        val current = sources.classify(CaptureRoute.NOTIFICATION, "com.android.shell")
        assertNotNull(current)
        assertEquals(
            app.finanzas.data.EnrollResult.ADDED,
            sources.update(current ?: return, "Probe", bankId, AmountFormat.CO)
        )
    }

    @Test
    fun extractsCommonVisibleFieldsWithoutInventingRedactedText() {
        val samples = listOf(
            Notification.EXTRA_BIG_TEXT to "big",
            Notification.EXTRA_TEXT to "text",
            Notification.EXTRA_SUB_TEXT to "sub",
            Notification.EXTRA_TITLE to "title"
        )
        samples.forEach { (key, value) ->
            assertEquals(value, NotificationTextExtractor.extract(Bundle().apply { putCharSequence(key, value) }))
        }
        val lines = Bundle().apply {
            putCharSequenceArray(Notification.EXTRA_TEXT_LINES, arrayOf("first", "second"))
        }
        assertEquals("first\nsecond", NotificationTextExtractor.extract(lines))
        val messages = Bundle().apply {
            putParcelableArray(
                Notification.EXTRA_MESSAGES,
                arrayOf(
                    Bundle().apply {
                        putCharSequence("text", "message")
                    }
                )
            )
        }
        assertEquals("message", NotificationTextExtractor.extract(messages))
        assertEquals(null, NotificationTextExtractor.extract(Bundle()))
        val nu = Bundle().apply {
            putCharSequence(Notification.EXTRA_TITLE, "Enviaste \$2.000,00")
            putCharSequence(Notification.EXTRA_TEXT, "Le enviaste a NOMBRE PRUEBA en su cuenta de Bancolombia.")
        }
        assertEquals(
            "Enviaste \$2.000,00\nLe enviaste a NOMBRE PRUEBA en su cuenta de Bancolombia.",
            NotificationTextExtractor.extractCandidates(nu).first()
        )
    }

    /** Only runs in the isolated probe package; never opens the owner's ledger. */
    @Test
    fun prepareProbe() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(context.packageName == "app.finanzas.probe")
        val container = (context.applicationContext as FinanzasApp).container
        if (container.database.accounts().get("notification-probe-account") ==
            null
        ) {
            container.database.accounts().insert(
                AccountEntity(
                    id = "notification-probe-account", label = "Probe", type = AccountType.SAVINGS,
                    owned = true, bankId = SupportedBanks.BANCOLOMBIA, last4 = "1234", currency = "COP",
                    openingBalanceMinor = 0, openingDate = "2026-01-01", archived = false, createdAtMs = 1
                )
            )
        }
        val enroll = container.sources.enroll(
            CaptureRoute.NOTIFICATION,
            "com.android.shell",
            "Probe",
            SupportedBanks.BANCOLOMBIA,
            AmountFormat.US
        )
        assertTrue(enroll == app.finanzas.data.EnrollResult.ADDED || enroll == app.finanzas.data.EnrollResult.DUPLICATE)
    }

    @Test
    fun verifyProbeNotificationAndUpdate() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(context.packageName == "app.finanzas.probe")
        val container = (context.applicationContext as FinanzasApp).container
        val snapshot = container.backup.snapshot()
        val raw = snapshot.rawMessages.filter { it.sourceKind == CaptureSource.NOTIFICATION }
        assertTrue(raw.isNotEmpty())
        assertNotNull(raw.first().sanitizedBody)
        assertTrue(raw.all { it.sourceKey == "com.android.shell" })
        assertTrue(raw.all { it.sanitizedBody?.contains("876543211234") == false })
        assertTrue(raw.all { it.sanitizedBody?.contains("123456782233") == false })
        assertTrue(raw.any { it.sanitizedBody?.contains("COP 5000.00") == true })
        assertTrue(container.diagnostics.state.first().notification.enrolledCount >= 3)
        assertTrue(snapshot.transactions.any { it.status == LedgerStatus.CONFIRMED })
        assertTrue(snapshot.transactions.size <= 3)
    }

    @Test
    fun prepareNequiProbe() = runBlocking { setProbeBank(SupportedBanks.NEQUI) }

    @Test
    fun verifyNequiProbe() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(context.packageName == "app.finanzas.probe")
        val snapshot = (context.applicationContext as FinanzasApp).container.backup.snapshot()
        assertTrue(snapshot.rawMessages.any { it.sanitizedBody == "Nequi: Envio de plata exitoso \$1.000" })
        assertTrue(
            snapshot.transactions.any {
                it.amountMinor == 100_000L &&
                    it.status == LedgerStatus.PENDING &&
                    it.timeBasis == TimeBasis.SOURCE_FALLBACK &&
                    it.accountId == null
            }
        )
    }

    @Test
    fun prepareNuProbe() = runBlocking { setProbeBank(SupportedBanks.NU) }

    @Test
    fun verifyNuProbe() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(context.packageName == "app.finanzas.probe")
        val snapshot = (context.applicationContext as FinanzasApp).container.backup.snapshot()
        assertTrue(snapshot.rawMessages.any { it.sanitizedBody == "Nu: Enviaste \$2.000,00" })
        assertTrue(snapshot.rawMessages.all { it.sanitizedBody?.contains("NOMBRE") == false })
        assertTrue(
            snapshot.transactions.any {
                it.amountMinor == 200_000L &&
                    it.status == LedgerStatus.PENDING &&
                    it.timeBasis == TimeBasis.SOURCE_FALLBACK &&
                    it.accountId == null
            }
        )
    }
}
