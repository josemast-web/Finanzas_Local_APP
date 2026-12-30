package app.finanzas.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.finanzas.backup.BackupError
import app.finanzas.backup.BackupResult
import app.finanzas.backup.BackupService
import app.finanzas.backup.BackupValidator
import app.finanzas.capture.CaptureInput
import app.finanzas.capture.CaptureNative
import app.finanzas.capture.CaptureRoute
import app.finanzas.capture.EnrolledSource
import app.finanzas.capture.FingerprintKeys
import app.finanzas.capture.IngestOutcome
import app.finanzas.capture.IngestionPipeline
import app.finanzas.capture.PendingReclassifier
import app.finanzas.capture.SupportedBanks
import app.finanzas.data.db.AccountDebitCardEntity
import app.finanzas.data.db.AccountEntity
import app.finanzas.data.db.AccountType
import app.finanzas.data.db.CategoryEntity
import app.finanzas.data.db.CategoryKind
import app.finanzas.data.db.FinanzasDatabase
import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.Origin
import app.finanzas.data.db.PendingReason
import app.finanzas.data.db.TimeBasis
import app.finanzas.data.db.TransactionEntity
import app.finanzas.domain.AccountBalance
import app.finanzas.domain.ExpenseCategoryNote
import app.finanzas.domain.MonthSummary
import app.finanzas.domain.Movement
import app.finanzas.domain.SummaryCalculator
import app.finanzas.domain.TimedMovement
import app.finanzas.parser.AmountFormat
import app.finanzas.parser.TxType
import java.security.KeyStore
import java.time.Instant
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Runs against a temporary Room database. It never opens the owner's database. */
@RunWith(AndroidJUnit4::class)
class AndroidDatabaseTest {
    private lateinit var db: FinanzasDatabase
    private lateinit var ledger: LedgerRepository
    private lateinit var undo: UndoRepository
    private lateinit var backup: BackupService
    private lateinit var restoreLock: Mutex

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, FinanzasDatabase::class.java).build()
        restoreLock = Mutex()
        ledger = LedgerRepository(db, restoreLock)
        undo = UndoRepository(db, restoreLock)
        backup = BackupService(db, restoreLock, "android-test")
    }

    @After
    fun tearDown() {
        db.close()
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (1..2).forEach { epoch ->
            val alias = TEST_KEY_PREFIX + epoch
            if (store.containsAlias(alias)) store.deleteEntry(alias)
        }
    }

    @Test
    fun transferPairAndDiscardAreAtomic() = runBlocking {
        db.accounts().insert(account("a1"))
        db.accounts().insert(account("a2"))
        val input = MovementInput(
            TxType.TRANSFER_OUT,
            "a1",
            "a2",
            150_000,
            LocalDateTime.of(2026, 11, 9, 10, 0),
            null,
            "prueba"
        )

        assertEquals(LedgerResult.Ok, ledger.createManual(input))
        val created = backup.snapshot()
        assertEquals(2, created.transactions.size)
        assertEquals(1, created.transferGroups.size)
        val group = created.transferGroups.single()
        val out = created.transactions.single { it.id == group.outTransactionId }
        val incoming = created.transactions.single { it.id == group.inTransactionId }
        assertEquals("a1", out.accountId)
        assertEquals("a2", incoming.accountId)
        assertEquals(TxType.TRANSFER_OUT, out.type)
        assertEquals(TxType.TRANSFER_IN, incoming.type)
        assertEquals(group.id, out.transferGroupId)
        assertEquals(group.id, incoming.transferGroupId)
        val summary = SummaryCalculator.compute(
            created.transactions.map {
                Movement(it.type, it.amountMinor, it.status, it.categoryId)
            }
        ) as MonthSummary.Ok
        assertEquals(0L, summary.incomeMinor)
        assertEquals(0L, summary.expenseMinor)

        assertEquals(LedgerResult.Ok, ledger.discard(out.id, delete = true))
        val discarded = backup.snapshot()
        assertTrue(discarded.transactions.all { it.status == LedgerStatus.DELETED })
        assertEquals(2, discarded.decisions.size)
    }

    @Test
    fun discardedMovementsReturnToTheirOwnStatus() = runBlocking {
        db.accounts().insert(account("a1"))
        db.accounts().insert(account("a2"))
        val pending = transaction("pending", "a1", TxType.INCOME)
            .copy(status = LedgerStatus.PENDING, pendingReason = PendingReason.INCOME_REVIEW)
        db.transactions().insert(pending)
        db.transactions().insert(transaction("booked", "a1", TxType.EXPENSE))
        listOf("pending", "booked").forEach { id ->
            assertEquals(LedgerResult.Ok, ledger.discard(id, delete = false))
            assertEquals(LedgerResult.Ok, undo.restore(id))
            assertEquals(LedgerResult.Invalid("UNDO_STALE"), undo.restore(id))
        }
        assertEquals(LedgerStatus.PENDING, db.transactions().get("pending")?.status)
        assertEquals(PendingReason.INCOME_REVIEW, db.transactions().get("pending")?.pendingReason)
        assertEquals(LedgerStatus.CONFIRMED, db.transactions().get("booked")?.status)
        // The history keeps the ignore and the later restore.
        assertEquals(4, backup.snapshot().decisions.size)

        val transfer = MovementInput(
            TxType.TRANSFER_OUT,
            "a1",
            "a2",
            150_000,
            LocalDateTime.of(2026, 11, 9, 10, 0),
            null,
            null
        )
        assertEquals(LedgerResult.Ok, ledger.createManual(transfer))
        val legs = backup.snapshot().transferGroups.single().let { listOf(it.outTransactionId, it.inTransactionId) }
        assertEquals(LedgerResult.Ok, ledger.discard(legs.first(), delete = true))
        assertEquals(LedgerResult.Ok, undo.restore(legs.last()))
        assertTrue(legs.all { db.transactions().get(it)?.status == LedgerStatus.CONFIRMED })
    }

    @Test
    fun undoConfirmReturnsOnlyUntouchedMovements() = runBlocking {
        db.accounts().insert(account("a1"))
        val before = listOf("one", "two").map { id ->
            transaction(id, "a1", TxType.INCOME)
                .copy(status = LedgerStatus.PENDING, pendingReason = PendingReason.INCOME_REVIEW)
        }
        before.forEach { db.transactions().insert(it) }
        assertEquals(2, ledger.confirmMany(before.map { it.id }))
        assertEquals(1, ledger.setCategory(listOf("two"), incomeCategory()))
        assertEquals(LedgerResult.Invalid("UNDO_STALE"), undo.undoConfirm(before))
        assertEquals(LedgerStatus.PENDING, db.transactions().get("one")?.status)
        assertEquals(PendingReason.INCOME_REVIEW, db.transactions().get("one")?.pendingReason)
        assertEquals(LedgerStatus.CONFIRMED, db.transactions().get("two")?.status)
    }

    @Test
    fun ignoredMessageCanBeRestoredAndReimportNeverRestoresIt() = runBlocking {
        val pipeline =
            IngestionPipeline(db, FingerprintKeys(db.keyEpochs(), aliasPrefix = TEST_KEY_PREFIX), restoreLock)
        val source =
            EnrolledSource(CaptureRoute.SMS, "SYNTHBANK", "Synthetic", SupportedBanks.BANCOLOMBIA, AmountFormat.US)
        val at = Instant.parse("2026-09-27T01:08:00Z").toEpochMilli()
        val input = CaptureInput(
            CaptureRoute.SMS,
            source.key,
            "Bancolombia: texto sintetico sin plantilla",
            at,
            at,
            CaptureNative("", "", imported = true)
        )
        pipeline.ingest(input, source)
        val raw = db.evidence().observePendingRaw().first().single()
        assertEquals(LedgerResult.Ok, undo.ignoreRawMessages(listOf(raw.id)))
        assertEquals(IngestOutcome.DUPLICATE, pipeline.ingest(input, source))
        assertTrue(db.evidence().observePendingRaw().first().isEmpty())
        assertEquals(listOf(raw.id), db.evidence().observeIgnoredRaw().first().map { it.id })
        assertEquals(LedgerResult.Ok, undo.restoreRawMessages(listOf(raw.id)))
        assertEquals(listOf(raw.id), db.evidence().observePendingRaw().first().map { it.id })
        assertEquals(LedgerResult.Invalid("NOT_FOUND"), undo.restoreRawMessages(listOf(raw.id)))
    }

    @Test
    fun unpairedCapturedTransferCannotBeConfirmed() = runBlocking {
        db.accounts().insert(account("a1"))
        db.transactions().insert(
            transaction("captured", "a1", TxType.TRANSFER_OUT).copy(
                status = LedgerStatus.PENDING,
                pendingReason = PendingReason.NEEDS_CLASSIFICATION,
                origin = Origin.CAPTURED
            )
        )

        assertEquals(LedgerResult.Invalid("TRANSFER_PAIR_REQUIRED"), ledger.confirm("captured"))
        assertEquals(LedgerStatus.PENDING, db.transactions().get("captured")?.status)
        assertTrue(backup.snapshot().decisions.isEmpty())
    }

    @Test
    fun nuAndNequiNotificationsCreatePrivatePendingTransfers() = runBlocking {
        val pipeline = IngestionPipeline(
            db,
            FingerprintKeys(db.keyEpochs(), aliasPrefix = TEST_KEY_PREFIX),
            restoreLock
        )
        val postedAt = Instant.parse("2026-11-09T22:58:00Z").toEpochMilli()
        val examples = listOf(
            SupportedBanks.NEQUI to (
                "Envío de plata exitoso\nTe contamos que el envío de plata por \$1.000 fue exitoso. " +
                    "Puedes revisar en tus movimientos el detalle del envío."
                ),
            SupportedBanks.NU to (
                "Enviaste \$2.000,00\nLe enviaste a NOMBRE PRUEBA en su cuenta de Bancolombia."
                )
        )
        examples.forEachIndexed { index, (bank, body) ->
            val source = EnrolledSource(CaptureRoute.NOTIFICATION, "app.synthetic.$bank", bank, bank, AmountFormat.CO)
            val input = CaptureInput(
                CaptureRoute.NOTIFICATION,
                source.key,
                body,
                postedAt + index,
                postedAt + index,
                CaptureNative("notification-$index", "")
            )
            assertEquals(IngestOutcome.STORED_PENDING, pipeline.ingest(input, source))
            assertEquals(IngestOutcome.DUPLICATE, pipeline.ingest(input, source))
        }
        val snapshot = backup.snapshot()
        assertEquals(2, snapshot.transactions.size)
        assertEquals(setOf(100_000L, 200_000L), snapshot.transactions.map { it.amountMinor }.toSet())
        assertTrue(snapshot.transactions.all { it.status == LedgerStatus.PENDING && it.accountId == null })
        assertTrue(snapshot.transactions.all { it.timeBasis == TimeBasis.SOURCE_FALLBACK })
        assertTrue(snapshot.rawMessages.all { it.sanitizedBody?.contains("NOMBRE") == false })
    }

    @Test
    fun failedRestoreRollsBackAndValidRestoreKeepsIds() = runBlocking {
        db.accounts().insert(account("a1"))
        db.transactions().insert(transaction("original", "a1", TxType.EXPENSE))
        val original = backup.snapshot()
        val invalid = original.copy(accounts = emptyList())

        assertEquals(BackupResult.Failed(BackupError.INVALID_CONTENT, "REF_ACCOUNT"), backup.apply(invalid))
        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER synthetic_restore_failure BEFORE INSERT ON ledger_transaction BEGIN SELECT " +
                "RAISE(ABORT, 'SYNTHETIC_FAILURE'); END"
        )
        assertEquals(BackupResult.Failed(BackupError.RESTORE_FAILED), backup.apply(original))
        db.openHelper.writableDatabase.execSQL("DROP TRIGGER synthetic_restore_failure")
        assertEquals(original.accounts, backup.snapshot().accounts)
        assertEquals(original.transactions, backup.snapshot().transactions)

        db.transactions().insert(transaction("new", "a1", TxType.INCOME))
        val result = backup.apply(original)
        assertTrue(result is BackupResult.Ok)
        val restored = backup.snapshot()
        assertEquals(listOf("original"), restored.transactions.map { it.id })
        assertNotNull(db.transactions().get("original"))
        assertEquals(null, db.transactions().get("new"))
    }

    @Test
    fun repeatedCaptureIsIdempotentButDistinctSourceTimeIsRetained() = runBlocking {
        db.accounts().insert(account("a1").copy(last4 = "1234"))
        val pipeline = IngestionPipeline(
            db,
            FingerprintKeys(db.keyEpochs(), aliasPrefix = TEST_KEY_PREFIX),
            restoreLock
        )
        val source = EnrolledSource(
            CaptureRoute.SMS,
            "SYNTHBANK",
            "Synthetic",
            SupportedBanks.BANCOLOMBIA,
            AmountFormat.US
        )
        val sourceTime = Instant.parse("2026-10-25T15:21:00Z").toEpochMilli()
        val body = "Bancolombia: Transferiste \$5,000.00 desde tu cuenta *1234 " +
            "a la cuenta *XXXXXX2233 el 25/10/26 a las 10:21"
        val input = CaptureInput(CaptureRoute.SMS, source.key, body, sourceTime, sourceTime, CaptureNative("", ""))

        val outcomes = coroutineScope {
            listOf(
                async(Dispatchers.Default) { pipeline.ingest(input, source) },
                async(Dispatchers.Default) { pipeline.ingest(input, source) }
            ).awaitAll()
        }
        assertEquals(setOf(IngestOutcome.STORED_CONFIRMED, IngestOutcome.DUPLICATE), outcomes.toSet())
        val once = backup.snapshot()
        assertEquals(1, once.rawMessages.size)
        assertEquals(1, once.aliases.size)
        assertEquals(1, once.transactions.size)
        assertEquals(1, once.evidence.size)
        assertEquals(LedgerStatus.CONFIRMED, once.transactions.single().status)
        assertEquals(ExpenseCategoryNote.TEXT, once.transactions.single().note)

        val importedSame = CaptureInput(
            CaptureRoute.SMS,
            source.key,
            body,
            sourceTime,
            sourceTime + 60_000,
            CaptureNative("", "", imported = true)
        )
        assertEquals(IngestOutcome.DUPLICATE, pipeline.ingest(importedSame, source))
        assertEquals(once.rawMessages.map { it.id }, backup.snapshot().rawMessages.map { it.id })

        val distinct = CaptureInput(
            CaptureRoute.SMS,
            source.key,
            body,
            sourceTime + 1_000,
            sourceTime + 1_000,
            CaptureNative("", "", imported = true)
        )
        assertEquals(IngestOutcome.STORED_PENDING, pipeline.ingest(distinct, source))
        val twice = backup.snapshot()
        assertEquals(2, twice.rawMessages.size)
        assertEquals(2, twice.aliases.size)
        assertEquals(2, twice.transactions.size)
        assertEquals(2, twice.evidence.size)
        assertEquals(Origin.IMPORTED, twice.transactions.single { it.origin == Origin.IMPORTED }.origin)
        assertEquals(
            PendingReason.POSSIBLE_DUPLICATE,
            twice.transactions.single {
                it.origin == Origin.IMPORTED
            }.pendingReason
        )
    }

    @Test
    fun screenshotStyleSmsPaymentStaysPrivateAndConfirmed() = runBlocking {
        db.accounts().insert(account("payment-account").copy(last4 = "1234", bankId = SupportedBanks.BANCOLOMBIA))
        val pipeline = IngestionPipeline(
            db,
            FingerprintKeys(db.keyEpochs(), aliasPrefix = TEST_KEY_PREFIX),
            restoreLock
        )
        val source = EnrolledSource(
            CaptureRoute.SMS,
            "SYNTHPAY",
            "Synthetic payment",
            SupportedBanks.BANCOLOMBIA,
            AmountFormat.US
        )
        val body = "Bancolombia: Pagaste \$1,234.00 a COMERCIO DE PRUEBA desde tu producto 1234 " +
            "el 28/10/2026 07:33:11. ¿Dudas? Llamanos al 6000000000. Estamos cerca"
        val at = Instant.parse("2026-10-28T12:33:11Z").toEpochMilli()
        val input = CaptureInput(CaptureRoute.SMS, source.key, body, at, at, CaptureNative("", ""))
        assertEquals(IngestOutcome.STORED_CONFIRMED, pipeline.ingest(input, source))
        assertEquals(IngestOutcome.DUPLICATE, pipeline.ingest(input, source))
        val snapshot = backup.snapshot()
        val raw = snapshot.rawMessages.single()
        val tx = snapshot.transactions.single()
        assertTrue(raw.sanitizedBody?.contains("COMERCIO") == false)
        assertTrue(raw.sanitizedBody?.contains("6000000000") == false)
        assertEquals(TxType.EXPENSE, tx.type)
        assertEquals(8, raw.parserVersion)
        assertEquals(123_400L, tx.amountMinor)
        assertEquals("payment-account", tx.accountId)
        assertEquals("2026-10-28T07:33:11", tx.occurredAt)
        assertEquals(LedgerStatus.CONFIRMED, tx.status)
        assertEquals(null, tx.pendingReason)
        assertEquals(ExpenseCategoryNote.TEXT, tx.note)
        assertEquals(null, BackupValidator.validate(snapshot))
        val review = MovementInput(
            TxType.EXPENSE,
            "payment-account",
            null,
            123_400L,
            LocalDateTime.of(2026, 10, 28, 7, 33),
            null,
            null
        )
        assertEquals(LedgerResult.Ok, ledger.edit(tx.id, review, confirm = true))
        assertEquals("2026-10-28T07:33:11", db.transactions().get(tx.id)?.occurredAt)
    }

    @Test
    fun firstImportBooksExpensesAndKeepsIncomeForBulkReview() = runBlocking {
        db.accounts().insert(account("a1").copy(last4 = "1234", bankId = SupportedBanks.BANCOLOMBIA))
        db.categories().insert(CategoryEntity("expense", "Gastos varios", CategoryKind.EXPENSE, 1, false, false))
        val pipeline =
            IngestionPipeline(db, FingerprintKeys(db.keyEpochs(), aliasPrefix = TEST_KEY_PREFIX), restoreLock)
        val source =
            EnrolledSource(CaptureRoute.SMS, "SYNTHBANK", "Synthetic", SupportedBanks.BANCOLOMBIA, AmountFormat.US)
        val at = Instant.parse("2026-09-26T19:59:00Z").toEpochMilli()
        val messages = listOf(
            "Transferiste \$28,500.00 desde tu cuenta *1234 a la cuenta *3000000000 el 26/09/26 a las 14:59. " +
                "¿Dudas? Llamanos al 018000000000. Estamos cerca.",
            "Pagaste \$123,390.00 a FIDUCIARIA DE PRUEBA desde tu producto 1234 el 28/09/2026 12:39:50. " +
                "¿Dudas? Llamanos al 6040000000. Estamos cerca",
            "Bancolombia: NOMBRE, recibiste una transferencia de PERSONA DE PRUEBA por \$8,000.00 " +
                "en tu cuenta *1234 conectada a la llave 0000000000 el 26/09/26 a las 20:08. " +
                "Con llaves es de una y gratis. Dudas al 018000000000.",
            "Bancolombia informa que la transferencia internacional fue depositada en tu cuenta " +
                "de manera exitosa. Inquietudes al 01800000000."
        )
        val outcomes = messages.mapIndexed { index, body ->
            val input = CaptureInput(
                CaptureRoute.SMS,
                source.key,
                body,
                at + index * 60_000L,
                at + index * 60_000L,
                CaptureNative("", "", imported = true)
            )
            val first = pipeline.ingest(input, source)
            assertEquals(IngestOutcome.DUPLICATE, pipeline.ingest(input, source))
            first
        }
        assertEquals(
            listOf(
                IngestOutcome.STORED_CONFIRMED,
                IngestOutcome.STORED_CONFIRMED,
                IngestOutcome.STORED_PENDING,
                IngestOutcome.STORED_METADATA
            ),
            outcomes
        )
        val snapshot = backup.snapshot()
        val expenses = snapshot.transactions.filter { it.type == TxType.EXPENSE }
        val income = snapshot.transactions.single { it.type == TxType.INCOME }
        assertEquals(2, expenses.size)
        assertTrue(expenses.all { it.status == LedgerStatus.CONFIRMED && it.note == ExpenseCategoryNote.TEXT })
        assertEquals(LedgerStatus.PENDING, income.status)
        assertEquals(PendingReason.INCOME_REVIEW, income.pendingReason)
        assertEquals(listOf(income.id), db.transactions().observePending().first().map { it.tx.id })
        assertEquals(3, db.transactions().observeRange("2026-09-01T00:00", "2026-10-01T00:00").first().size)
        assertTrue(snapshot.rawMessages.none { it.sanitizedBody?.contains("FIDUCIARIA") == true })
        assertTrue(snapshot.rawMessages.none { it.sanitizedBody?.contains("0000000000") == true })
        assertEquals(
            PendingReason.INCOME_AMOUNT_MISSING,
            snapshot.rawMessages.single { it.pendingReason == PendingReason.INCOME_AMOUNT_MISSING }.pendingReason
        )

        db.transactions().update(expenses.first().copy(note = null))
        assertEquals(1, PendingReclassifier(db, restoreLock).run(listOf(source)))
        assertEquals(ExpenseCategoryNote.TEXT, db.transactions().get(expenses.first().id)?.note)
        assertEquals(LedgerStatus.PENDING, db.transactions().get(income.id)?.status)

        assertEquals(2, ledger.setCategory(expenses.map { it.id } + income.id, "expense"))
        assertTrue(expenses.all { db.transactions().get(it.id)?.categoryId == "expense" })
        assertTrue(expenses.all { db.transactions().get(it.id)?.note == null })
        assertEquals(null, db.transactions().get(income.id)?.categoryId)
        assertEquals(1, ledger.confirmMany(listOf(income.id, income.id, expenses.first().id)))
        assertEquals(LedgerStatus.CONFIRMED, db.transactions().get(income.id)?.status)
        assertTrue(db.transactions().observePending().first().isEmpty())
        assertEquals(0, ledger.confirmMany(listOf(income.id)))
    }

    @Test
    fun bulkConfirmResolvesAccountEnrolledAfterIncomeImport() = runBlocking {
        val pipeline =
            IngestionPipeline(db, FingerprintKeys(db.keyEpochs(), aliasPrefix = TEST_KEY_PREFIX), restoreLock)
        val source =
            EnrolledSource(CaptureRoute.SMS, "SYNTHBANK", "Synthetic", SupportedBanks.BANCOLOMBIA, AmountFormat.US)
        val at = Instant.parse("2026-09-27T01:08:00Z").toEpochMilli()
        val body = "Bancolombia: NOMBRE, recibiste una transferencia de PERSONA DE PRUEBA por \$8,000.00 " +
            "en tu cuenta *1234 conectada a la llave 0000000000 el 26/09/26 a las 20:08. " +
            "Con llaves es de una y gratis. Dudas al 018000000000."
        assertEquals(
            IngestOutcome.STORED_PENDING,
            pipeline.ingest(
                CaptureInput(CaptureRoute.SMS, source.key, body, at, at, CaptureNative("", "", imported = true)),
                source
            )
        )
        val pending = backup.snapshot().transactions.single()
        assertEquals(TxType.INCOME, pending.type)
        assertEquals(null, pending.accountId)
        assertEquals(PendingReason.UNRESOLVED_ACCOUNT, pending.pendingReason)

        db.accounts().insert(account("a1").copy(last4 = "1234", bankId = SupportedBanks.BANCOLOMBIA))
        assertEquals(1, ledger.confirmMany(listOf(pending.id, pending.id)))
        val confirmed = db.transactions().get(pending.id)
        assertEquals(LedgerStatus.CONFIRMED, confirmed?.status)
        assertEquals("a1", confirmed?.accountId)
        assertEquals(0, ledger.confirmMany(listOf(pending.id)))
    }

    @Test
    fun importedExpenseBeforeCurrentBalanceIsBookedWithoutReducingIt() = runBlocking {
        val account = account("a1").copy(
            bankId = SupportedBanks.BANCOLOMBIA,
            last4 = "1234",
            openingBalanceMinor = 5_000_000,
            openingDate = "2026-11-09",
            openingAt = "2026-11-09T12:30:00"
        )
        db.accounts().insert(account)
        val pipeline =
            IngestionPipeline(db, FingerprintKeys(db.keyEpochs(), aliasPrefix = TEST_KEY_PREFIX), restoreLock)
        val source =
            EnrolledSource(CaptureRoute.SMS, "SYNTHBANK", "Synthetic", SupportedBanks.BANCOLOMBIA, AmountFormat.US)
        val at = Instant.parse("2026-09-26T19:59:00Z").toEpochMilli()
        val body = "Transferiste \$28,500.00 desde tu cuenta *1234 a la cuenta *3000000000 " +
            "el 26/09/26 a las 14:59. ¿Dudas? Llamanos al 018000000000. Estamos cerca."
        assertEquals(
            IngestOutcome.STORED_CONFIRMED,
            pipeline.ingest(
                CaptureInput(CaptureRoute.SMS, source.key, body, at, at, CaptureNative("", "", imported = true)),
                source
            )
        )
        val tx = backup.snapshot().transactions.single()
        assertEquals(LedgerStatus.CONFIRMED, tx.status)
        assertEquals(
            listOf(tx.id),
            db.transactions().observeRange("2026-09-01T00:00", "2026-10-01T00:00")
                .first().map { it.tx.id }
        )
        assertEquals(
            account.openingBalanceMinor,
            AccountBalance.estimate(
                account.openingBalanceMinor,
                account.openingAt,
                listOf(TimedMovement(tx.occurredAt, tx.type, tx.amountMinor))
            )
        )
    }

    @Test
    fun fourHistoricalExpenseStructuresEnterMovementsWithExplicitCardMapping() = runBlocking {
        val owned = account("a1").copy(
            bankId = SupportedBanks.BANCOLOMBIA,
            last4 = "1234",
            openingBalanceMinor = 8_000_000,
            openingDate = "2026-11-09",
            openingAt = "2026-11-09T12:30:00"
        )
        db.accounts().insert(owned)
        db.accounts().insertDebitCards(
            listOf(AccountDebitCardEntity(owned.id, "5678"), AccountDebitCardEntity(owned.id, "8765"))
        )
        val pipeline =
            IngestionPipeline(db, FingerprintKeys(db.keyEpochs(), aliasPrefix = TEST_KEY_PREFIX), restoreLock)
        val source = EnrolledSource(
            CaptureRoute.SMS,
            "SYNTHBANK",
            "Synthetic",
            SupportedBanks.BANCOLOMBIA,
            AmountFormat.US
        )
        val messages = listOf(
            "Bancolombia: Pagaste \$164,019.00 a COMERCIO PRUEBA desde tu producto 1234 " +
                "el 09/11/2026 09:08:34. ¿Dudas? Llamanos al 6000000000 o 018000000000. Estamos cerca.",
            "Bancolombia: Compraste \$125.000,00 en COMERCIO PRUEBA " +
                "con tu T.Deb *5678, el 08/09/2026 a las 22:40. " +
                "Si tienes dudas, encuentranos aqui: 6000000000 o 018000000000. Estamos cerca.",
            "Bancolombia: Compraste \$42.000,00 en COMERCIO PRUEBA " +
                "con tu T.Deb *8765, el 12/09/2026 a las 15:40.",
            "Bancolombia: Transferiste \$25,000.00 desde tu cuenta *1234 " +
                "a la cuenta *9000004321 el 07/09/26 a las 17:07. " +
                "Con Bre-b es de una y gratis. Dudas al 018000000000.",
            "Bancolombia informa pago Factura Programada EMPRESA PRUEBA Ref 9000000000 " +
                "por \$96.990,00 desde Aho*1234. 18/10/2026. Inquietudes 6000000000/018000000000."
        )
        messages.forEachIndexed { index, body ->
            val at = Instant.parse("2026-11-09T15:00:00Z").toEpochMilli() + index * 60_000L
            val input = CaptureInput(
                CaptureRoute.SMS,
                source.key,
                body,
                at,
                at,
                CaptureNative("", "", imported = true)
            )
            assertEquals(IngestOutcome.STORED_CONFIRMED, pipeline.ingest(input, source))
            assertEquals(IngestOutcome.DUPLICATE, pipeline.ingest(input, source))
        }
        val snapshot = backup.snapshot()
        assertEquals(5, snapshot.transactions.size)
        assertEquals(2, snapshot.debitCards.size)
        assertTrue(
            snapshot.transactions.all {
                it.status == LedgerStatus.CONFIRMED &&
                    it.type == TxType.EXPENSE &&
                    it.accountId == owned.id &&
                    it.note == ExpenseCategoryNote.TEXT &&
                    it.categoryId == null &&
                    it.origin == Origin.IMPORTED &&
                    it.derivedAccountLast4 == "1234"
            }
        )
        assertEquals(emptyList<String>(), db.transactions().observePending().first().map { it.tx.id })
        assertTrue(snapshot.rawMessages.all { it.sanitizedBody?.contains("COMERCIO") == false })
        assertTrue(snapshot.rawMessages.all { it.sanitizedBody?.contains("EMPRESA") == false })
        assertTrue(snapshot.rawMessages.all { it.sanitizedBody?.contains("9000000000") == false })
        assertEquals(null, BackupValidator.validate(snapshot))
        assertTrue(
            snapshot.transactions.all { tx ->
                AccountBalance.estimate(
                    owned.openingBalanceMinor,
                    owned.openingAt,
                    listOf(TimedMovement(tx.occurredAt, tx.type, tx.amountMinor))
                ) == owned.openingBalanceMinor
            }
        )
    }

    @Test
    fun debitCardWithoutUniqueMappingStaysPending() = runBlocking {
        db.accounts().insert(account("a1").copy(bankId = SupportedBanks.BANCOLOMBIA, last4 = "1234"))
        val source =
            EnrolledSource(CaptureRoute.SMS, "SYNTHBANK", "Synthetic", SupportedBanks.BANCOLOMBIA, AmountFormat.US)
        val pipeline =
            IngestionPipeline(db, FingerprintKeys(db.keyEpochs(), aliasPrefix = TEST_KEY_PREFIX), restoreLock)
        val body = "Bancolombia: Compraste \$125.000,00 en COMERCIO PRUEBA " +
            "con tu T.Deb *5678, el 08/09/2026 a las 22:40."
        val at = Instant.parse("2026-09-09T03:40:00Z").toEpochMilli()
        assertEquals(
            IngestOutcome.STORED_PENDING,
            pipeline.ingest(
                CaptureInput(CaptureRoute.SMS, source.key, body, at, at, CaptureNative("", "", imported = true)),
                source
            )
        )
        assertEquals(PendingReason.UNRESOLVED_ACCOUNT, backup.snapshot().transactions.single().pendingReason)
        db.accounts().insertDebitCards(listOf(AccountDebitCardEntity("a1", "5678")))
        assertEquals(1, PendingReclassifier(db, restoreLock).run(listOf(source)))
        val confirmed = backup.snapshot().transactions.single()
        assertEquals(LedgerStatus.CONFIRMED, confirmed.status)
        assertEquals("a1", confirmed.accountId)
        assertEquals(ExpenseCategoryNote.TEXT, confirmed.note)
    }

    private suspend fun incomeCategory(): String {
        db.categories().insert(
            CategoryEntity("income", "Ingreso", CategoryKind.INCOME, 1, archived = false, system = false)
        )
        return "income"
    }

    private fun account(id: String) = AccountEntity(
        id = id, label = id, type = AccountType.SAVINGS, owned = true, bankId = null,
        last4 = null, currency = "COP", openingBalanceMinor = 0, openingDate = "2026-01-01",
        archived = false, createdAtMs = 1
    )

    private fun transaction(id: String, accountId: String, type: TxType) = TransactionEntity(
        id = id, accountId = accountId, type = type, amountMinor = 100_000,
        occurredAt = "2026-11-09T10:00", zoneId = "America/Bogota", timeBasis = TimeBasis.MANUAL,
        status = LedgerStatus.CONFIRMED, pendingReason = null, categoryId = null, description = null,
        note = null, origin = Origin.MANUAL, transferGroupId = null, derivedAmountMinor = null,
        derivedType = null, derivedOccurredAt = null, derivedAccountLast4 = null,
        counterpartyLast4 = null, revision = 1, createdAtMs = 1, updatedAtMs = 1
    )

    private companion object {
        const val TEST_KEY_PREFIX = "finanzas_android_test_fp_e"
    }
}
