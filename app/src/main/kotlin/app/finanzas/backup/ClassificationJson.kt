package app.finanzas.backup

import app.finanzas.data.db.TagEntity
import app.finanzas.data.db.TransactionSplitEntity
import app.finanzas.data.db.TransactionTagEntity
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal object ClassificationJson {
    fun tag(t: TagEntity) = JsonObject(
        mapOf(
            "id" to JsonPrimitive(t.id),
            "name" to JsonPrimitive(t.name),
            "archived" to JsonPrimitive(t.archived)
        )
    )
    fun toTag(j: JsonObject) = TagEntity(j.str("id"), j.str("name"), j.bool("archived"))
    fun link(t: TransactionTagEntity) = JsonObject(
        mapOf(
            "transactionId" to JsonPrimitive(t.transactionId),
            "tagId" to JsonPrimitive(t.tagId)
        )
    )
    fun toLink(j: JsonObject) = TransactionTagEntity(j.str("transactionId"), j.str("tagId"))
    fun split(t: TransactionSplitEntity) = JsonObject(
        mapOf(
            "id" to JsonPrimitive(t.id),
            "transactionId" to JsonPrimitive(t.transactionId),
            "categoryId" to primitive(t.categoryId),
            "amountMinor" to JsonPrimitive(t.amountMinor),
            "note" to primitive(t.note),
            "sortOrder" to JsonPrimitive(t.sortOrder)
        )
    )
    fun toSplit(j: JsonObject) = TransactionSplitEntity(
        j.str("id"),
        j.str("transactionId"),
        j.optStr("categoryId"),
        j.long("amountMinor"),
        j.optStr("note"),
        j.int("sortOrder")
    )
}
