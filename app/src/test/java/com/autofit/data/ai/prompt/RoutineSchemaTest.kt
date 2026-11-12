package com.autofit.data.ai.prompt

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutineSchemaTest {

    private val strength = listOf("Barbell Back Squat", "Push-Up")
    private val cardio = listOf("Stationary Bike")

    private fun item(schema: JsonObject): JsonObject = schema["properties"]!!.jsonObject["days"]!!.jsonObject["items"]!!
        .jsonObject["properties"]!!.jsonObject["exercises"]!!.jsonObject["items"]!!.jsonObject

    private fun enumOf(element: JsonObject): List<String> = element["enum"]!!.jsonArray.map { it.jsonPrimitive.content }

    @Test fun nameEnum_isTheAllowedStrengthAndCardioLists() {
        val schema = buildRoutineSchema(strength, cardio, withNameEnum = true)
        val name = item(schema)["properties"]!!.jsonObject["exerciseName"]!!.jsonObject
        assertEquals(strength + cardio, enumOf(name))
        assertEquals("string", name["type"]!!.jsonPrimitive.content)
    }

    @Test fun withoutTheEnum_theNameIsAPlainString() {
        val name = item(buildRoutineSchema(strength, cardio, withNameEnum = false))["properties"]!!.jsonObject["exerciseName"]!!.jsonObject
        assertFalse(name.containsKey("enum"))
        assertEquals("string", name["type"]!!.jsonPrimitive.content)
    }

    @Test fun emptyLists_neverProduceAnEmptyEnum() {
        val name = item(buildRoutineSchema(emptyList(), emptyList(), withNameEnum = true))["properties"]!!.jsonObject["exerciseName"]!!.jsonObject
        assertFalse(name.containsKey("enum"))
    }

    @Test fun kindAndEffort_areEnums() {
        val props = item(buildRoutineSchema(strength, cardio, true))["properties"]!!.jsonObject
        assertEquals(listOf("STRENGTH", "CARDIO"), enumOf(props["kind"]!!.jsonObject))
        assertEquals(listOf("NONE", "EASY", "MODERATE", "HARD"), enumOf(props["effort"]!!.jsonObject))
    }

    @Test fun everyField_isRequired_noOptionalParameters() {
        val schema = buildRoutineSchema(strength, cardio, true)
        val item = item(schema)
        val required = item["required"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertEquals(item["properties"]!!.jsonObject.keys, required.toSet())
        assertEquals(listOf("kind", "exerciseName", "sets", "repRangeLow", "repRangeHigh", "targetRir", "minutes", "effort"), required)
        // Top level and day level too.
        assertEquals(setOf("routineName", "days"), schema["required"]!!.jsonArray.map { it.jsonPrimitive.content }.toSet())
    }

    @Test fun everyObject_hasAdditionalPropertiesFalse() {
        var objects = 0
        fun walk(e: JsonElement) {
            when (e) {
                is JsonObject -> {
                    if (e["type"]?.jsonPrimitive?.content == "object") {
                        objects++
                        assertFalse("additionalProperties must be false", e["additionalProperties"]!!.jsonPrimitive.boolean)
                    }
                    e.values.forEach { walk(it) }
                }
                is JsonArray -> e.forEach { walk(it) }
                is JsonPrimitive -> Unit
            }
        }
        walk(buildRoutineSchema(strength, cardio, true))
        assertEquals(3, objects) // routine, day, exercise item
    }

    @Test fun noUnsupportedKeywords_andNoUnionTypes() {
        val unsupported = setOf("minimum", "maximum", "multipleOf", "minLength", "maxLength", "maxItems", "minItems", "pattern", "anyOf", "oneOf", "allOf", "\$ref")
        val found = mutableSetOf<String>()
        fun walk(e: JsonElement) {
            when (e) {
                is JsonObject -> {
                    // "properties" holds field NAMES as keys, so only look at keys that are schema keywords.
                    e.keys.filter { it in unsupported }.forEach { found += it }
                    e.entries.forEach { (key, value) -> if (key == "properties") (value as JsonObject).values.forEach { walk(it) } else walk(value) }
                }
                is JsonArray -> e.forEach { walk(it) }
                is JsonPrimitive -> Unit
            }
        }
        walk(buildRoutineSchema(strength, cardio, true))
        assertTrue("unsupported keywords used: $found", found.isEmpty())
        // "type" is always a single string (a type array would be a union).
        fun types(e: JsonElement) {
            if (e is JsonObject) {
                e["type"]?.let { assertTrue(it is JsonPrimitive) }
                e.values.forEach { types(it) }
            } else if (e is JsonArray) e.forEach { types(it) }
        }
        types(buildRoutineSchema(strength, cardio, true))
    }

    @Test fun outputConfig_hasTheDocumentedShape() {
        val schema = buildRoutineSchema(strength, cardio, true)
        val config = buildOutputConfig(schema)
        val format = config["format"]!!.jsonObject
        assertEquals("json_schema", format["type"]!!.jsonPrimitive.content)
        assertEquals(schema, format["schema"])
        assertEquals(setOf("format"), config.keys)
    }
}
