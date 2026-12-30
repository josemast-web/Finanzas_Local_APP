package app.finanzas.backup

import app.finanzas.data.db.BudgetEntity
import app.finanzas.data.db.NuGoalEntity
import app.finanzas.data.db.NuPositionEntity
import app.finanzas.data.db.RecurringSeriesEntity
import app.finanzas.data.db.StatementCounts
import app.finanzas.data.db.StatementImportEntity
import app.finanzas.data.db.StatementProfileEntity
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal object PlanningJson {
    fun goal(row: NuGoalEntity) = JsonObject(
        mapOf(
            "accountId" to JsonPrimitive(row.accountId),
            "firstDate" to JsonPrimitive(row.firstDate),
            "targetDate" to JsonPrimitive(row.targetDate),
            "monthlyMinor" to JsonPrimitive(row.monthlyMinor)
        )
    )

    fun toGoal(o: JsonObject) =
        NuGoalEntity(o.str("accountId"), o.str("firstDate"), o.str("targetDate"), o.long("monthlyMinor"))

    fun nuPosition(row: NuPositionEntity) = JsonObject(
        mapOf(
            "id" to JsonPrimitive(row.id),
            "accountId" to JsonPrimitive(row.accountId),
            "kind" to JsonPrimitive(row.kind.name),
            "name" to JsonPrimitive(row.name),
            "amountMinor" to JsonPrimitive(row.amountMinor),
            "maturity" to primitive(row.maturity)
        )
    )

    fun toNuPosition(o: JsonObject) = NuPositionEntity(
        o.str("id"),
        o.str("accountId"),
        o.enum("kind"),
        o.str("name"),
        o.long("amountMinor"),
        o.optStr("maturity")
    )

    fun budget(row: BudgetEntity) = JsonObject(
        mapOf(
            "id" to JsonPrimitive(row.id),
            "categoryId" to JsonPrimitive(row.categoryId),
            "monthlyLimitMinor" to JsonPrimitive(row.monthlyLimitMinor),
            "active" to JsonPrimitive(row.active),
            "createdAtMs" to JsonPrimitive(row.createdAtMs)
        )
    )

    fun toBudget(o: JsonObject) = BudgetEntity(
        o.str("id"),
        o.str("categoryId"),
        o.long("monthlyLimitMinor"),
        o.bool("active"),
        o.long("createdAtMs")
    )

    fun series(row: RecurringSeriesEntity) = JsonObject(
        mapOf(
            "id" to JsonPrimitive(row.id),
            "merchantKey" to JsonPrimitive(row.merchantKey),
            "expectedAmountMinor" to JsonPrimitive(row.expectedAmountMinor),
            "cadenceDays" to JsonPrimitive(row.cadenceDays),
            "lastOccurredAt" to JsonPrimitive(row.lastOccurredAt),
            "nextDueDate" to JsonPrimitive(row.nextDueDate),
            "status" to JsonPrimitive(row.status.name)
        )
    )

    fun toSeries(o: JsonObject) = RecurringSeriesEntity(
        o.str("id"),
        o.str("merchantKey"),
        o.long("expectedAmountMinor"),
        o.int("cadenceDays"),
        o.str("lastOccurredAt"),
        o.str("nextDueDate"),
        o.enum("status")
    )

    fun statement(row: StatementImportEntity) = JsonObject(
        mapOf(
            "id" to JsonPrimitive(row.id), "accountId" to JsonPrimitive(row.accountId),
            "periodStart" to JsonPrimitive(row.periodStart), "periodEnd" to JsonPrimitive(row.periodEnd),
            "fileSha256" to JsonPrimitive(row.fileSha256), "createdAtMs" to JsonPrimitive(row.createdAtMs),
            "matched" to JsonPrimitive(row.counts.matched), "missingInApp" to JsonPrimitive(row.counts.missingInApp),
            "missingInStatement" to JsonPrimitive(row.counts.missingInStatement),
            "amountMismatches" to JsonPrimitive(row.counts.amountMismatches),
            "needsReview" to JsonPrimitive(row.counts.needsReview), "created" to JsonPrimitive(row.counts.created)
        )
    )

    fun toStatement(o: JsonObject) = StatementImportEntity(
        o.str("id"),
        o.str("accountId"),
        o.str("periodStart"),
        o.str("periodEnd"),
        o.str("fileSha256"),
        StatementCounts(
            o.int("matched"),
            o.int("missingInApp"),
            o.int("missingInStatement"),
            o.int("amountMismatches"),
            o.int("needsReview"),
            o.int("created")
        ),
        o.long("createdAtMs")
    )

    fun profile(row: StatementProfileEntity) =
        JsonObject(mapOf("accountId" to JsonPrimitive(row.accountId), "mapping" to JsonPrimitive(row.mapping)))

    fun toProfile(o: JsonObject) = StatementProfileEntity(o.str("accountId"), o.str("mapping"))
}
