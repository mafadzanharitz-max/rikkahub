package me.rerere.rikkahub.workflow

import me.rerere.rikkahub.data.db.dao.WorkflowDAO
import me.rerere.rikkahub.data.db.entity.WorkflowStepAttemptEntity

enum class WorkflowReconciliationStatus { CONFIRMED, UNRESOLVED }
data class WorkflowReconciliation(
    val status: WorkflowReconciliationStatus, val confirmedStatus: String? = null,
    val evidenceJson: String? = null, val outputJson: String? = null, val error: String? = null,
)
data class ExternalWorkflowEvidence(
    val authoritative: Boolean, val confirmedStatus: String?, val evidenceJson: String?,
    val outputJson: String? = null, val error: String? = null,
)
fun interface ExternalEvidenceSource {
    suspend fun findEvidence(attempt: WorkflowStepAttemptEntity, stepKey: String): ExternalWorkflowEvidence?
}
class UnavailableExternalEvidenceSource : ExternalEvidenceSource {
    override suspend fun findEvidence(attempt: WorkflowStepAttemptEntity, stepKey: String): ExternalWorkflowEvidence? = null
}
interface WorkflowReconciliationProvider {
    suspend fun reconcile(attempt: WorkflowStepAttemptEntity, stepKey: String): WorkflowReconciliation
}
class FailClosedWorkflowReconciliationProvider(private val evidenceSource: ExternalEvidenceSource) : WorkflowReconciliationProvider {
    override suspend fun reconcile(attempt: WorkflowStepAttemptEntity, stepKey: String): WorkflowReconciliation {
        val evidence = evidenceSource.findEvidence(attempt, stepKey)
            ?: return WorkflowReconciliation(WorkflowReconciliationStatus.UNRESOLVED)
        if (!evidence.authoritative || evidence.evidenceJson.isNullOrBlank() ||
            evidence.confirmedStatus !in setOf("SUCCEEDED", "FAILED")
        ) return WorkflowReconciliation(WorkflowReconciliationStatus.UNRESOLVED)
        return WorkflowReconciliation(
            WorkflowReconciliationStatus.CONFIRMED, evidence.confirmedStatus,
            evidence.evidenceJson, evidence.outputJson, evidence.error,
        )
    }
}
class WorkflowStartupRecoveryRunner(
    private val dao: WorkflowDAO, private val reconciliationProvider: WorkflowReconciliationProvider,
    private val now: () -> Long = System::currentTimeMillis,
) {
    suspend fun run(): Int {
        val recovered = dao.recoverInterruptedRuns(now())
        var reconciled = 0
        for (attempt in dao.getUnknownAttempts()) {
            val step = dao.getStepInternal(attempt.stepExecutionId) ?: continue
            val evidence = reconciliationProvider.reconcile(attempt, step.stepKey)
            if (evidence.status != WorkflowReconciliationStatus.CONFIRMED) continue
            val status = evidence.confirmedStatus ?: continue
            val proof = evidence.evidenceJson?.takeIf { it.isNotBlank() } ?: continue
            if (dao.reconcileUnknownAttempt(
                runId = step.runId, stepExecutionId = step.id, attemptId = attempt.id,
                confirmedStatus = status, updatedAt = now(), finishedAt = now(),
                evidenceJson = proof, outputJson = evidence.outputJson, error = evidence.error,
            )) reconciled++
        }
        return recovered + reconciled
    }
}