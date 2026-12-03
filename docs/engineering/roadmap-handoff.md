# RikkaHub Roadmap — Durable Engineering Handoff

**Updated:** 2026-12-04  
**Repository:** `mafadzanharitz-max/rikkahub`  
**Official ARMv7 branch:** `hardening/rootfs-transactional-install`  
**Verified starting HEAD:** `d97e86ccc4699124e521618e71394b957e8f824a`  
**Target:** `armeabi-v7a`, minimum Android API 27

This file is a recovery checkpoint for continued engineering if a ChatGPT session hangs or ends. It is not a claim that the roadmap is complete.

## Verified repository conditions

- Branch HEAD was verified as `d97e86ccc4699124e521618e71394b957e8f824a`.
- The commit changes only `docs/engineering/skill.md` (+55 lines); it does not contain application implementation changes.
- Branch protection is disabled (`protected: false`).
- Repository `README.md` states that the project does not accept pull requests. Do not assume PR-based integration is appropriate; use the established official ARMv7 branch and inspect each direct commit carefully.
- `.github/workflows/armv7a-ci.yml` runs on pushes to the official branch except Markdown and `docs/**` changes, or via manual dispatch.
- The workflow runs Python CI validators, applies the pinned native overlay and RootFS patches, runs module JVM unit tests, builds the GitHub Release APK, validates ARMv7 ELF entries, and verifies APK v2 signing against the permanent certificate fingerprint.
- Build #339 was previously verified successful on source commit `945388dc59270a53a250383746c774777af94bb3`; it is not a validation of application code after that commit.
- No application source change or new CI run was created during the 2026-12-04 audit checkpoint.

## Non-negotiable constraints

- Preserve package identity, release signing, keystore, secrets, and install/upgrade compatibility.
- Target ARMv7 / API 27.
- Never ask the owner to build, compile, install dependencies, or run heavy tests on the Samsung phone/Termux. Use remote GitHub Actions.
- Release-only routine validation; avoid repeated or speculative workflow runs.
- Inspect current HEAD, callers, dependencies, tests, and full diff before each source change.
- Do not claim implementation, test, build, signing, or device validation without direct evidence.
- Keep all previously agreed roadmap tracks in scope; do not narrow work to Knowledge/RAG alone.

## Whole-roadmap inventory — preliminary, requires source-level completion

Statuses below are provisional until all relevant callers, implementations, tests, and runtime evidence are inspected.

1. **ARMv7 / API 27 platform:** foundational compatibility and ELF validation exist; full runtime, install-over, and lifecycle verification still required.
2. **Engineering / Release CI:** Release workflow and signing/ELF gates exist; branch protection is disabled and reproducibility/provenance gates need review.
3. **Security hardening:** RootFS/network/native/security work exists; perform integrated audit of storage, authentication, concurrency, lifecycle, and trust boundaries.
4. **Knowledge & RAG:** ingestion, chunking, FTS5, scope and revision-related code/tests exist; verify Room rollback, Android ARMv7 SQLite FTS runtime, isolation, source control, citation, retrieval quality, reindex/recovery and deletion.
5. **Search:** MultiSearchEngine, parallel provider execution, result merge and URL deduplication via RRF exist; verify routing policy, relevance, citations, failure/fallback and health handling.
6. **Agentic AI:** AgentLoop and tool execution exist; provider selection/fallback, permission boundaries, execution lifecycle, cancellation and observability require audit.
7. **Workflow Engine:** no dedicated complete workflow-engine implementation has yet been verified; search the full source tree and document exact gaps before design.
8. **MCP / A2A:** MCP sessions/OAuth and related security tests exist; verify discovery, authorization, transport, trust boundaries and whether A2A is implemented or remains an agreed open item.
9. **AI Router / Control Plane:** provider/model settings and routing-related code exist; verify centralized policy, capability matching, fallback and governance; do not assume a router exists from isolated selectors.
10. **Privacy / governance:** inspect consent, least privilege, secret storage, data isolation, auditability, and user controls across all features.
11. **Product / UX integration:** inspect current navigation, settings and user flows against the agreed Personal AI Operating Environment / AI Super Hub scope; avoid inventing unapproved features.

## Required continuation sequence

1. Re-read `docs/engineering/skill.md` and `AGENTS.md`; fetch the live branch HEAD and workflow state.
2. Inventory the full source tree and relevant tests for all 11 tracks. For each item record exact source paths, callers, dependencies, existing tests, acceptance criteria, and evidence status: verified complete / open / blocked / not applicable.
3. Inspect all cross-track interactions before patching, especially provider routing and streaming, tool permissions, Knowledge lifecycle and Room transactions, Search provider failures, MCP authorization, Android API guards, and file cleanup/concurrency.
4. Implement only evidenced gaps, with meaningful regression tests. Keep coherent related changes together on the official branch; do not use speculative blob drafts.
5. Review the entire diff and verify the exact commit.
6. Run the Release workflow only after the integrated source change is ready. Investigate any failure from complete logs before retrying.
7. Verify tests, Release APK, ARMv7 ELF, package ID, signer fingerprint, artifact provenance and checksum. Device install-over remains unverified unless the owner confirms it.
8. Update this handoff with exact commits, workflow run IDs, test outcomes, artifacts and remaining blockers.

## Recovery rule

If the ChatGPT session hangs or ends, resume from this file and the live GitHub branch. The durable source of truth is the repository state, not uncommitted conversation drafts. GitHub Actions can continue only when a workflow has actually been triggered; this document itself does not start a background agent or guarantee autonomous work after a session ends.


## 2026-12-04 source audit checkpoint

Verified against the live branch after the handoff commit:

- Current HEAD before this checkpoint update: `1e611d80f87d41f9ed1560814e909c460f0a2e24`.
- Recursive Git tree contains 1,668 files and was not truncated.
- `AgentRequest` carries one `Provider<ProviderSetting>` and one `ProviderSetting`; `AgentLoop` calls that provider for both streaming and non-streaming generation. No cross-provider switch is present in the inspected loop.
- `ProviderHttpException.fallbackEligible` is true only for transient server/timeout HTTP kinds. This is classification only, not a fallback implementation.
- `MultiSearchEngine` runs explicitly selected search providers concurrently with a semaphore limit of 3, isolates provider failures, and merges URL-deduplicated results using RRF.
- `KnowledgeRepository` uses Room transactions for workspace-source publication/revision replacement and workspace deletion, including FTS row and chunk changes. The inspected tests include chunking, index revision, scope key and workspace lifecycle; these do not establish full Android ARMv7 runtime or Room rollback coverage.
- MCP OAuth code inspected includes HTTPS endpoint checks, PKCE, issuer validation, per-server refresh mutexes, cancellation handling and target revalidation.
- A filename scan for workflow/orchestration/scheduler/trigger found no dedicated application Workflow Engine source; a scan for A2A/Agent-to-Agent names found no matching source path. This is preliminary evidence only; behavior-level and full symbol-reference audit is still required.
- No source-code patch, application commit, or CI workflow was created during this source audit. Do not report any of the 11 roadmap tracks as fully complete based on this checkpoint.

### Next source audit targets

- Map every `AgentRequest` construction and all model/provider override paths, including chat, compression, title generation, and background tasks.
- Trace provider settings and model capability compatibility before designing fallback; prove no fallback after user-visible output and no fallback for cancellation, authentication, invalid request or rate-limit errors.
- Audit Search result citation/provenance and per-provider failure/health behavior.
- Inspect Knowledge Room migrations, FTS table creation on actual Android SQLite, transaction rollback tests, reindex failure/deletion races and source controls.
- Search symbols and runtime entry points for workflow execution and A2A rather than relying on filename matching.
- Audit permission gates for every tool, MCP trust boundaries, privacy/consent and API 27 guards.
