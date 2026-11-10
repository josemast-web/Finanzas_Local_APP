package app.finanzas.backup

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/** Strict field access; any violation becomes a typed decode failure at the codec boundary. */
internal class BackupFormatException(val detail: String) : RuntimeException(detail)

internal const val MAX_TEXT = 16_000

internal fun JsonObject.obj(key: String): JsonObject = (this[key] as? JsonObject) ?: fail("OBJECT:$key")

internal fun JsonObject.arr(key: String): JsonArray = (this[key] as? JsonArray) ?: fail("ARRAY:$key")

internal fun JsonObject.str(key: String): String = optStr(key) ?: fail("STRING:$key")

internal fun JsonObject.optStr(key: String): String? = when (val e = this[key]) {
    null, JsonNull -> null
    is JsonPrimitive -> if (e.isString && e.content.length <= MAX_TEXT) e.content else fail("STRING:$key")
    else -> fail("STRING:$key")
}

internal fun JsonObject.long(key: String): Long = optLong(key) ?: fail("LONG:$key")

internal fun JsonObject.optLong(key: String): Long? = when (val e = this[key]) {
    null, JsonNull -> null
    is JsonPrimitive -> if (!e.isString) e.longOrNull ?: fail("LONG:$key") else fail("LONG:$key")
    else -> fail("LONG:$key")
}

internal fun JsonObject.int(key: String): Int = when (val e = this[key]) {
    is JsonPrimitive -> if (!e.isString) e.intOrNull ?: fail("INT:$key") else fail("INT:$key")
    else -> fail("INT:$key")
}

internal fun JsonObject.bool(key: String): Boolean = when (val e = this[key]) {
    is JsonPrimitive -> if (!e.isString) e.booleanOrNull ?: fail("BOOL:$key") else fail("BOOL:$key")
    else -> fail("BOOL:$key")
}

internal inline fun <reified E : Enum<E>> JsonObject.enum(key: String): E = optEnum<E>(key) ?: fail("ENUM:$key")

internal inline fun <reified E : Enum<E>> JsonObject.optEnum(key: String): E? =
    optStr(key)?.let { v -> enumValues<E>().firstOrNull { it.name == v } ?: fail("ENUM:$key") }

internal fun <T> JsonObject.list(key: String, decode: (JsonObject) -> T): List<T> =
    arr(key).map { (it as? JsonObject)?.let(decode) ?: fail("ITEM:$key") }

internal fun fail(detail: String): Nothing = throw BackupFormatException(detail)

internal fun primitive(value: String?): JsonElement = value?.let(::JsonPrimitive) ?: JsonNull

internal fun primitive(value: Long?): JsonElement = value?.let(::JsonPrimitive) ?: JsonNull
