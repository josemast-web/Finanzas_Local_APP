package app.finanzas.backup

import app.finanzas.data.db.AccountDebitCardEntity
import app.finanzas.parser.CaptureSource
import app.finanzas.parser.TxType
import app.finanzas.security.BackupCrypto
import java.io.ByteArrayInputStream
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// BAK-01..03 at the JVM level: codec, crypto chain and validation; no live database involved.
class BackupCodecTest {
    private fun decodeOk(bytes: ByteArray) = (BackupCodec.decode(bytes) as DecodeResult.Ok).snapshot

    @Test
    fun roundTripKeepsEveryIdAndValue() {
        val original = Samples.snapshot()
        assertEquals(original, decodeOk(BackupCodec.encode(original)))
        assertNull(BackupValidator.validate(original))
    }

    @Test
    fun encryptedChainRoundTrip() {
        val pass = "synthetic-test-passphrase-only".toCharArray()
        val sealed = BackupCrypto.encrypt(BackupCodec.encode(Samples.snapshot()), pass)
        val plain = BackupCrypto.decrypt(sealed, pass)
        assertArrayEquals(BackupCodec.encode(Samples.snapshot()), plain)
        assertEquals(Samples.snapshot(), decodeOk(plain))
    }

    @Test
    fun versionOneBackupGetsStartOfDayAnchorWithoutLosingAccounts() {
        val v1 = String(BackupCodec.encode(Samples.snapshot()))
            .replace("\"schemaVersion\":${BackupSnapshot.SCHEMA_VERSION}", "\"schemaVersion\":1")
            .replace("\"openingAt\":\"2026-01-01T00:00:00\",", "")
            .replace("\"debitCardLast4\":null,", "")
        val decoded = decodeOk(v1.toByteArray())
        assertEquals(BackupSnapshot.SCHEMA_VERSION, decoded.schemaVersion)
        assertTrue(decoded.accounts.all { it.openingAt == "2026-01-01T00:00:00" })
        assertNull(BackupValidator.validate(decoded))
    }

    @Test
    fun olderBackupsMigrateCardMappingsAndVersionFourKeepsMultipleCards() {
        val withCards = Samples.snapshot().copy(
            debitCards = listOf(AccountDebitCardEntity("a1", "5678"), AccountDebitCardEntity("a1", "4321"))
        )
        assertEquals(withCards, decodeOk(BackupCodec.encode(withCards)))
        assertNull(BackupValidator.validate(withCards))
        val v2 = String(BackupCodec.encode(Samples.snapshot()))
            .replace("\"schemaVersion\":${BackupSnapshot.SCHEMA_VERSION}", "\"schemaVersion\":2")
            .replace(Regex("\"debitCardLast4\":(?:\"[0-9]{4}\"|null),"), "")
        val decodedV2 = decodeOk(v2.toByteArray())
        assertTrue(decodedV2.debitCards.isEmpty())
        assertNull(BackupValidator.validate(decodedV2))
        val legacy = Samples.snapshot().copy(
            accounts = Samples.snapshot().accounts.map { a ->
                if (a.id == "a1") a.copy(debitCardLast4 = "5678") else a
            }
        )
        val v3 = String(BackupCodec.encode(legacy))
            .replace("\"schemaVersion\":${BackupSnapshot.SCHEMA_VERSION}", "\"schemaVersion\":3")
        val decodedV3 = decodeOk(v3.toByteArray())
        assertEquals(listOf(AccountDebitCardEntity("a1", "5678")), decodedV3.debitCards)
        assertTrue(decodedV3.accounts.all { it.debitCardLast4 == null })
        assertNull(BackupValidator.validate(decodedV3))
        assertEquals(
            "CARD_LAST4",
            BackupValidator.validate(
                withCards.copy(debitCards = listOf(AccountDebitCardEntity("a1", "12345")))
            )
        )
    }

    @Test
    fun malformedAndFutureVersionsFail() {
        assertEquals(BackupError.MALFORMED_JSON, (BackupCodec.decode("{".toByteArray()) as DecodeResult.Failed).error)
        assertEquals(BackupError.MALFORMED_JSON, (BackupCodec.decode("[]".toByteArray()) as DecodeResult.Failed).error)
        val future = String(
            BackupCodec.encode(Samples.snapshot())
        ).replace("\"schemaVersion\":${BackupSnapshot.SCHEMA_VERSION}", "\"schemaVersion\":10")
        assertEquals(
            BackupError.UNSUPPORTED_SCHEMA,
            (BackupCodec.decode(future.toByteArray()) as DecodeResult.Failed).error
        )
        val badEnum = String(BackupCodec.encode(Samples.snapshot())).replace("\"SAVINGS\"", "\"BITCOIN\"")
        assertEquals(
            BackupError.MALFORMED_JSON,
            (BackupCodec.decode(badEnum.toByteArray()) as DecodeResult.Failed).error
        )
        val badType = String(
            BackupCodec.encode(Samples.snapshot())
        ).replace("\"amountMinor\":500000", "\"amountMinor\":\"500000\"")
        assertEquals(
            BackupError.MALFORMED_JSON,
            (BackupCodec.decode(badType.toByteArray()) as DecodeResult.Failed).error
        )
    }

    @Test
    fun validatorRejectsInconsistentContent() {
        val s = Samples.snapshot()
        assertEquals(
            "DUP_TRANSACTION",
            BackupValidator.validate(
                s.copy(
                    transactions =
                    s.transactions + s.transactions[0]
                )
            )
        )
        assertEquals(
            "REF_ACCOUNT",
            BackupValidator.validate(s.copy(transactions = s.transactions.map { it.copy(accountId = "missing") }))
        )
        assertEquals(
            "REF_CATEGORY",
            BackupValidator.validate(s.copy(transactions = s.transactions.map { it.copy(categoryId = "missing") }))
        )
        assertEquals(
            "TX_AMOUNT",
            BackupValidator.validate(
                s.copy(
                    transactions = s.transactions.map {
                        it.copy(amountMinor = 0)
                    }
                )
            )
        )
        val unequal = s.transactions.map { if (it.id == "t3") it.copy(amountMinor = 1) else it }
        assertEquals("TRANSFER_AMOUNT", BackupValidator.validate(s.copy(transactions = unequal)))
        val sameAccount = s.transactions.map { if (it.id == "t3") it.copy(accountId = "a1") else it }
        assertEquals("TRANSFER_ACCOUNTS", BackupValidator.validate(s.copy(transactions = sameAccount)))
        val wrongType = s.transactions.map { if (it.id == "t3") it.copy(type = TxType.INCOME) else it }
        assertEquals("TRANSFER_TYPE", BackupValidator.validate(s.copy(transactions = wrongType)))
        assertEquals("CURRENCY", BackupValidator.validate(s.copy(currency = "USD")))
    }

    @Test
    fun validatorRejectsUnsanitizedEvidence() {
        val s = Samples.snapshot()
        val leaked = s.rawMessages.map {
            it.copy(sanitizedBody = it.sanitizedBody?.replace("*XXXXXX2233", "*3000002233"))
        }
        assertEquals("UNSANITIZED_EVIDENCE", BackupValidator.validate(s.copy(rawMessages = leaked)))
        val free = s.rawMessages.map { it.copy(sanitizedBody = "texto libre personal") }
        assertEquals("UNSANITIZED_EVIDENCE", BackupValidator.validate(s.copy(rawMessages = free)))
    }

    @Test
    fun validatorAcceptsOnlyCanonicalPaymentAndNotificationEvidence() {
        val s = Samples.snapshot()
        val payment = s.rawMessages.single().copy(
            sanitizedBody = "Bancolombia: Pagaste \$1,234.00 desde tu producto *1234 el 28/10/2026 07:33:11"
        )
        val timed = s.transactions.map { it.copy(occurredAt = "2026-10-28T07:33:11") }
        assertNull(BackupValidator.validate(s.copy(rawMessages = listOf(payment), transactions = timed)))
        val nu = payment.copy(
            bankId = "nu",
            sourceKind = CaptureSource.NOTIFICATION,
            sanitizedBody = "Nu: Enviaste \$2.000,00"
        )
        assertNull(BackupValidator.validate(s.copy(rawMessages = listOf(nu))))
        val nequi = nu.copy(bankId = "nequi", sanitizedBody = "Nequi: Envio de plata exitoso \$1.000")
        assertNull(BackupValidator.validate(s.copy(rawMessages = listOf(nequi))))
        val leak = nu.copy(sanitizedBody = "Nu: Enviaste \$2.000,00 a NOMBRE PRUEBA")
        assertEquals("UNSANITIZED_EVIDENCE", BackupValidator.validate(s.copy(rawMessages = listOf(leak))))
    }

    @Test
    fun boundedReadRejectsOversizedInput() {
        assertEquals(10, BackupService.readBounded(ByteArrayInputStream(ByteArray(10)), limit = 10)?.size)
        assertNull(BackupService.readBounded(ByteArrayInputStream(ByteArray(11)), limit = 10))
        assertTrue(BackupService.readBounded(ByteArrayInputStream(ByteArray(0)), limit = 10)!!.isEmpty())
    }
}
