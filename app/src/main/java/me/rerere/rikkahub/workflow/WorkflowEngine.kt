package me.rerere.rikkahub.workflow

/** Product-facing entry point: goal planning, durable execution, approval resumption and safe cancellation. */
class WorkflowEngine(
    private val planner: WorkflowGoalPlanner,
    private val orchestrator: WorkflowOrchestrator,
) {
    suspend fun start(context: WorkflowExecutionContext, goal: String): String {
        val plan = planner.plan(context, goal)
        return orchestrator.execute(context, goal, plan)
    }

    suspend fun resumeAfterApproval(
        context: WorkflowExecutionContext,
        approvalId: String,
        expectedDigest: String,
        decision: WorkflowApprovalDecision,
    ): String? = orchestrator.resumeAfterApproval(context, approvalId, expectedDigest, decision)

    suspend fun cancel(runId: String): Boolean = orchestrator.cancel(runId)
}
