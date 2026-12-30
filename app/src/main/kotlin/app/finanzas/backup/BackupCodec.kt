package app.finanzas.backup

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Versioned logical JSON codec. Strict: unknown enum values, wrong types or missing fields fail. */
object BackupCodec {
    fun encode(s: BackupSnapshot): ByteArray = JsonObject(
        mapOf(
            "schemaVersion" to JsonPrimitive(s.schemaVersion),
            "budgets" to JsonArray(s.budgets.map(PlanningJson::budget)),
            "recurringSeries" to JsonArray(s.recurringSeries.map(PlanningJson::series)),
            "statementImports" to JsonArray(s.statementImports.map(PlanningJson::statement)),
            "statementProfiles" to JsonArray(s.statementProfiles.map(PlanningJson::profile)),
            "rules" to JsonArray(s.rules.map(AutomationJson::rule)),
            "rejectedPairs" to JsonArray(s.rejectedPairs.map(AutomationJson::rejection)),
            "tags" to JsonArray(s.tags.map(ClassificationJson::tag)),
            "transactionTags" to JsonArray(s.transactionTags.map(ClassificationJson::link)),
            "splits" to JsonArray(s.splits.map(ClassificationJson::split)),
            "createdAtMs" to JsonPrimitive(s.createdAtMs),
            "appVersion" to JsonPrimitive(s.appVersion),
            "zoneId" to JsonPrimitive(s.zoneId),
            "currency" to JsonPrimitive(s.currency),
            "accounts" to JsonArray(s.accounts.map(EntityJson::account)),
            "nuPositions" to JsonArray(s.nuPositions.map(PlanningJson::nuPosition)),
            "nuGoals" to JsonArray(s.nuGoals.map(PlanningJson::goal)),
            "debitCards" to JsonArray(s.debitCards.map(EntityJson::debitCard)),
            "categories" to JsonArray(s.categories.map(EntityJson::category)),
            "rawMessages" to JsonArray(s.rawMessages.map(EntityJson::raw)),
            "aliases" to JsonArray(s.aliases.map(EntityJson::alias)),
            "parseAttempts" to JsonArray(s.parseAttempts.map(EntityJson::attempt)),
            "transactions" to JsonArray(s.transactions.map(EntityJson::transaction)),
            "evidence" to JsonArray(s.evidence.map(EntityJson::evidence)),
            "overrides" to JsonArray(s.overrides.map(EntityJson::override)),
            "decisions" to JsonArray(s.decisions.map(EntityJson::decision)),
            "transferGroups" to JsonArray(s.transferGroups.map(EntityJson::group)),
            "keyEpochs" to JsonArray(s.keyEpochs.map(EntityJson::epoch))
        )
    ).toString().toByteArray(Charsets.UTF_8)

    fun decode(bytes: ByteArray): DecodeResult {
        val root = try {
            Json.parseToJsonElement(bytes.toString(Charsets.UTF_8)) as? JsonObject
        } catch (e: SerializationException) {
            null
        } ?: return DecodeResult.Failed(BackupError.MALFORMED_JSON, "ROOT")
        return try {
            val version = root.int("schemaVersion")
            if (version !in 1..BackupSnapshot.SCHEMA_VERSION) {
                return DecodeResult.Failed(BackupError.UNSUPPORTED_SCHEMA, "SCHEMA:$version")
            }
            DecodeResult.Ok(snapshot(root, version))
        } catch (e: BackupFormatException) {
            DecodeResult.Failed(BackupError.MALFORMED_JSON, e.detail)
        }
    }

    private fun snapshot(root: JsonObject, version: Int): BackupSnapshot {
        val accounts = root.list("accounts") { EntityJson.toAccount(it, version) }
        val cards = if (version < MULTI_CARD_SCHEMA_VERSION) {
            accounts.mapNotNull { a -> a.debitCardLast4?.let { app.finanzas.data.db.AccountDebitCardEntity(a.id, it) } }
        } else {
            root.list("debitCards", EntityJson::toDebitCard)
        }
        return BackupSnapshot(
            schemaVersion = BackupSnapshot.SCHEMA_VERSION,
            createdAtMs = root.long("createdAtMs"),
            appVersion = root.str("appVersion"),
            zoneId = root.str("zoneId"),
            currency = root.str("currency"),
            accounts = accounts.map { it.copy(debitCardLast4 = null) },
            nuGoals = if (version < NU_VERSION) emptyList() else root.list("nuGoals", PlanningJson::toGoal),
            nuPositions = if (version < NU_VERSION) {
                emptyList()
            } else {
                root.list("nuPositions", PlanningJson::toNuPosition)
            },
            categories = root.list("categories") { EntityJson.toCategory(it, version) },
            rawMessages = root.list("rawMessages", EntityJson::toRaw),
            aliases = root.list("aliases", EntityJson::toAlias),
            parseAttempts = root.list("parseAttempts", EntityJson::toAttempt),
            transactions = root.list("transactions") { EntityJson.toTransaction(it, version) },
            evidence = root.list("evidence", EntityJson::toEvidence),
            overrides = root.list("overrides", EntityJson::toOverride),
            decisions = root.list("decisions", EntityJson::toDecision),
            transferGroups = root.list("transferGroups", EntityJson::toGroup),
            keyEpochs = root.list("keyEpochs", EntityJson::toEpoch),
            debitCards = cards,
            tags = if (version < 5) emptyList() else root.list("tags", ClassificationJson::toTag),
            transactionTags = if (version <
                5
            ) {
                emptyList()
            } else {
                root.list("transactionTags", ClassificationJson::toLink)
            },
            splits = if (version < 5) emptyList() else root.list("splits", ClassificationJson::toSplit),
            rules = if (version < 6) emptyList() else root.list("rules", AutomationJson::toRule),
            rejectedPairs = if (version < 6) emptyList() else root.list("rejectedPairs", AutomationJson::toRejection),
            budgets = root.planningList(version, "budgets", PlanningJson::toBudget),
            recurringSeries = root.planningList(version, "recurringSeries", PlanningJson::toSeries),
            statementImports = root.planningList(version, "statementImports", PlanningJson::toStatement),
            statementProfiles = root.planningList(version, "statementProfiles", PlanningJson::toProfile)
        )
    }

    private fun <T> JsonObject.planningList(version: Int, key: String, decode: (JsonObject) -> T): List<T> =
        if (version < PLANNING_SCHEMA_VERSION) emptyList() else list(key, decode)

    private const val PLANNING_SCHEMA_VERSION = 7
    private const val NU_VERSION = 9
    private const val MULTI_CARD_SCHEMA_VERSION = 4
}
