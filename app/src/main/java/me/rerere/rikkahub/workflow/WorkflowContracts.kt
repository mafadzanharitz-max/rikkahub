package me.rerere.rikkahub.workflow

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class WorkflowCondition(val sourceStepKey: String, val field: String, val expectedJson: String)
data class WorkflowStepSpec(
    val key: String,
    val index: Int,
    val handlerType: String,
    val inputJson: String = "{}",
    val requiredOutputKeys: Set<String> = emptySet(),
    val condition: WorkflowCondition? = null,
    val requiresApproval: Boolean = false,
    val dependencies: Set<String> = emptySet(),
)
data class WorkflowPlan(
    val id: String,
    val version: Int,
    val name: String,
    val description: String = "",
    val steps: List<WorkflowStepSpec>,
)

object WorkflowContractValidator {
    fun parseObject(json: String, label: String): JsonObject {
        val value = runCatching { Json.parseToJsonElement(json) }
            .getOrElse { throw IllegalArgumentException("$label must be valid JSON", it) }
        return value as? JsonObject ?: throw IllegalArgumentException("$label must be a JSON object")
    }

    fun validatePlan(plan: WorkflowPlan) {
        require(plan.id.isNotBlank() && plan.name.isNotBlank() && plan.version > 0)
        require(plan.steps.isNotEmpty())
        require(plan.steps.map { it.key }.distinct().size == plan.steps.size) { "Duplicate step key" }
        require(plan.steps.map { it.index }.distinct().size == plan.steps.size) { "Duplicate step index" }
        val stepsByKey = plan.steps.associateBy { it.key }
        plan.steps.forEach { step ->
            require(step.key.isNotBlank() && step.handlerType.isNotBlank())
            parseObject(step.inputJson, "Input for ${step.key}")
            step.dependencies.forEach { dependency ->
                val source = stepsByKey[dependency]
                    ?: throw IllegalArgumentException("Step " + step.key + " references unknown dependency " + dependency)
                require(source.index < step.index) { "Step " + step.key + " must depend only on preceding steps" }
            }
            step.condition?.let { condition ->
                require(condition.sourceStepKey.isNotBlank() && condition.field.isNotBlank())
                Json.parseToJsonElement(condition.expectedJson)
                val source = stepsByKey[condition.sourceStepKey]
                    ?: throw IllegalArgumentException(
                        "Condition for ${step.key} references unknown step ${condition.sourceStepKey}"
                    )
                require(source.index < step.index) {
                    "Condition for ${step.key} must reference a preceding step"
                }
            }
        }
    }

    fun validateOutput(step: WorkflowStepSpec, output: JsonObject) {
        val missing = step.requiredOutputKeys - output.keys
        require(missing.isEmpty()) { "Missing output fields: ${missing.sorted().joinToString()}" }
    }

    fun conditionMatches(condition: WorkflowCondition, outputs: Map<String, JsonObject>): Boolean {
        val actual: JsonElement = outputs[condition.sourceStepKey]?.get(condition.field) ?: return false
        return actual == Json.parseToJsonElement(condition.expectedJson)
    }
}


/** Stable decoder/encoder for the immutable plan snapshot stored with each workflow definition. */
object WorkflowPlanSnapshotCodec {
    fun encode(plan: WorkflowPlan): String {
        val items = plan.steps.sortedBy { it.index }.map { step ->
            kotlinx.serialization.json.buildJsonObject {
                put("key", kotlinx.serialization.json.JsonPrimitive(step.key))
                put("index", kotlinx.serialization.json.JsonPrimitive(step.index))
                put("handlerType", kotlinx.serialization.json.JsonPrimitive(step.handlerType))
                put("inputJson", kotlinx.serialization.json.JsonPrimitive(step.inputJson))
                put("requiresApproval", kotlinx.serialization.json.JsonPrimitive(step.requiresApproval))
                put("dependencies", kotlinx.serialization.json.JsonArray(
                    step.dependencies.sorted().map { kotlinx.serialization.json.JsonPrimitive(it) }
                ))
                put("requiredOutputKeys", kotlinx.serialization.json.JsonArray(
                    step.requiredOutputKeys.sorted().map { kotlinx.serialization.json.JsonPrimitive(it) }
                ))
                step.condition?.let { condition ->
                    put("condition", kotlinx.serialization.json.buildJsonObject {
                        put("sourceStepKey", kotlinx.serialization.json.JsonPrimitive(condition.sourceStepKey))
                        put("field", kotlinx.serialization.json.JsonPrimitive(condition.field))
                        put("expectedJson", kotlinx.serialization.json.JsonPrimitive(condition.expectedJson))
                    })
                }
            }
        }
        return Json.encodeToString(
            JsonObject.serializer(),
            kotlinx.serialization.json.buildJsonObject {
                put("id", kotlinx.serialization.json.JsonPrimitive(plan.id))
                put("version", kotlinx.serialization.json.JsonPrimitive(plan.version))
                put("name", kotlinx.serialization.json.JsonPrimitive(plan.name))
                put("description", kotlinx.serialization.json.JsonPrimitive(plan.description))
                put("steps", kotlinx.serialization.json.JsonArray(items))
            },
        )
    }

    fun decode(snapshot: String): WorkflowPlan {
        val root = Json.parseToJsonElement(snapshot) as? JsonObject
            ?: throw IllegalArgumentException("Workflow definition snapshot must be a JSON object")
        val steps = root["steps"] as? kotlinx.serialization.json.JsonArray
            ?: throw IllegalArgumentException("Workflow definition snapshot has no steps array")
        val plan = WorkflowPlan(
            id = root.getValue("id").jsonPrimitive.content,
            version = root.getValue("version").jsonPrimitive.content.toInt(),
            name = root.getValue("name").jsonPrimitive.content,
            description = root["description"]?.jsonPrimitive?.content ?: "",
            steps = steps.map { element ->
                val item = element as? JsonObject
                    ?: throw IllegalArgumentException("Workflow step snapshot must be an object")
                val condition = item["condition"]?.let { conditionElement ->
                    val conditionObject = conditionElement as? JsonObject
                        ?: throw IllegalArgumentException("Workflow condition snapshot must be an object")
                    WorkflowCondition(
                        sourceStepKey = conditionObject.getValue("sourceStepKey").jsonPrimitive.content,
                        field = conditionObject.getValue("field").jsonPrimitive.content,
                        expectedJson = conditionObject.getValue("expectedJson").jsonPrimitive.content,
                    )
                }
                val requiredKeys = item["requiredOutputKeys"]?.let { value ->
                    val array = value as? kotlinx.serialization.json.JsonArray
                        ?: throw IllegalArgumentException("Required output keys must be an array")
                    array.map { it.jsonPrimitive.content }.toSet()
                } ?: emptySet()
                WorkflowStepSpec(
                    key = item.getValue("key").jsonPrimitive.content,
                    index = item.getValue("index").jsonPrimitive.content.toInt(),
                    handlerType = item.getValue("handlerType").jsonPrimitive.content,
                    inputJson = item["inputJson"]?.jsonPrimitive?.content ?: "{}",
                    requiredOutputKeys = requiredKeys,
                    condition = condition,
                    requiresApproval = item["requiresApproval"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false,
                    dependencies = item["dependencies"]?.let { value ->
                        val array = value as? kotlinx.serialization.json.JsonArray
                            ?: throw IllegalArgumentException("Step dependencies must be an array")
                        array.map { it.jsonPrimitive.content }.toSet()
                    } ?: emptySet(),
                )
            },
        )
        WorkflowContractValidator.validatePlan(plan)
        return plan
    }
}
