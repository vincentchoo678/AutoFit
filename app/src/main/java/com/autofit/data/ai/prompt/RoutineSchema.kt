package com.autofit.data.ai.prompt

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * The JSON schema for `output_config.format` (Claude structured outputs, no beta header). It follows the documented
 * limits: every object has `additionalProperties: false`, every field is required (no optional parameters, no union
 * types), and none of the unsupported keywords (minimum, maximum, minLength, maxLength, array bounds) are used. The
 * numeric limits live in the prompt and in the local structure checks instead.
 *
 * Cardio items use the 0 / NONE convention (see the prompt, section 7): strength items send minutes 0 and effort
 * "NONE"; cardio items send sets, reps and RIR as 0.
 *
 * [withNameEnum] puts the allowed strength + cardio names into an enum on exerciseName. If the API rejects the schema
 * as too complex, the client retries ONCE with `withNameEnum = false` (a plain string) and the name guardrail alone
 * keeps names honest. Enum capitalisation is not guaranteed by the API, so the case-insensitive checks stay.
 */
fun buildRoutineSchema(allowedStrength: List<String>, allowedCardio: List<String>, withNameEnum: Boolean): JsonObject {
    val names = (allowedStrength + allowedCardio).distinct()
    val item = buildJsonObject {
        put("type", "object")
        put("additionalProperties", false)
        putJsonArray("required") { ROUTINE_ITEM_FIELDS.forEach { add(JsonPrimitive(it)) } }
        putJsonObject("properties") {
            putJsonObject("kind") {
                put("type", "string")
                put("enum", JsonArray(listOf(JsonPrimitive("STRENGTH"), JsonPrimitive("CARDIO"))))
            }
            putJsonObject("exerciseName") {
                put("type", "string")
                if (withNameEnum && names.isNotEmpty()) put("enum", JsonArray(names.map { JsonPrimitive(it) }))
            }
            putJsonObject("sets") { put("type", "integer") }
            putJsonObject("repRangeLow") { put("type", "integer") }
            putJsonObject("repRangeHigh") { put("type", "integer") }
            putJsonObject("targetRir") { put("type", "number") }
            putJsonObject("minutes") { put("type", "integer") }
            putJsonObject("effort") {
                put("type", "string")
                put("enum", JsonArray(listOf("NONE", "EASY", "MODERATE", "HARD").map { JsonPrimitive(it) }))
            }
        }
    }
    val day = buildJsonObject {
        put("type", "object")
        put("additionalProperties", false)
        putJsonArray("required") { add(JsonPrimitive("dayName")); add(JsonPrimitive("exercises")) }
        putJsonObject("properties") {
            putJsonObject("dayName") { put("type", "string") }
            putJsonObject("exercises") {
                put("type", "array")
                put("items", item)
            }
        }
    }
    return buildJsonObject {
        put("type", "object")
        put("additionalProperties", false)
        putJsonArray("required") { add(JsonPrimitive("routineName")); add(JsonPrimitive("days")) }
        putJsonObject("properties") {
            putJsonObject("routineName") { put("type", "string") }
            putJsonObject("days") {
                put("type", "array")
                put("items", day)
            }
        }
    }
}

/** The `output_config` object of the request: `{ "format": { "type": "json_schema", "schema": ... } }`. */
fun buildOutputConfig(schema: JsonObject): JsonObject = buildJsonObject {
    putJsonObject("format") {
        put("type", "json_schema")
        put("schema", schema as JsonElement)
    }
}

/** The fields of one exercise item, in the order the prompt names them. All are required. */
val ROUTINE_ITEM_FIELDS = listOf("kind", "exerciseName", "sets", "repRangeLow", "repRangeHigh", "targetRir", "minutes", "effort")
