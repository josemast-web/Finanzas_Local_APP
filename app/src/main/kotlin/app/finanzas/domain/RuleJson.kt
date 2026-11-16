package app.finanzas.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Strict whitelist: forbidden actions and unrecognized fields cannot enter the engine. */
object RuleJson {
    private const val MAX_JSON = 16_000
    private const val MAX_CONDITIONS = 50
    fun conditions(text: String): List<RuleCondition> {
        require(text.length <= MAX_JSON)
        val array = Json.parseToJsonElement(text).jsonArray
        require(array.size in 1..MAX_CONDITIONS)
        return array.map {
            val obj = it.jsonObject
            require(obj.keys == setOf("field", "operator", "value"))
            RuleCondition(
                RuleField.valueOf(obj.getValue("field").jsonPrimitive.content),
                RuleOperator.valueOf(obj.getValue("operator").jsonPrimitive.content),
                obj.getValue("value").jsonPrimitive.content
            ).also { c -> require(RuleEngine.valid(c)) }
        }
    }

    fun actions(text: String): RuleActions {
        require(text.length <= MAX_JSON)
        val obj = Json.parseToJsonElement(text).jsonObject
        require(obj.keys.all { it in setOf("categoryId", "merchant", "tagIds", "excludeFromReports", "forcePending") })
        return RuleActions(
            categoryId = obj["categoryId"]?.jsonPrimitive?.content,
            merchant = obj["merchant"]?.jsonPrimitive?.content,
            tagIds = obj["tagIds"]?.jsonArray?.map { it.jsonPrimitive.content }?.toSet().orEmpty(),
            excludeFromReports = obj["excludeFromReports"]?.jsonPrimitive?.boolean,
            forcePending = obj["forcePending"]?.jsonPrimitive?.boolean ?: false
        ).also {
            require(RuleEngine.valid(it))
            require(it != RuleActions())
        }
    }

    fun encode(conditions: List<RuleCondition>): String = JsonArray(
        conditions.map {
            buildJsonObject {
                put("field", it.field.name)
                put("operator", it.operator.name)
                put("value", it.value)
            }
        }
    ).toString()

    fun encode(a: RuleActions): String = buildJsonObject {
        a.categoryId?.let { put("categoryId", it) }
        a.merchant?.let { put("merchant", it) }
        if (a.tagIds.isNotEmpty()) put("tagIds", JsonArray(a.tagIds.sorted().map(::JsonPrimitive)))
        a.excludeFromReports?.let { put("excludeFromReports", it) }
        if (a.forcePending) put("forcePending", true)
    }.toString()
}
