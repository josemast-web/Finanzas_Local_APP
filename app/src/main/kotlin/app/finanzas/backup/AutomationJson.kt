package app.finanzas.backup

import app.finanzas.data.db.RejectedTransferPairEntity
import app.finanzas.data.db.RuleEntity
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal object AutomationJson {
    fun rule(r: RuleEntity) = buildJsonObject {
        put("id", r.id)
        put("name", r.name)
        put("enabled", r.enabled)
        put("priority", r.priority)
        put("matchMode", r.matchMode)
        put("conditionsJson", r.conditionsJson)
        put("actionsJson", r.actionsJson)
        put("createdAtMs", r.createdAtMs)
        put("updatedAtMs", r.updatedAtMs)
    }
    fun toRule(j: JsonObject) = RuleEntity(
        j.str("id"), j.str("name"), j.bool("enabled"), j.int("priority"),
        j.str("matchMode"), j.str("conditionsJson"), j.str("actionsJson"), j.long("createdAtMs"), j.long("updatedAtMs")
    )
    fun rejection(r: RejectedTransferPairEntity) = buildJsonObject {
        put("outId", r.outId)
        put("inId", r.inId)
        put("rejectedAtMs", r.rejectedAtMs)
    }
    fun toRejection(j: JsonObject) = RejectedTransferPairEntity(j.str("outId"), j.str("inId"), j.long("rejectedAtMs"))
}
