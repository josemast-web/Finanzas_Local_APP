package app.finanzas.backup

import app.finanzas.data.db.AccountDebitCardEntity
import app.finanzas.data.db.AccountEntity
import app.finanzas.data.db.CategoryEntity
import app.finanzas.data.db.DecisionEntity
import app.finanzas.data.db.EventAliasEntity
import app.finanzas.data.db.KeyEpochEntity
import app.finanzas.data.db.ParseAttemptEntity
import app.finanzas.data.db.RawMessageEntity
import app.finanzas.data.db.TransactionEntity
import app.finanzas.data.db.TransactionEvidenceEntity
import app.finanzas.data.db.TransferGroupEntity
import app.finanzas.data.db.UserOverrideEntity
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Field-by-field mapping; JSON names equal entity property names for traceability. */
internal object EntityJson {
    private fun o(vararg pairs: Pair<String, Any?>) = JsonObject(
        pairs.associate { (k, v) ->
            k to when (v) {
                null -> primitive(null as String?)
                is String -> JsonPrimitive(v)
                is Long -> JsonPrimitive(v)
                is Int -> JsonPrimitive(v)
                is Boolean -> JsonPrimitive(v)
                is Enum<*> -> JsonPrimitive(v.name)
                else -> error("UNSUPPORTED_FIELD")
            }
        }
    )

    fun account(a: AccountEntity) = o(
        "id" to a.id, "label" to a.label, "type" to a.type, "owned" to a.owned, "bankId" to a.bankId,
        "last4" to a.last4, "debitCardLast4" to a.debitCardLast4,
        "currency" to a.currency, "openingBalanceMinor" to a.openingBalanceMinor,
        "openingDate" to a.openingDate, "openingAt" to a.openingAt,
        "archived" to a.archived, "createdAtMs" to a.createdAtMs
    )

    fun toAccount(j: JsonObject, version: Int) = AccountEntity(
        id = j.str("id"), label = j.str("label"), type = j.enum("type"), owned = j.bool("owned"),
        bankId = j.optStr("bankId"), last4 = j.optStr("last4"), currency = j.str("currency"),
        openingBalanceMinor = j.long("openingBalanceMinor"), openingDate = j.str("openingDate"),
        archived = j.bool("archived"), createdAtMs = j.long("createdAtMs"),
        openingAt = if (version == 1) "${j.str("openingDate")}T00:00:00" else j.str("openingAt"),
        debitCardLast4 = if (version < 3) null else j.optStr("debitCardLast4")
    )

    fun debitCard(c: AccountDebitCardEntity) = o("accountId" to c.accountId, "last4" to c.last4)

    fun toDebitCard(j: JsonObject) = AccountDebitCardEntity(j.str("accountId"), j.str("last4"))

    fun category(c: CategoryEntity) = o(
        "id" to c.id,
        "name" to c.name,
        "kind" to c.kind,
        "sortOrder" to c.sortOrder,
        "archived" to c.archived,
        "system" to c.system, "colorKey" to c.colorKey, "iconKey" to c.iconKey, "parentId" to c.parentId
    )

    fun toCategory(j: JsonObject, version: Int) = CategoryEntity(
        id = j.str("id"),
        name = j.str("name"),
        kind = j.enum("kind"),
        sortOrder = j.int("sortOrder"),
        archived = j.bool("archived"),
        system = j.bool("system"),
        colorKey = if (version < 5) "blue" else j.str("colorKey"),
        iconKey = if (version < 5) "ShoppingCart" else j.str("iconKey"),
        parentId = if (version < 5) null else j.optStr("parentId")
    )

    fun raw(r: RawMessageEntity) = o(
        "id" to r.id, "sourceKind" to r.sourceKind, "sourceKey" to r.sourceKey, "bankId" to r.bankId,
        "sanitizedBody" to r.sanitizedBody, "sourceTimestampMs" to r.sourceTimestampMs,
        "capturedAtMs" to r.capturedAtMs, "sanitizerVersion" to r.sanitizerVersion?.toLong(),
        "parserVersion" to r.parserVersion?.toLong(), "trust" to r.trust, "parseState" to r.parseState,
        "reasonCode" to r.reasonCode, "pendingReason" to r.pendingReason, "keyEpoch" to r.keyEpoch
    )

    fun toRaw(j: JsonObject) = RawMessageEntity(
        id = j.str("id"), sourceKind = j.enum("sourceKind"), sourceKey = j.optStr("sourceKey"),
        bankId = j.optStr("bankId"), sanitizedBody = j.optStr("sanitizedBody"),
        sourceTimestampMs = j.long("sourceTimestampMs"), capturedAtMs = j.long("capturedAtMs"),
        sanitizerVersion = j.optLong("sanitizerVersion")?.toInt(), parserVersion = j.optLong("parserVersion")?.toInt(),
        trust = j.enum("trust"), parseState = j.enum("parseState"), reasonCode = j.optStr("reasonCode"),
        pendingReason = j.optEnum("pendingReason"), keyEpoch = j.int("keyEpoch")
    )

    fun alias(a: EventAliasEntity) = o(
        "namespace" to a.namespace,
        "alias" to a.alias,
        "rawMessageId" to a.rawMessageId,
        "keyEpoch" to a.keyEpoch
    )

    fun toAlias(j: JsonObject) =
        EventAliasEntity(j.str("namespace"), j.str("alias"), j.str("rawMessageId"), j.int("keyEpoch"))

    fun attempt(a: ParseAttemptEntity) = o(
        "id" to a.id,
        "rawMessageId" to a.rawMessageId,
        "parserVersion" to a.parserVersion,
        "result" to a.result,
        "reason" to a.reason,
        "createdAtMs" to a.createdAtMs
    )

    fun toAttempt(j: JsonObject) = ParseAttemptEntity(
        id = j.long("id"),
        rawMessageId = j.str("rawMessageId"),
        parserVersion = j.int("parserVersion"),
        result = j.str("result"),
        reason = j.optStr("reason"),
        createdAtMs = j.long("createdAtMs")
    )

    fun transaction(t: TransactionEntity) = o(
        "merchant" to t.merchant, "excludeFromReports" to t.excludeFromReports,
        "id" to t.id, "accountId" to t.accountId, "type" to t.type, "amountMinor" to t.amountMinor,
        "occurredAt" to t.occurredAt, "zoneId" to t.zoneId, "timeBasis" to t.timeBasis, "status" to t.status,
        "pendingReason" to t.pendingReason, "categoryId" to t.categoryId, "description" to t.description,
        "note" to t.note, "origin" to t.origin, "transferGroupId" to t.transferGroupId,
        "derivedAmountMinor" to t.derivedAmountMinor, "derivedType" to t.derivedType,
        "derivedOccurredAt" to t.derivedOccurredAt, "derivedAccountLast4" to t.derivedAccountLast4,
        "counterpartyLast4" to t.counterpartyLast4, "revision" to t.revision,
        "createdAtMs" to t.createdAtMs, "updatedAtMs" to t.updatedAtMs
    )

    fun toTransaction(j: JsonObject, version: Int) = TransactionEntity(
        merchant = if (version < 5) null else j.optStr("merchant"),
        excludeFromReports = version >= 5 && j.bool("excludeFromReports"),
        id = j.str("id"), accountId = j.optStr("accountId"), type = j.enum("type"), amountMinor = j.long("amountMinor"),
        occurredAt = j.str("occurredAt"), zoneId = j.str("zoneId"), timeBasis = j.enum("timeBasis"),
        status = j.enum("status"), pendingReason = j.optEnum("pendingReason"), categoryId = j.optStr("categoryId"),
        description = j.optStr("description"), note = j.optStr("note"), origin = j.enum("origin"),
        transferGroupId = j.optStr("transferGroupId"), derivedAmountMinor = j.optLong("derivedAmountMinor"),
        derivedType = j.optEnum("derivedType"), derivedOccurredAt = j.optStr("derivedOccurredAt"),
        derivedAccountLast4 = j.optStr("derivedAccountLast4"), counterpartyLast4 = j.optStr("counterpartyLast4"),
        revision = j.int("revision"), createdAtMs = j.long("createdAtMs"), updatedAtMs = j.long("updatedAtMs")
    )

    fun evidence(e: TransactionEvidenceEntity) =
        o("transactionId" to e.transactionId, "rawMessageId" to e.rawMessageId, "role" to e.role)

    fun toEvidence(j: JsonObject) =
        TransactionEvidenceEntity(j.str("transactionId"), j.str("rawMessageId"), j.enum("role"))

    fun override(u: UserOverrideEntity) = o(
        "transactionId" to u.transactionId,
        "field" to u.field,
        "value" to u.value,
        "revision" to u.revision,
        "updatedAtMs" to u.updatedAtMs
    )

    fun toOverride(j: JsonObject) = UserOverrideEntity(
        j.str("transactionId"),
        j.str("field"),
        j.optStr("value"),
        j.int("revision"),
        j.long("updatedAtMs")
    )

    fun decision(d: DecisionEntity) = o(
        "id" to d.id,
        "targetKind" to d.targetKind,
        "targetId" to d.targetId,
        "choice" to d.choice,
        "reason" to d.reason,
        "revision" to d.revision,
        "createdAtMs" to d.createdAtMs
    )

    fun toDecision(j: JsonObject) = DecisionEntity(
        id = j.str("id"),
        targetKind = j.enum("targetKind"),
        targetId = j.str("targetId"),
        choice = j.enum("choice"),
        reason = j.optStr("reason"),
        revision = j.int("revision"),
        createdAtMs = j.long("createdAtMs")
    )

    fun group(g: TransferGroupEntity) = o(
        "id" to g.id,
        "outTransactionId" to g.outTransactionId,
        "inTransactionId" to g.inTransactionId,
        "state" to g.state,
        "createdAtMs" to g.createdAtMs
    )

    fun toGroup(j: JsonObject) = TransferGroupEntity(
        j.str("id"),
        j.str("outTransactionId"),
        j.str("inTransactionId"),
        j.enum("state"),
        j.long("createdAtMs")
    )

    /** Key epoch labels only; the Keystore key itself is never exported (docs/04). */
    fun epoch(k: KeyEpochEntity) =
        o("epoch" to k.epoch, "keystoreAlias" to k.keystoreAlias, "active" to k.active, "createdAtMs" to k.createdAtMs)

    fun toEpoch(j: JsonObject) =
        KeyEpochEntity(j.int("epoch"), j.str("keystoreAlias"), j.bool("active"), j.long("createdAtMs"))
}
