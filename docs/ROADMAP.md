# RikkaHub — Master Product & Engineering Roadmap

**Status:** Living roadmap / planning baseline  
**Last reviewed:** 2026-12-04  
**Repository:** `mafadzanharitz-max/rikkahub`  
**Official ARMv7 branch:** `hardening/rootfs-transactional-install`  
**Planning baseline HEAD:** `909a5e2ec91fa26c52d47d9455581902db21f3d3`  
**Device target:** Android ARMv7 (`armeabi-v7a`), minimum Android 8.1 / API 27  
**Product direction:** Personal AI Operating Environment / AI Super Hub

This document is the canonical high-level roadmap for the RikkaHub fork. It consolidates the accepted ARMv7 foundation, the closed security/reliability phase, and the future AI platform workstreams. It is a planning and tracking document—not a claim that every item is implemented or verified.

Related engineering records:
- [Engineering handoff and detailed source-audit history](engineering/roadmap-handoff.md)
- [Engineering playbook](engineering/skill.md)
- [Phase 2 release closeout](engineering/phase2-closeout.md)
- [Final acceptance and workstream lock](engineering/final-acceptance-lock.md)

---

## 1. Product mission

Evolve RikkaHub from a capable Android LLM client into a dependable, user-controlled AI operating environment that can coordinate models, tools, knowledge, search, workflows, and agent ecosystems—without sacrificing the reliability of the ARMv7 / Android 8.1 release.

### Product principles

1. **Reliability before expansion.** Preserve the proven install/upgrade path and keep the ARMv7 Release build healthy before adding platform complexity.
2. **User control.** Provider selection, tool permissions, memory, data retention, automation, and external connections must remain understandable and controllable.
3. **Capability-aware intelligence.** A model is eligible for a task only when its required capabilities are known and compatible; unknown capability is not proof of support.
4. **Safe execution.** Tools and agents use least privilege, explicit approval where risk warrants it, cancellation, bounded inputs, and observable outcomes.
5. **Data ownership.** Knowledge, memory, credentials, exports, and backups have clear scope, lifecycle, deletion, and recovery behavior.
6. **Open integration.** Support provider diversity and standards such as MCP/A2A without trusting remote metadata or tools by default.
7. **Accessible operation.** Core product paths must remain practical on low-resource 32-bit Android devices and Android API 27.
8. **Evidence-led delivery.** Source inspection, tests, Release artifacts, signatures, and device validation are separate forms of evidence and must be reported separately.

## 2. Scope and non-negotiable constraints

- ABI: `armeabi-v7a`; minimum Android API: 27.
- Preserve application ID, release signing certificate, keystore, secrets, versioning/upgrade compatibility, and existing user data.
- Routine CI builds the **Release** APK. Debug packaging is reserved for a serious investigation that specifically requires it.
- Do not ask the project owner to build, compile, install dependencies, or run heavy tests on the Samsung Android 8.1 phone or Termux. Use remote CI/engineering environments.
- Keep one official ARMv7 development branch: `hardening/rootfs-transactional-install`. Avoid branch proliferation and ambiguous APK provenance.
- Do not repeat accepted/locked work without a reproducible regression, material new evidence, or explicit owner decision.
- Do not trigger CI for documentation-only edits unless a separate verification need exists.
- Never treat a successful build as proof of runtime, security, or device acceptance.

## 3. Status model

| Status | Meaning |
|---|---|
| **ACCEPTED / LOCKED** | Owner accepted the defined scope. Reopen only for a material regression, new evidence, or explicit owner decision. |
| **BASELINE ESTABLISHED** | A verified baseline exists; ongoing compatibility/regression gates remain. |
| **PARTIAL / IN PROGRESS** | Foundational implementation exists, but one or more acceptance criteria remain open. |
| **NOT VERIFIED** | No reliable source/runtime evidence yet establishes implementation or behavior. |
| **PLANNED** | Desired capability; design and implementation have not been accepted as complete. |
| **BLOCKED** | Cannot proceed safely until a dependency, decision, or external condition is resolved. |

A workstream may contain accepted components and still remain partial overall. Every completion claim must point to a commit, test, workflow/artifact, or device acceptance that actually proves that specific criterion.

## 4. Roadmap overview — 11 workstreams

| ID | Workstream | Current planning status | Priority |
|---|---|---|---|
| WS-01 | ARMv7 / Android API 27 foundation | **BASELINE ESTABLISHED**; regression gates remain | P0 |
| WS-02 | Engineering system & Release CI | **PARTIAL / IN PROGRESS** | P0 |
| WS-03 | Security & reliability hardening | **ACCEPTED / LOCKED** for accepted Phase 2 scope | P0 |
| WS-04 | Knowledge, memory & RAG | **PARTIAL / IN PROGRESS** | P1 |
| WS-05 | Search & research experience | **PARTIAL / IN PROGRESS** | P1 |
| WS-06 | Agentic AI & tool execution | **PARTIAL / IN PROGRESS** | P1 |
| WS-07 | General Workflow Engine | **NOT VERIFIED / PLANNED** | P2 |
| WS-08 | MCP & A2A ecosystem | MCP foundations exist; A2A **NOT VERIFIED** | P1/P2 |
| WS-09 | AI Router & Control Plane | **PARTIAL / IN PROGRESS**; unified router not verified | P1 |
| WS-10 | Privacy, governance & user control | Foundations exist; cross-feature coverage **PARTIAL** | P0/P1 |
| WS-11 | Product architecture & UX integration | **PLANNED / PARTIAL** | P2 |

Priority definitions:
- **P0:** preserve or protect the supported release and accepted foundation.
- **P1:** core intelligence and platform capabilities needed for the AI Super Hub direction.
- **P2:** orchestration and product-wide integration built on stable P0/P1 contracts.

The statuses above are a planning snapshot, not a substitute for the detailed evidence and caveats in the linked engineering records.

---

## 5. Workstream definitions and acceptance criteria

### WS-01 — ARMv7 / Android API 27 foundation

**Goal:** Maintain a stable, installable RikkaHub Release for 32-bit ARM devices running Android 8.1/API 27.

**Existing foundation recorded:** ARMv7 adaptation overlay, ABI-scoped native build configuration, ELF validation, package/signature checks, and a user-confirmed install-over baseline.

**Remaining work / gates**
- Keep all packaged native libraries compatible with ELF32, little-endian, ARM/EM_ARM and the intended ARMv7 CPU baseline.
- Verify APK contains only the intended `armeabi-v7a` native payload for this target.
- Review Android API calls, permissions, exported components, foreground-service behavior, notification behavior, process lifecycle, and storage paths against API 27.
- Preserve package identity, signing fingerprint, versionCode progression, install-over behavior, and user data.
- Validate critical startup, chat, provider configuration, storage, search, knowledge, MCP, and background-service paths on supported Android 8.1 hardware when a relevant source change affects them.
- Track low-memory, cancellation, process-death, and resource-cleanup behavior without requiring heavy local work from the owner.

**Acceptance**
- Release CI validates APK packaging, ABI/ELF, package ID, and expected signer.
- Any changed critical path has targeted tests and a stated runtime/device evidence level.
- Install-over and data retention are reported as device-verified only when the owner confirms the exact artifact/build.
- No API 27 or ARMv7 regression is known and untriaged.

### WS-02 — Engineering system & Release CI

**Goal:** Make every official ARMv7 Release reproducible, traceable, and economical to validate.

**Existing foundation recorded:** Branch-scoped `armv7a-ci.yml`, pinned native overlay, source validators, JVM tests, Release packaging, ELF checks, and permanent APK v2 certificate verification.

**Remaining work / gates**
- Maintain a single official ARMv7 branch and document the relationship to upstream/base revisions.
- Review branch protection/ruleset availability and decide an appropriate policy; current audit snapshot reports branch protection disabled.
- Review dependency pinning, native source integrity/checksums, web UI lockfile behavior, action pinning, and build provenance.
- Make workflow failures diagnosable: preserve full logs, distinguish source/test/environment failures, and avoid blind reruns.
- Keep Release-only routine validation; run the smallest meaningful checks before a single integrated Release run.
- Record commit SHA, workflow run ID/conclusion, test counts, artifact ID/name, package ID, signer fingerprint, and APK checksum.
- Keep docs-only commits from triggering unnecessary Release builds.

**Acceptance**
- A Release can be traced from source commit to workflow, artifact, ABI contents, and signer.
- Failed runs have a documented root cause or explicit unknown status before retry.
- CI policy does not create unnecessary builds or Debug artifacts.
- Device validation remains separate from CI acceptance.

### WS-03 — Security & reliability hardening

**Goal:** Protect local data, network boundaries, native execution, RootFS updates, authentication, and tool execution.

**Owner decision:** Phase 2 was declared **CLOSED** by owner acceptance on 2026-11-30. Five groups (SIWC authentication/inference, SIWC refresh/revocation, MCP OAuth, RootFS recovery, and security/integrity audit) were accepted and locked on 2026-12-02. See the linked closeout/lock records.

**Operating rule**
- Do not reopen or repeat accepted Phase 2 work without a material reproducible regression, new evidence that changes the risk assessment, or explicit owner instruction.
- New findings must be recorded as new maintenance/security work, with a specific affected boundary and evidence; do not relabel historical accepted work as unfinished.

**Future maintenance gates**
- Review newly introduced network, storage, authentication, native, or tool-execution code at the boundary it changes.
- Preserve TLS/redirect/downgrade restrictions, secret redaction, safe RootFS activation/recovery, and cancellation semantics.
- Add regression coverage for any newly confirmed issue.
- Reopen locked components only when the reopening criteria are met.

**Acceptance**
- Existing accepted scope remains locked.
- Every new security issue has reproducible evidence, impact, remediation, and regression coverage where feasible.
- No blanket claim of complete security certification is made.

### WS-04 — Knowledge, memory & Retrieval-Augmented Generation (RAG)

**Goal:** Turn local documents, conversation context, and user-approved memory into scoped, reliable, attributable knowledge.

**Existing foundation recorded:** Document ingestion for PDF/DOCX/PPTX/EPUB and supported text/code formats; bounded chunking; source/revision/scope metadata; Room transactions; FTS5 with the `simple` tokenizer and native `libsimple`; workspace and conversation isolation tests.

**Remaining work / gates**
- Verify migrations 35→36 and 36→37 on the actual Room/Requery SQLite runtime, including upgrade from supported prior schemas.
- Prove FTS5 and `libsimple` load and query correctly in the packaged ARMv7 runtime; host Python SQLite fixtures are not sufficient.
- Test failed ingestion, interrupted publication, rollback/recovery, stale revision races, reindexing, source replacement, and deletion of both index metadata and managed files.
- Preserve scope isolation across global, workspace, and conversation data; reject cross-conversation attachment access.
- Define source provenance, chunk-to-source references, citation generation, and UI navigation from an answer to the original source.
- Define memory lifecycle: user visibility, edit/delete, consolidation, retention, export, and safeguards against untrusted instructions in retrieved content.
- Evaluate retrieval quality and ranking with a small, repeatable fixture set before changing chunking or ranking defaults.
- Treat embedding generation/storage/retrieval as a separate capability until actual runtime call sites and data lifecycle are verified.

**Acceptance**
- Migration and FTS runtime tests execute against the supported SQLite implementation/ABI.
- Isolation, revision consistency, rollback, and deletion have regression coverage.
- Retrieved claims can be traced to source material; missing provenance is explicit.
- Memory and Knowledge controls are understandable and respect the configured scope.

### WS-05 — Search & research experience

**Goal:** Provide resilient multi-provider web search with relevant, deduplicated, attributable results.

**Existing foundation recorded:** Explicit provider selection, concurrent search with a bounded semaphore, per-provider failure isolation, URL deduplication, and Reciprocal Rank Fusion (RRF).

**Remaining work / gates**
- Trace provider response → normalized result → tool payload → model response → citation rendering → source opening.
- Preserve provider/source provenance and publication metadata; do not invent dates or citations.
- Evaluate relevance, duplicate handling, canonical URLs, ranking stability, and malformed/partial provider results.
- Define provider health and failure visibility without allowing one failing provider to erase successful results.
- Define opt-in behavior, privacy, request limits, and safe scraping boundaries.
- Distinguish conversation-local message search from external web search.
- Keep default search usable without requiring a paid provider; optional providers remain user-configured.

**Acceptance**
- Search results retain correct source URLs and provider provenance end-to-end.
- Provider failures are isolated and visible; cancellation and timeouts are bounded.
- Citation taps open the intended source.
- Ranking changes are supported by regression fixtures or measured comparisons.

### WS-06 — Agentic AI & tool execution

**Goal:** Make assistants able to plan and execute multi-step tasks through tools with clear permissions, reliable state, and safe failure handling.

**Existing foundation recorded:** AgentLoop, streaming/non-streaming provider calls, tool execution, pending approval flow, same-provider retry, and memory consolidation using agent tools.

**Remaining work / gates**
- Map all AgentRequest constructors and every tool execution entry point.
- Define explicit execution states: planning, awaiting approval, executing, completed, failed, cancelled, and recoverable/interrupted.
- Ensure cancellation stops provider streams and tool work where supported; prevent duplicate side effects after retries.
- Enforce tool permissions at execution time, not only when building the model-visible tool list.
- Define approval requirements by tool risk and origin; never treat remote tool metadata as authorization.
- Bound tool input/output size, execution duration, recursion/step count, and resource use.
- Preserve conversation/message identity and usage attribution across streaming, retries, and tool calls.
- Prevent unsafe cross-provider fallback after visible output, tool execution, or memory side effects.
- Add audit-friendly but privacy-preserving execution diagnostics.

**Acceptance**
- Every tool call is authorized against current settings at the moment of execution.
- Cancellation, retry, approval, partial output, and failure paths have tests.
- Side-effecting tools cannot be silently duplicated by retry/fallback.
- User can understand what an agent did and why a tool was permitted.

### WS-07 — General Workflow Engine

**Goal:** Provide reusable user-defined automation beyond one-off agent tool calls and scheduled memory tasks.

**Current status:** A complete general application Workflow Engine has **not yet been verified** in the inspected source audit. Existing CI workflows and individual schedulers are not evidence of a general in-app engine.

**Design scope to investigate**
- Workflow definition model: trigger, input schema, steps, branching/conditions, outputs, and version.
- Trigger types: manual, schedule, app event, and approved external event; each trigger must be explicit and revocable.
- Execution runtime: durable state, checkpoints, cancellation, timeout, retries, idempotency, concurrency limits, and process-death recovery.
- Step types: model inference, approved tools, Knowledge retrieval, search, transformation, notification, and human approval.
- Data passing: typed inputs/outputs, secret references, scoped context, and bounded payloads.
- Governance: permissions per workflow/step, approval for risky actions, execution history, audit trail, disable/delete controls.
- UX: visual or structured workflow authoring, validation, preview, run history, failure explanation, and manual rerun.
- Resource policy: avoid battery/network abuse and ensure background execution complies with Android API 27 constraints.

**Implementation rule:** First map current schedulers, services, agent tools, and event entry points; then define the minimum viable workflow contract. Do not build a second orchestration framework that duplicates AgentLoop or Android WorkManager without a clear boundary.

**Acceptance**
- Workflow definitions are versioned and validated before execution.
- Execution survives supported lifecycle interruptions without duplicate irreversible side effects.
- Permissions and approvals are enforced for every step.
- Run history, cancellation, failure, and deletion are user-controllable.

### WS-08 — MCP & A2A ecosystem

**Goal:** Safely connect RikkaHub to external tools and other agent systems through interoperable protocols.

**Existing foundation recorded:** MCP server/session management, secure endpoint checks, OAuth/PKCE foundations, refresh lifecycle handling, tool filtering, and execution-time configuration revalidation. MCP OAuth acceptance is included in the owner-locked Phase 2 scope.

**Remaining MCP work**
- Audit remote tool discovery, name validation/collision handling, schema validation, and configuration merge behavior.
- Review defaults for newly discovered tools. Existing audit found newly discovered tools merged as enabled and not requiring approval while preserving existing settings; decide whether a safer default is required before changing behavior.
- Verify approval race handling and ensure approval is bound to the exact server/tool/input invocation.
- Preserve endpoint security, redirect restrictions, cancellation, session lifecycle, and credential isolation.
- Make server trust, tool enablement, and approval controls visible to the user.

**A2A work**
- A2A/AgentCard support is **NOT VERIFIED** by the current source audit.
- Research the current protocol specification and threat model before design.
- Define agent discovery, identity/authentication, capability declaration, task lifecycle, streaming, cancellation, and trust/approval boundaries.
- Treat remote agent descriptions and returned content as untrusted data.
- Do not equate MCP tool transport with A2A agent interoperability.

**Acceptance**
- MCP tools cannot bypass current server, assistant, tool, or approval settings.
- Remote names/schemas are validated and collisions are deterministic.
- A2A is either implemented against a documented protocol version with tests, or explicitly deferred—never claimed from partial MCP support.

### WS-09 — AI Router & Control Plane

**Goal:** Centralize task-aware provider/model selection, capability matching, fallback policy, and execution governance.

**Existing foundation recorded:** Provider/model settings, provider overrides, model catalog/heuristics, per-request provider selection, retry classification, and usage recording. A unified cross-provider router has not been verified.

**Required architecture**
- Separate task profiles, at minimum: chat agent, plain text generation, vision/OCR, memory agent, embedding, image generation, and image editing.
- Keep media generation routing separate from text routing; after a remote media task is accepted, continue polling that same provider/task ID rather than resubmitting elsewhere.
- Candidate providers must be configured, enabled, valid, and use their own credentials/configuration. Never inherit endpoint, headers, auth, or credentials from the primary provider.
- Resolve provider overrides for each candidate independently.
- Match request modality, tool/reasoning requirements, context needs, and model type conservatively. Unknown required capability means candidate is ineligible.
- Store metadata provenance/confidence (catalog, explicit user setting, heuristic, legacy/unknown) separately from the capability value. Do not silently promote heuristic defaults to verified capabilities.
- Preserve user-edited settings and backward compatibility through both DataStore and backup/restore migration paths.
- Keep the resolver pure: no network calls, credential refresh, or side effects during candidate selection.
- Apply same-provider retry first. Cross-provider fallback is opt-in and limited to explicitly eligible transient failures.
- Never fallback after meaningful visible stream output, tool execution, memory side effects, or accepted remote media work.
- Attribute usage and cost to the actual provider/model used; retain clear primary/fallback diagnostics.
- Define deterministic tie-breaking and explain why candidates were excluded.

**Acceptance**
- Resolver has deterministic tests for provider enablement, account credentials, overrides, modality, tools, reasoning, context, unknown metadata, and no eligible candidate.
- Serialization tests cover legacy settings, DataStore persistence, backup export/restore, and user-edited metadata.
- Fallback tests prove exclusions for auth, rate limits, invalid requests, cancellation, partial output, and side effects.
- Usage is attributed to the actual selected provider/model.
- Existing user-selected provider remains primary; fallback behavior is disabled by default until explicitly enabled.

### WS-10 — Privacy, governance & user control

**Goal:** Make data access, retention, credentials, memory, backups, tools, and automation transparent and user-controlled.

**Existing foundation recorded:** Android Keystore-backed secret storage, encrypted MCP configuration, backup credential sanitization, encrypted archives, HTTPS remote backup policy, and scoped Knowledge data.

**Remaining work / gates**
- Build a data inventory: credentials, provider accounts, conversations, memory, Knowledge files/chunks, MCP OAuth, workspace files, logs, exports, and analytics/telemetry if present.
- For each category document purpose, storage location, encryption, scope, retention, export, deletion, backup, and migration behavior.
- Audit Android backup/data-extraction rules and device-bound Keystore consequences for reinstall/device migration.
- Verify exported components/providers and IPC boundaries against least privilege.
- Review notification previews, lock-screen exposure, diagnostic logs, crash reporting, and redaction.
- Ensure restore is bounded, validated, recoverable, and does not silently overwrite unrelated data.
- Add consent and permission surfaces for external providers, MCP servers, remote agents, scheduled workflows, and background operations.
- Provide user-visible controls for revocation, deletion, export, and disabling integrations.

**Acceptance**
- Sensitive data flows are documented and have targeted tests.
- Backup/restore behavior and device-bound secret limitations are explicit to users.
- Revocation/deletion propagates to dependent indexes/files/tokens as defined.
- Logs and notifications do not expose secrets or unexpected private content.
- No governance feature relies solely on model instructions.

### WS-11 — Product architecture & UX integration

**Goal:** Bring the capabilities together as a coherent Personal AI Operating Environment / AI Super Hub rather than a disconnected collection of settings.

**Design direction**
- Preserve the existing Material 3 Expressive design language and Android usability.
- Prefer progressive disclosure: simple defaults, advanced controls when needed, clear state and explanation.
- Do not overload the low-resource ARMv7 device with unnecessary background processes or large UI surfaces.

**Experience areas**
- Home/dashboard: recent work, active agents/workflows, Knowledge sources, provider health, and clear actions—only where each item has reliable state.
- Unified composer: model/task selection, attachments, search, Knowledge context, and tools with visible scope.
- Provider/model management: capability and metadata confidence, account health, usage/cost attribution, and explicit fallback settings.
- Agent/tool governance: server trust, tool permission, approval prompts, execution trace, cancellation, and recovery.
- Knowledge center: source import, indexing state, scope, citations, reindex, export, and deletion.
- Search/research: source cards, citations, provider provenance, and saved research.
- Workflow center: templates, trigger permissions, execution history, and human approval.
- Privacy center: data inventory, connected services, permissions, retention, export, and revocation.
- Accessibility/performance: responsive layouts, clear empty/error/loading states, low-memory operation, and API 27 compatibility.

**Acceptance**
- Each major capability has a coherent entry point, settings model, status, and error path.
- Users can identify which model/provider, tools, sources, and permissions are active for a task.
- No UI indicates an operation succeeded until the underlying operation reports success.
- Product-wide navigation and interaction are tested on the supported Android baseline.

---

## 6. Delivery sequence and dependencies

This is a dependency order, not a calendar promise. Work may overlap only when contracts and verification boundaries are independent.

| Sequence | Delivery increment | Depends on | Exit condition |
|---|---|---|---|
| D0 | Preserve accepted ARMv7 + Phase 2 baseline | Existing accepted evidence | No regression; accepted scope stays locked |
| D1 | Release assurance & remaining platform evidence | WS-01, WS-02 | Release provenance and relevant API 27/ARMv7 gates are clear |
| D2 | Knowledge/RAG integrity and provenance | WS-01, WS-02, WS-10 | Migrations, FTS runtime, scope, recovery, citations accepted |
| D3 | Search provenance and quality | WS-02, WS-05, WS-10 | End-to-end citations and provider failure behavior accepted |
| D4 | Agent execution contract | WS-03, WS-06, WS-10 | Permission, lifecycle, cancellation, idempotency, audit accepted |
| D5 | Shared AI Router contract | WS-06, WS-09, WS-10 | Capability metadata, compatibility, fallback and usage semantics accepted |
| D6 | MCP governance and A2A decision | WS-06, WS-08, WS-10 | MCP controls hardened; A2A implemented or explicitly deferred |
| D7 | Workflow Engine MVP | WS-06, WS-07, WS-08, WS-09, WS-10 | Durable, permissioned workflows with recoverable execution |
| D8 | Unified AI Super Hub experience | WS-04 through WS-10 | Major capabilities integrated into coherent UX |
| D9 | Long-term quality and maintenance | All workstreams | Regression gates, dependency reviews, performance and lifecycle upkeep |

### Suggested implementation slices

1. **Slice A — Evidence closure:** finish source/caller mapping for open workstreams; attach exact evidence and unresolved questions.
2. **Slice B — Data/runtime integrity:** Knowledge migrations, ARMv7 FTS runtime, rollback/recovery, file/index lifecycle.
3. **Slice C — Search provenance:** end-to-end source attribution, citation rendering/navigation, ranking and provider failure fixtures.
4. **Slice D — Agent execution safety:** execution state model, permission revalidation, approval binding, cancellation and idempotency.
5. **Slice E — Router contract:** metadata provenance, compatibility resolver, persistence/backup migration, safe fallback boundary and usage attribution.
6. **Slice F — MCP/A2A:** remote tool defaults/schema/name validation, approval races, protocol research and explicit A2A decision.
7. **Slice G — Workflow Engine:** minimum durable workflow model and runtime after shared execution/permission contracts exist.
8. **Slice H — Product integration:** unify navigation, dashboards, settings, user controls, accessibility and performance.

Each slice must be scoped by evidence and reviewed before implementation. Do not trigger a Release build for a planning-only or documentation-only slice.

## 7. Global Definition of Done

A work item is complete only when all applicable conditions are met:

- [ ] Scope, non-goals, threat model (where relevant), and acceptance criteria are explicit.
- [ ] Relevant callers, dependencies, consumers, side effects, and lifecycle paths are inspected.
- [ ] Tests cover normal, boundary, failure, cancellation, concurrency, and migration cases as applicable.
- [ ] The exact diff is reviewed; no unrelated, generated, secret, or credential changes are present.
- [ ] Compatibility with ARMv7 and Android API 27 is assessed for affected code.
- [ ] Release CI is run only when source changes require it; result is tied to the exact commit.
- [ ] APK package identity, native ABI, signing, and artifact provenance are checked when packaging changes.
- [ ] Physical device behavior is claimed only with owner/device evidence.
- [ ] Documentation records evidence, remaining limitations, and reopening criteria.
- [ ] No accepted/locked work is repeated without a valid reopening reason.

## 8. Risk register

| Risk | Why it matters | Required response |
|---|---|---|
| API 27 behavior differs from modern Android | Target device runs Android 8.1 | Guard newer APIs and verify affected runtime paths |
| Native dependency drift | ARMv7 packaging/runtime can fail despite JVM tests | Pin sources, validate checksums/ELF and runtime loading |
| SQLite FTS runtime gap | Knowledge depends on native extension loading | Execute instrumentation/runtime validation on supported ABI |
| Unknown model capability metadata | Unsafe routing can select incompatible models | Track provenance/confidence; unknown is not supported |
| Partial streaming before provider failure | Cross-provider retry can duplicate or contradict output | No fallback after visible output |
| Tool side effects and retries | Duplicate external actions or memory mutations | Idempotency, approval binding, and cancellation |
| Remote MCP/A2A trust | Remote metadata and responses are untrusted | Validate schemas/identity and enforce least privilege |
| Data deletion/index drift | Stale private content may remain searchable | Transactional deletion and recovery tests |
| Workflow process death | Android lifecycle can interrupt automation | Durable checkpoints and idempotent resume |
| CI cost and artifact confusion | Unnecessary runs consume quota and obscure provenance | Release-only, one purposeful run per integrated change |

## 9. Decision log and update policy

- Phase 2 Security & Reliability is **CLOSED** by owner decision dated 2026-11-30.
- SIWC authentication/inference, SIWC refresh/revocation, MCP OAuth, RootFS recovery, and security/integrity audit are **ACCEPTED / LOCKED** by owner decision dated 2026-12-02.
- The device-validated baseline recorded in the final acceptance lock is Build #285, commit `cc42721513a05d9cdd51679ffe16a678f9efd78c`. Later successful CI runs do not automatically replace the device-validated baseline.
- SQLite hardening Release runs #342/#343 are documented in the engineering handoff. They establish CI packaging/signature/ELF and test-source compilation, but do not establish execution of the Android instrumentation test on a device/emulator.
- The current planning snapshot was checked against branch HEAD `909a5e2ec91fa26c52d47d9455581902db21f3d3` on 2026-12-04. Re-verify live GitHub state before making implementation decisions.
- Update this roadmap when a workstream changes state, an owner decision is made, or a new material dependency/risk is found. Keep detailed logs in the engineering handoff and focused acceptance documents; do not turn this roadmap into a duplicate raw audit log.
- Every status change must include a short evidence reference and date. Estimates and target dates must not be invented; add them only after scope and dependencies are known.

---

**Maintainer rule:** RikkaHub grows by verified increments. Protect the ARMv7 Release baseline, respect accepted scope, and build the AI Super Hub on explicit contracts—not assumptions.
