package me.rerere.rikkahub.workflow

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

data class WorkflowCondition(val sourceStepKey: String, val field: String, val expectedJson: String)
data class WorkflowStepSpec(
    val key: String,
    val index: Int,
    val handlerType: String,
    val inputJson: String = "{}",
    val requiredOutputKeys: Set<String> = emptySet(),
    val condition: WorkflowCondition? = null,
    val requiresApproval: Boolean = false,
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
        plan.steps.forEach { step ->
            require(step.key.isNotBlank() && step.handlerType.isNotBlank())
            parseObject(step.inputJson, "Input for ${step.key}")
            step.condition?.let {
                require(it.sourceStepKey.isNotBlank() && it.field.isNotBlank())
                Json.parseToJsonElement(it.expectedJson)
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
