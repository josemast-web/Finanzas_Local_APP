package app.finanzas.data

import app.finanzas.data.db.FinanzasDatabase
import app.finanzas.data.db.TransactionTagEntity

/** Called inside the ledger's restore lock and transaction. Archived links may be retained. */
internal suspend fun validateMovementTags(
    db: FinanzasDatabase,
    ids: Set<String>?,
    existingId: String?
): LedgerResult.Invalid? {
    if (ids == null) return null
    val retained = db.classifications().links().filter { it.transactionId == existingId }.map { it.tagId }.toSet()
    val available = db.classifications().tags().filter { !it.archived || it.id in retained }.map { it.id }.toSet()
    return LedgerResult.Invalid("TAG").takeIf { !available.containsAll(ids) }
}

internal suspend fun applyMovementTags(
    db: FinanzasDatabase,
    id: String,
    ids: Set<String>?,
    revision: Int? = null,
    now: Long = 0
) {
    if (ids == null) return
    db.classifications().clearLinks(id)
    db.classifications().insertLinks(ids.map { TransactionTagEntity(id, it) })
    if (revision != null) {
        db.decisions().upsertOverride(
            app.finanzas.data.db.UserOverrideEntity(id, "tags", ids.sorted().joinToString("|"), revision, now)
        )
    }
}
