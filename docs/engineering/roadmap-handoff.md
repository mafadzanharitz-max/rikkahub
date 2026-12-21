# RikkaHub — Engineering Handoff & Historical Audit Notes

**Repository:** `mafadzanharitz-max/rikkahub`  
**Official ARMv7 branch:** `armv7/mainline`  
**Target:** Android minimum API 27, ARMv7 `armeabi-v7a`.

This document is **not the roadmap and not an active backlog**. It contains dated investigation notes preserved for traceability. HEADs, workflow runs, hypotheses, and “next actions” in dated entries describe the time they were recorded; none should be treated as current without checking the live repository.


## Roadmap authority

The sole authoritative project scope, workstream ownership, status, exclusions, and execution order are maintained in [`ROADMAP.md`](ROADMAP.md). Do not maintain a second roadmap or infer active tasks from the dated notes below.

CIPHER 🔐's mandatory operating behavior is defined in [`skill.md`](skill.md); repository entry-point instructions are in [`AGENTS.md`](../../AGENTS.md). Accepted CLOSED / LOCKED work is defined in [`final-acceptance-lock.md`](final-acceptance-lock.md).

## Current governance decision — 2026-12-19 (reconfirmed after Run #559)

The current owner-accepted status is **5/5 formal audit groups CLOSED / LOCKED**, as recorded in `final-acceptance-lock.md` and reconfirmed after Run #559:
- SIWC authentication/inference — **CLOSED / LOCKED**.
- SIWC refresh/revocation — **CLOSED / LOCKED**.
- MCP OAuth (#3) — **VALIDATED & CLOSED / LOCKED**.
- RootFS recovery — **CLOSED / LOCKED**.
- Accepted security/integrity audit — **CLOSED / LOCKED**.

The earlier 2026-12-19 governance note records a temporary reopening decision at that point in time; it was superseded when Run #542 revalidated and closed MCP OAuth. No formal audit group is currently open. Run #551 concerns R7 A2A SSE/session and multi-server acceptance only; it does not modify or reopen any of the five locked groups.

## Handoff usage

- Read ROADMAP.md first, then verify the live branch/HEAD and the latest relevant workflow.
- The dated sections below are historical evidence notes. They may describe old HEADs, old workflow states, hypotheses, superseded findings, or work that was later changed. They are not current status and must not be copied into the active backlog without re-verification.
- A historical hypothesis is not a confirmed defect. A historical “next action” is not automatically still required.
- Update this file only to record a meaningful recovery checkpoint or evidence correction. Do not duplicate roadmap content here.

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


## 2026-12-04 continuation — provider and integration call-path audit

Verified against live HEAD `dac1b8358c28362dd6aaa8c09ec18d26f6bf6796` (branch ref fetched directly from GitHub):

- `AGENTS.md` and the full `docs/engineering/skill.md` v1.1 were read before continuing.
- The live recursive Git tree contains 2,287 entries and is not truncated.
- `app/.../ChatRequestFactory.kt` is the app-layer constructor of `AgentRequest`: it wraps the selected provider in `UsageRecorder`, sets one `providerSetting`, and applies the turn's retry policy. `ChatService.kt` calls `createAgent` and collects `runAgent` events.
- The chat model/provider is resolved from the conversation snapshot via `Settings.getChatModelOf` and `Model.findProvider`. `findProvider` first requires the model to belong to a provider in `Settings.providers`; if `Model.providerOverwrite` exists, it returns a copy of that override with an empty model list. This override can change provider configuration and must not be discarded by naive candidate selection.
- `ProviderManager.getProviderByType` dispatches only by concrete setting type (OpenAI, Google, Claude, ChatGPT, Grok). The `Provider` interface is generic over `ProviderSetting`; no generic cross-provider router is present in the inspected path.
- Compression is a separate non-streaming path in `ChatRequestFactory.requestCompressionSummary`: it directly invokes the selected provider's `generateText` under `withRetry`, preserving the chat provider/model and request prefix. It does not pass through `AgentLoop`.
- Title and suggestion generation use `ConversationMetaGenerator`, resolve the configured fast model/provider independently, and call `generateText` directly. The inspected implementation does not use the AgentLoop or its RetryPolicy.
- `AgentLoop.stream` wraps each same-provider stream request in `withRetry`; preview updates can be emitted before a later transport failure, and retry restarts the current step from its original base message while retaining the message ID. Existing tests explicitly cover partial-stream same-provider retry. A cross-provider fallback must therefore define a stricter pre-output boundary and preserve event/message semantics; simply reusing the existing retry wrapper would not prove safe fallback.
- `RetryPolicy.NETWORK` retries IOException and `ProviderHttpException.retryEligible`; cancellation is checked via coroutine activity before retry, and HTTP auth/rate-limit/invalid-request classes are excluded. `fallbackEligible` is only a classification property; no caller implementing cross-provider fallback was found in the inspected source paths.
- `UsageRecorder` records usage under the supplied provider setting and wraps each stream/generate call. Any future router must ensure usage is attributed to the actual selected fallback provider, not the originally selected provider.
- Model metadata includes model ID/type, input/output modalities, abilities, built-in tools, provider overwrite and context length. These are candidate compatibility inputs, but no verified policy currently maps them into a safe cross-provider equivalence rule.
- GitHub code-search API returned zero results for `AgentRequest` and `runAgent`; therefore a complete repository-wide symbol-reference count is not claimed. Direct source call paths above are verified, but further reference auditing remains open.
- No application source code was modified and no workflow was triggered during this continuation. This section records inspection evidence only.

### Provider/router audit decisions

1. Do not add fallback inside `AgentLoop` yet. It would not cover compression/title/suggestion and would require careful handling of partial stream previews, tool execution boundaries, message IDs, and usage attribution.
2. First design a shared routing contract that explicitly handles selected provider, provider overwrite, candidate enablement/credentials, model identity/capabilities, request mode, and usage attribution. Do not infer equivalent models solely from matching `modelId`.
3. Audit every direct `generateText`/ `streamText` app call site and the UI/settings persistence surface before adding any opt-in setting or routing policy.
4. Continue the remaining roadmap tracks before source implementation; no track is complete solely because its foundational component exists.


## 2026-12-04 continuation — Knowledge / Search / database runtime audit

Verified source evidence on the same official branch (application source has not changed since the preceding audit):

- `AppDatabase` is schema version 37 and declares Knowledge source/chunk entities. `AppDatabaseFactory` manually registers `Migration_34_35`, `Migration_35_36`, and `Migration_36_37`; these are not omitted from the live factory despite not being declared as Room auto-migrations.
- `Migration_35_36` creates `knowledge_sources` and `knowledge_chunks` with indexes and a source foreign key. `Migration_36_37` adds `scope_key`, backfills it from nullable `workspace_id`, and replaces the global source-URI unique index with a unique `(scope_key, source_uri)` index.
- On database open, `AppDatabaseFactory` creates the message and Knowledge FTS tables. `KnowledgeFtsManager` creates `knowledge_chunks_fts` with FTS5 and tokenizer `simple`.
- The database uses `RequerySQLiteOpenHelperFactory` and loads a native extension named `libsimple` from the app native-library directory. The app Gradle file declares the Requery SQLite Android dependency. This makes the actual packaged ARMv7 SQLite/FTS extension a runtime-critical dependency.
- `KnowledgeIngestionService` supports PDF, DOCX, PPTX, EPUB and a defined set of text/code formats; enforces a 64 MiB source limit, caps at 2,000 chunks per source, chunks around 1,200 characters with 160-character overlap, and validates managed Chat attachment paths under the upload directory. Chat attachment sources are scoped to their originating conversation.
- `KnowledgeRepository` uses Room transactions for workspace and conversation index publication, source revision replacement, FTS/chunk updates, workspace deletion, and chat-file source deletion. It uses expected previous revision checks to reject stale concurrent publication.
- Existing Knowledge tests include chunking, revision, scope-key and workspace-lifecycle tests. `scripts/ci/test_knowledge_scope_sql.py` extracts the search SQL and runs it against host Python SQLite/FTS5 fixtures for workspace, global and conversation isolation plus pending/failed exclusion.
- The Android instrumentation migration tests found in the source tree cover migrations 11→12, 30→31 and 32→33. No dedicated instrumentation test for Knowledge migrations 35→36 / 36→37 or actual ARMv7 Requery FTS5 runtime was found in the inspected tree. This is an evidence gap, not proof the migration/runtime is broken.
- `SearchTools.kt` exposes `search_web` and `scrape_web`. Multi-search is used only when enabled and at least two explicitly selected providers exist. The tool description prescribes citation markers and instructs the model to inspect title, URL, publication date and content; `MultiSearchEngine` aggregates provider names in result sources and combines highlights. End-to-end citation rendering, provenance integrity and UI navigation still require audit.
- `SearchVM` is the local conversation-message search screen (scope by current/all assistants, relevance/date sort, debounced query, index rebuild); this is distinct from external web-search routing.
- No app source code was modified and no CI workflow was triggered during this audit. No Android runtime, rollback, or device test is claimed.

### Knowledge / Search audit decisions

1. Treat FTS5 + `libsimple` packaging and runtime on ARMv7/API 27 as an explicit acceptance gate; host Python SQLite tests alone are insufficient.
2. Add migration/instrumentation coverage for 35→36→37 and transactional rollback/recovery only after constructing a faithful Requery SQLite test fixture and verifying the CI emulator/device ABI can execute it.
3. Test indexing failure and stale-revision races while confirming the previous indexed revision remains searchable; test physical file deletion and Knowledge metadata cleanup as one lifecycle.
4. Trace the full search result path from provider response through tool JSON, conversation rendering, citation tap/navigation and source attribution before changing citation or ranking behavior.
5. Continue the remaining tracks: Workflow Engine/A2A symbol and runtime audit, MCP tool authorization enforcement, privacy/consent, API 27 guards, and full UX/control-plane integration.


## 2026-12-04 continuation — MCP authorization / tools / Workflow-A2A inventory

Verified against the current official branch HEAD `317696b3ee54a5f3b916d242d9e5819149e0504e`. Repository tree: 2,287 entries, not truncated. `AGENTS.md` and `docs/engineering/skill.md` were re-read.

### MCP security and lifecycle

- `McpManager` configures OkHttp/Ktor with redirects disabled. Its comments explicitly note that MCP headers may carry secrets and requests must not follow HTTPS-to-HTTP redirects.
- `requireSecureMcpEndpoint` rejects blank/malformed endpoints, URL user-info credentials, and remote cleartext HTTP; HTTPS remote and explicit loopback HTTP are accepted. Unit tests cover HTTPS, loopback, remote HTTP rejection, and URL credentials.
- `McpSessionRegistry.callTool` re-reads the current SettingsStore configuration before contacting the remote server. It validates server enabled/name, endpoint scheme, tool existence/enabled state, and approval requirement; then repeats policy checks under the per-session lifecycle mutex immediately before remote invocation. It also rejects detached/replaced sessions and configuration drift.
- MCP server/tool execution requires the server to be enabled, included in the current Assistant's MCP server list, and the tool enabled in server configuration. `ChatToolFactory` builds tool definitions only from this filtered set.
- Approval is wired through `Tool.needsApproval`, AgentLoop's pending/approved state, and `executeWithApproval`; MCP execution checks the approval flag again in the registry. The settings UI exposes a per-tool approval switch and persists it.
- Important default: newly discovered remote tools are merged as `enable=true` and `needsApproval=false`; existing tool enable/approval settings are preserved by name. Thus a newly synced MCP tool can be invoked by the agent without a separate approval prompt unless the user enables the approval switch. This is verified behavior, not proof of an exploit; governance policy must decide whether new tools should instead default disabled or require approval.
- MCP tool names are composed as `mcp__<serverName>__<remoteToolName>`. `ChatToolFactory` validates the server name characters but the inspected code does not validate remote tool-name characters or uniqueness of the final composed names. Duplicate server names and matching remote tool names could create collisions; malicious or malformed remote tool names may also violate provider tool-name constraints. No exploit or provider rejection has been demonstrated. Add explicit tests and verify upstream provider constraints before patching.
- Existing MCP tests cover endpoint security, connection-key behavior, OAuth network/issuer/attempt policies, image size limits, and schema conversion. The inspected tests do not establish end-to-end approval enforcement under concurrent settings changes, duplicate composed names, or newly discovered tool default policy.
- OAuth state `toString` masks client secret/access/refresh tokens. `McpManager.callTool` withholds raw remote exception detail from conversation output. These are positive controls, but full credential storage/backup/logging lifecycle still needs audit.

### Workflow Engine / A2A inventory

- Recursive tree filename scan found no application Workflow Engine implementation or A2A/AgentCard-named source path.
- Workflow-related filenames found were GitHub CI workflows, the memory consolidation scheduler and its test, plus a chat-generation pipeline document. These do not establish an in-app general Workflow Engine.
- No dedicated A2A source path was found. Filename scans are preliminary only; no repository-wide source-symbol absence claim is made because GitHub code search did not provide a reliable exhaustive symbol index.
- Therefore both tracks remain OPEN / NOT VERIFIED, not declared absent or complete.

### Android target and tool permissions — partial scope only

- Current app manifest declares `minSdk=27` in Gradle and several newer Android permissions/foreground-service types. Manifest entries alone do not establish runtime compatibility; API guards, merged manifest, service startup behavior and packaged ARMv7 native libraries remain to be verified.
- AgentLoop enforces `Tool.needsApproval` before executing pending tool calls, and local tools can declare their own approval callback. The MCP flow has a second policy check at the remote boundary. The inspected Phone Use tool has multiple runtime safety checks (overlay/controller availability, foreground-self blocking, blocked package checks); this is not a complete audit of all local tools.
- No source code was changed and no CI workflow was triggered during this audit.

### Decisions / follow-up

1. Define the MCP default trust policy for newly discovered tools. Evaluate fail-closed defaults (disabled and/or approval-required) against compatibility and user expectations; do not silently change existing saved choices.
2. Validate composed tool names and collisions deterministically, preserving server/tool identity. Add tests for duplicate server names, duplicate remote tool names, invalid characters, and provider-specific naming constraints.
3. Add registry-level tests proving approval remains enforced when settings change between proposal, approval, and invocation; include server/tool disable and session replacement races.
4. Continue source-symbol search for workflow definitions, scheduling, execution persistence, retry/cancel/recovery and A2A protocol surfaces. Do not infer nonexistence from filenames alone.
5. Finish API 27 runtime guard, native ABI, manifest merge, local-tool permissions, privacy/consent and product UX/control-plane audits before implementation planning is frozen.


## 2026-12-04 continuation — credential storage / backup / Android lifecycle audit (partial)

Verified source evidence:

- `SettingsFields.kt` defines `SettingsSecretCodec` backed by `SecretCipher` (Android Keystore AES/GCM). Sensitive settings fields use encrypted JSON/string codecs. The MCP server list is persisted through `encryptedJson(MCP_SERVERS, Settings::mcpServers)`, so MCP OAuth client secrets and tokens contained in that object are encrypted at rest in DataStore.
- `PreferencesStore` performs an atomic first-start migration of legacy plaintext sensitive settings before exposing loaded settings. The inspected list includes provider settings, MCP servers, network settings, WebDAV/S3 settings, media generation and TTS providers. If migration/read fails, it does not silently fall back to empty defaults.
- `SecretCipher` documents a device-bound, non-exportable Android Keystore AES key. This means ciphertext cannot be decrypted after uninstall/device migration unless the caller re-provisions the secret; this is an explicit portability constraint.
- Portable backups omit ChatGPT SIWC credentials and registration data from exported settings, covered by `BackupCredentialPrivacyTest`. Backup archives use password-derived AES-GCM encryption; SSH credentials are transformed from device-bound ciphertext into portable password-encrypted ciphertext in the database snapshot, then rebound to the destination device Keystore during restore. The inspected code does not prove every credential class is excluded from portable backup; MCP OAuth data is retained inside the password-encrypted archive by current settings serialization.
- Backup transport requires HTTPS for remote endpoints, permits HTTP only for loopback, rejects URL user-info credentials, caps archive size at 2 GiB and enforces streamed byte limits. Restore uses a mutex, stages content, validates paths and database schema before publishing; full archive traversal/rollback test coverage still needs inspection.
- `allowBackup=false` is declared in the application manifest. This is a positive baseline but does not replace review of platform data-extraction rules, app-private files, exported providers and explicit backup flows.
- Foreground service implementations inspected for chat generation, memory dreaming, background shell and local web server use an Android-version branch: API 34+ calls `ServiceCompat.startForeground` with declared service type; earlier versions use the legacy `startForeground`. The chat generation service includes `onTimeout` handling. This supports the inspected paths but is not a complete API 27 compatibility audit.
- `app/build.gradle.kts` currently declares `minSdk=27`, `targetSdk=37`, and its ABI filters/splits list only `arm64-v8a` and `x86_64`. This is a critical live configuration discrepancy against the project mandate of ARMv7 `armeabi-v7a`. Prior CI/overlay patching may transform build configuration during workflow execution, but the checked-in Gradle file itself does not currently declare ARMv7. Must trace the complete workflow patch/build pipeline and inspect the final APK ABI before any Release claim. Do not change signing or package identity.
- Existing CI helper scripts found include ARMv7 ELF verification and overlay/updater/RootFS patch validators, plus Knowledge SQL tests. No dedicated API-27 runtime guard test script was found by filename inventory. This does not prove no relevant unit tests exist.
- GitHub source-search queries for `A2A`, `AgentCard`, `WorkflowDefinition`, `WorkflowRun`, `WorkflowEngine`, and `workflowId` returned no results. The connector search result is not an exhaustive source index, so no proof of nonexistence is claimed.

### High-priority verification gate

The checked-in `app/build.gradle.kts` ABI filters are inconsistent with the ARMv7 mandate. This is not a cosmetic finding. Before the next Release build or any source implementation:
1. Read the full `.github/workflows/armv7a-ci.yml` and every invoked patch/build/validation script.
2. Determine exactly where `armeabi-v7a` is injected and whether both APK split and native dependency packaging include it.
3. Inspect the final Release APK's ZIP ABI directories and every native ELF header, machine type, and minimum Android API requirement.
4. Compare against a previously verified ARMv7 Release artifact and certificate fingerprint.
5. Only then decide whether the Gradle configuration is an intentional CI overlay or a repository configuration defect.

No application source code was modified and no workflow was triggered during this continuation.


## Correction — checked-in Gradle ABI vs CI overlay (2026-12-04)

The earlier ABI discrepancy is resolved by tracing the full workflow and the exact pinned overlay source; it is **not currently classified as a build-configuration defect**.

- The checked-in `app/build.gradle.kts` is upstream configuration and declares `arm64-v8a` / `x86_64`. The workflow intentionally fetches overlay repository commit `70b7cae6f8c5200bc6af7337a9c83b991bdc1f14`, then runs its pinned `apply-overlay.py`.
- That script appends `apply(from = rootProject.file("fork/armv7.gradle"))` to app Gradle configuration and `apply(from = rootProject.file("fork/armv7-libraries.gradle"))` to root Gradle configuration.
- The exact pinned `fork/armv7.gradle` clears app ABI filters, sets only `armeabi-v7a`, and disables ABI splits. `fork/armv7-libraries.gradle` applies the same ABI to Android library subprojects.
- The workflow then builds the ARMv7 native components into `app/src/main/jniLibs/armeabi-v7a` and `workspace/src/main/jniLibs/armeabi-v7a`.
- The Release APK validation rejects every native library path outside `lib/armeabi-v7a/`, requires the expected native library set, and runs `verify-armv7-elf.py` to check ELF32 little-endian, ARM machine, ARMv7 CPU architecture and required exported symbols.
- The CI mutates a runner-local copy of `fork/config.json` to NDK `28.2.13676358` before applying/building the overlay, aligning with the pinned sqlite-android toolchain. The external overlay's committed default config alone is not the effective workflow value.
- Therefore the prior note that the checked-in Gradle ABI mismatch was a high-priority unresolved gate is superseded: the workflow has a deterministic, pinned ARMv7 overlay and strict final APK ABI validation. Actual validation still depends on a successful workflow for the exact source commit under review; source inspection alone does not certify a new artifact.
- The CI's current release signing check also verifies APK v2 and the permanent certificate SHA-256. No signing configuration or secret was modified during this audit.

## 2026-12-04 continuation — SQLite extension-loading hardening (implemented; runtime test pending)

### Verified source finding

- The pinned dependency `requery/sqlite-android` at upstream commit `80cedc8888df2fe1d22d7f9bf8d9287f621624be` used `sqlite3_enable_load_extension(db, 1)` inside JNI `nativeLoadExtension()`. That API enables both the C extension loader and SQL `load_extension()` function.
- The same JNI function declared `char* errorMessage` without initialization, then used it on a failure path even if SQLite had not allocated an error string.
- SQLite documents `sqlite3_db_config(db, SQLITE_DBCONFIG_ENABLE_LOAD_EXTENSION, ...)` as the safer control when only the C API should be enabled and SQL `load_extension()` should remain unavailable.

### Changes committed

- Commit `1fecc10dce83e5fbedbe8bd54a5d9b2d0534120d` on `hardening/rootfs-transactional-install` vendors the pinned Requery Android library source under `third_party/sqlite-android`, preserves its Apache-2.0 license and records upstream provenance.
- The vendored Gradle module is scoped to `armeabi-v7a`; the app now depends on the local module instead of the JitPack artifact. The SQLite amalgamation remains version 3.50.4, matching the pinned upstream build.
- JNI extension loading now uses `sqlite3_db_config(SQLITE_DBCONFIG_ENABLE_LOAD_EXTENSION, 1)`, invokes `sqlite3_load_extension()`, then disables the C API loading option. SQL `load_extension()` is not intentionally exposed.
- The native error pointer is initialized and error formatting falls back to `sqlite3_errmsg()` when no allocated extension error string exists.
- Added `SQLiteExtensionSecurityTest` to exercise loading the configured `libsimple.so`, FTS5 tokenizer `simple`, and rejection of SQL `load_extension(?)`.
- Added a Python source guard `scripts/ci/test_sqlite_extension_security.py`.
- Follow-up workflow-only commit `781f2b933131a2a8f1a101e6cfe43c10b4b221be` adds compilation of the Android instrumentation test source to the existing CI Gradle test command. No app Debug APK packaging task was added.

### CI evidence

- Run #342: [GitHub Actions](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/47252003469), run ID `47252003469`, source commit `1fecc10dce83e5fbedbe8bd54a5d9b2d0534120d`, conclusion `success`.
- Run #342 passed the new Python source guard, existing JVM tests, Release APK build, ARMv7 ELF validation and permanent signing-certificate check. The vendored SQLite native module task `:sqlite-android:buildNdkBuildRelease[armeabi-v7a]` completed.
- Release APK audit: 15.40 MiB; 13 native libraries validated as ELF32 little-endian ARMv7. APK Signature Scheme v2 passed; certificate SHA-256 remained `e03d78eb2eaffe01a278f6d755698065bea6030d7f7ca937ec556345de1b3987`.
- Artifact: `RikkaHub-3.3.0-ARMv7a-release`, artifact ID `15801669071`, uploaded 2026-12-04T02:40:51Z. Archive SHA-256: `fd60564c44ea38396769e2770f943b6b6f99c15b2608f3814c92c8533ad06453`.
- Run #343: [GitHub Actions](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/47252062918), run ID `47252062918`, workflow-only commit `781f2b933131a2a8f1a101e6cfe43c10b4b221be`, conclusion `success`. It passed the new Python source guard and compiled `:sqlite-android:compileDebugAndroidTestJavaWithJavac`.
- These runs establish native compilation, Release packaging/signing, source-guard execution and instrumentation-test Java compilation. They do **not** establish execution of the Android instrumentation test on a device/emulator, nor prove runtime SQL extension rejection on ARMv7 API 27.

### Remaining risks / next verification

1. Run a supported runtime test for `SQLiteExtensionSecurityTest`. Current CI has not executed it. Do not describe runtime behavior as verified until an emulator/device test actually runs.
2. Check the SQLite amalgamation download's integrity controls. The vendored Gradle task still downloads the official 3.50.4 archive over HTTPS; verify whether a pinned SHA-256 can be added without changing the upstream SQLite version.
3. Review JNI edge cases and test failure paths, including extension load failure and whether extension loading is disabled after every attempt.
4. Recheck the latest branch HEAD before further edits; at this checkpoint it is `781f2b933131a2a8f1a101e6cfe43c10b4b221be`.

### Follow-up verification — latest Release run

- Run #343 also completed the full Release pipeline after the workflow-only change, not merely the instrumentation source compilation.
- Release APK: 15.40 MiB; 13 ARMv7 ELF native libraries validated; APK v2 signature and permanent certificate fingerprint passed.
- Release artifact: `RikkaHub-3.3.0-ARMv7a-release`, artifact ID `15801933813`, size 15,248,987 bytes. Uploaded archive SHA-256: `96d492e2575d229131d3407b5af8941e925562179a54029ba7f8bcf077a4a586`.
- Run #343 still did not execute `SQLiteExtensionSecurityTest`; only `:sqlite-android:compileDebugAndroidTestJavaWithJavac` compiled it. Runtime behavior remains unverified.
- The handoff update itself is recorded in commit `a35e6db02459c6d4607a091ebba1e20a3026880e`. Recheck the live branch HEAD before any subsequent action.


## 2026-12-07 continuation — emulator workflow diagnosis and Release run #414

**Live branch verification**
- Official branch: `hardening/rootfs-transactional-install`.
- Current HEAD at the time this note was prepared: `36b1bcac6a76b807c8bdb2b0b13159b5823b29b5`.
- The two latest commits change only `.github/workflows/armv7a-ci.yml`; no application source, package identity, ABI configuration, signing, or secrets were changed.

**Confirmed #413 failure**
- Workflow #413 / run ID `47766073949`, source commit `22b4227dceed61f18de9c2c394d4b8f513cbb3e5`, failed in the optional Knowledge reconciliation instrumentation step before Gradle instrumentation started.
- The log reported `/usr/bin/sh: 1: Syntax error: end of file unexpected (expecting ")` after the emulator's ABI property was empty while ADB reported an offline device.
- The pinned `android-emulator-runner` parser handles script input line-by-line; the previous literal YAML block split a multi-line shell construct across invocations. The `case` statement was therefore not executed as one shell program.
- This is a workflow script/ADB readiness failure, not evidence of an application source or ARMv7 Release build defect.

**Workflow-only corrections**
- Commit `4e89d9ce3d263726739ed2c1cdbc0efb2d26d311` changes the emulator script to a folded YAML scalar and adds bounded ADB device/boot readiness checks before ABI inspection. The shell control flow is separated by explicit semicolons so the runner receives one shell command.
- Commit `36b1bcac6a76b807c8bdb2b0b13159b5823b29b5` keeps the emulator script in a single folded command and adds `.github/workflows/armv7a-ci.yml` to `push.paths-ignore`, preventing workflow-only edits from triggering another routine Release build.
- These changes have been inspected in the live workflow file. The emulator script itself has not yet been exercised by a new manual-dispatch run; do not claim the instrumentation issue is runtime-verified fixed.

**Release workflow #414**
- Run ID: `47783379170`.
- URL: https://github.com/mafadzanharitz-max/rikkahub/actions/runs/47783379170
- Trigger: push from commit `4e89d9ce3d263726739ed2c1cdbc0efb2d26d311`. Application source matches the current branch; commit `36b1bcac` only adjusts workflow configuration and does not trigger another run because of the new path ignore.
- At this checkpoint, native overlay and RootFS adaptation steps passed; Debug unit tests completed successfully; diagnostic artifact `16042243836` was uploaded. Release APK creation was still in progress. ELF validation, APK optimization report, signature verification, and Release artifact upload were pending.
- This push run does not satisfy the manual-only Knowledge instrumentation condition. No instrumentation result should be inferred from #414.
- Do not start another run while #414 is active. After completion, inspect the exact job result, artifact, ABI/ELF, package identity and permanent signer. If the Release gate passes, classify the APK using section 14 before requesting any device action.

**Cost and verification policy**
- No current GitHub billing amount was available from the repository Actions endpoints; do not infer remaining budget from workflow count or elapsed time.
- Avoid a manual-dispatch run solely to repeat the same Release build. First assess whether instrumentation can be validated independently or attached to a future necessary integrated source-change run without unnecessary duplicate Release work.
- The current instrumentation fix remains **implemented but not yet exercised**. Keep this distinction explicit until a manual-dispatch run actually reaches and completes the instrumentation step.

**Next actions**
1. Wait for #414 to finish; inspect failure logs or verify the Release artifact and signing/ELF outputs.
2. Update this handoff with final run outcome and artifact/checksum only after evidence is available.
3. Continue the whole-roadmap source audit from the existing 11-workstream inventory. Preserve the accepted/locked Phase 2 scope and avoid reopening it without a material regression.

## 2026-12-07 follow-up — Release run #414 completed

**Live repository state**
- Official branch: `hardening/rootfs-transactional-install`.
- Current HEAD before this handoff update: `5bfdcfe515debbc3d87a6ff5c727a26ce21308b5`.
- HEAD commit `5bfdcfe` updates only this handoff document; no app source, package identity, ABI, signing, or secrets were changed by it.
- The workflow run checked out source commit `4e89d9ce3d263726739ed2c1cdbc0efb2d26d311`. Subsequent branch commits before current HEAD were workflow-only or documentation-only.

**Release run #414 — final evidence**
- Run ID: `47783379170`; conclusion: `success`; event: `push`.
- Job `build-armv7a`, job ID `146507497622`: completed successfully.
- Debug unit-test step completed successfully. The separate manual-only Knowledge reconciliation instrumentation step was skipped because this was a push event; the emulator workflow correction is therefore still not exercised by this run.
- Release build completed: `BUILD SUCCESSFUL in 4m 54s`.
- Actual Release APK: `app/build/outputs/apk/github/release/app-github-release.apk`; reported size: 15.44 MiB.
- ELF gate passed for all 13 native libraries: ELF32, little-endian, EM_ARM, Tag_CPU_arch=10 (ARMv7); ET_DYN except `proot_loader` ET_EXEC.
- APK Signature Scheme v2 verification passed. Permanent release certificate SHA-256 matched `e03d78eb2eaffe01a278f6d755698065bea6030d7f7ca937ec556345de1b3987`.
- Release artifact: `RikkaHub-3.3.0-ARMv7a-release`, artifact ID `16043957245`, size 15,297,133 bytes. Artifact archive SHA-256: `41fe8a7e013270d3c43a1273cb3c1bf29c30b40ae8574eafa95d722a9f2d3e6f`. Uploaded 2026-12-07T08:52:42Z; expires 2026-12-10T08:52:41Z.
- Diagnostic artifact: `armv7a-unit-test-diagnostics`, artifact ID `16042243836`, archive SHA-256 `7e30b2e0547f1370942fcd6d8891e28b3875c25f08790026ccc35f2319b81f03`.
- Run URL: https://github.com/mafadzanharitz-max/rikkahub/actions/runs/47783379170

**Scope and limitations**
- This establishes Release packaging, ARMv7 ELF validation, permanent signer verification, and successful CI test steps for source commit `4e89d9c`.
- It does not establish physical-device installation/install-over, runtime behavior on Android API 27, or successful execution of the optional Knowledge instrumentation test.
- Package/application ID was not independently extracted from the APK in this verification; do not claim it was checked by this follow-up.
- Classification: **OPSIONAL** for device installation. No device action is required to continue the source audit; preserve the known device baseline.

**Next actions**
1. Do not rerun Release solely to repeat the successful #414 checks.
2. Keep emulator/Knowledge instrumentation as **implemented but not runtime-verified** until a future justified run actually executes it.
3. Continue one bounded workstream from the 11-track roadmap, with source/call-path inspection before any patch.

## 2026-12-07 continuation — instrumentation task coverage and CI cost correction

**Verified source findings**
- `SQLiteExtensionSecurityTest` is located in the Android library module `third_party/sqlite-android`, not in the app module.
- The existing CI unit-test command only compiled `:sqlite-android:compileDebugAndroidTestJavaWithJavac`; this proves Java test-source compilation, not test execution.
- The existing emulator command ran only `:app:connectedGithubDebugAndroidTest`. That task targets the app module and does not execute the separate library module's Android instrumentation test source set.
- The library test exercises the actual `libsimple.so` extension, FTS5 tokenizer registration, and rejection of SQL `load_extension()`.
- `SQLiteConnection.open()` catches `SQLiteException` during connection initialization and calls `dispose(false)`; `dispose(false)` invokes `nativeClose()`. Therefore, if enabling/disabling extension loading or loading the configured extension fails during connection initialization, the partially initialized connection is closed rather than returned to the pool.
- The JNI implementation attempts to disable `SQLITE_DBCONFIG_ENABLE_LOAD_EXTENSION` immediately after `sqlite3_load_extension()`. If disabling fails, the initialization reports an error; the Java open path then disposes the connection. This is source-level control-flow evidence, not runtime verification.
- The CI native build overlay pinned at `vendored snapshot 70b7cae6f8c5200bc6af7337a9c83b991bdc1f14` builds `libsimple.so` for `armeabi-v7a` and copies it into `app/src/main/jniLibs/armeabi-v7a`; the test module's androidTest source set consumes that directory.
- SQLite's official documentation confirms that `SQLITE_DBCONFIG_ENABLE_LOAD_EXTENSION` enables/disables the C API independently of the SQL `load_extension()` function. The SQL function remains disabled when the option is set to 1. Sources: https://www.sqlite.org/c3ref/enable_load_extension.html and https://sqlite.org/c3ref/c_dbconfig_defensive.html.

**Root cause**
- The Android library instrumentation test was compiled but was not included in the emulator execution command. The existing workflow therefore could not claim runtime coverage of `SQLiteExtensionSecurityTest`, even if the app module's Knowledge instrumentation tests passed.

**Workflow correction committed**
- Commit: `3d4cc747813ce4f786134c9a246205a7a7dd28e0`.
- File changed: `.github/workflows/armv7a-ci.yml` only.
- The manual emulator step now executes `:sqlite-android:connectedDebugAndroidTest` and then `:app:connectedGithubDebugAndroidTest` sequentially on the same booted emulator.
- When `workflow_dispatch` is started with `run_knowledge_instrumentation=true`, Release signing setup, Release APK packaging, ELF/size/signature checks, and Release artifact upload are skipped. The dispatch is now intended to validate instrumentation without repeating the Release build.
- Normal push runs and manual dispatches with the instrumentation input false retain the normal Release path.
- The workflow-only commit is covered by the existing `push.paths-ignore` entry for `.github/workflows/armv7a-ci.yml`; no automatic Release run was requested for this workflow edit.
- No application source, dependency version, ABI, package identity, signing configuration, keystore, or secret was changed.

**Remaining verification**
- The updated manual-dispatch path has not yet been executed. Do not claim either instrumentation test passed or that the emulator script is runtime-verified.
- No CI run was started for this workflow-only change to avoid a redundant Release build.
- The vendored SQLite Gradle task downloads the fixed official SQLite 3.50.4 amalgamation URL over HTTPS, but the task does not currently verify a pinned archive digest. The official 3.50.4 release page publishes the SHA3-256 of `sqlite3.c`, not the archive digest. A trustworthy archive digest still needs independent verification before adding an integrity pin. Source: https://www2.sqlite.org/releaselog/3_50_4.html.
- The SQLite extension-loading source guard remains a textual guard; the Android instrumentation test is the runtime check that is still pending.

**Next bounded task**
1. Independently establish the official SQLite 3.50.4 archive integrity value, or document a reproducible source-file verification strategy based on the official release's published `sqlite3.c` SHA3-256.
2. Only after the integrity value is independently verified, add the narrow checksum gate and a regression test. Do not change SQLite version or native build flags as part of that task.
3. Run the manual instrumentation-only dispatch when the next necessary CI window is approved; it now skips Release packaging and should execute both library and app instrumentation suites.
## 2026-12-07 continuation — global Knowledge revision atomicity

**Verified root cause**
- KnowledgeIngestionService.indexExternalText() handles manual text and remote text sources; importDocument() handles Android content-provider documents.
- Before this correction, both paths persisted a new PENDING source through KnowledgeRepository.saveSource() before extraction/embedding completed.
- saveSourceInTransaction() deletes the prior revision's FTS rows and chunks immediately when the content hash changes. If extraction or embedding then failed, markIndexingFailed() marked the source failed and deleted its FTS rows/chunks again.
- Consequently, a failed refresh of an already indexed global/manual/remote/document source could make the previous searchable revision unavailable. Workspace and conversation ingestion already use expected-revision checks and transactional publication, so the global path was inconsistent.
- This is a source-level verified failure path. No claim is made about a user's device data having been affected.

**Correction committed**
- KnowledgeRepository.replaceGlobalIndexedContent() now validates the expected previous revision and atomically publishes source metadata, chunks and FTS rows only after extraction/embedding succeeds.
- KnowledgeRepository.recordGlobalIndexFailure() records a new failed source, or annotates an existing source while preserving its previous status, content hash, chunks and FTS rows.
- KnowledgeIngestionService no longer writes a premature PENDING row for global imports. Both remote/manual text and Android document imports use the atomic publish/failure methods.
- Added KnowledgeGlobalRevisionTest with five Android instrumentation cases: preserve old revision on failure, successful replacement, rollback after a forced database write failure, reject stale concurrent replacement, and record initial import failure.
- Source commits: dafc54a66cee0349e2d276fd2577431579f46173, 39d4512f8fed8deeeec3aff8e32ee9aa4fcbcc8e, e5b9d7ee15eea998f859800530fbb42e89f27772.
- Test commits: 514989294409a6160cb6abf39dccf9bf1d545599, bc38953a4a075bcc6def9d860bcdd2ff44036135, 14641eb9af95bf3af56af0d990fc42ae2a903824.

**Verification and limits**
- Live branch HEAD: 14641eb9af95bf3af56af0d990fc42ae2a903824.
- Re-read the updated repository, ingestion and instrumentation test files. Confirmed both global import call paths use atomic publication and no longer call saveSource(source) before indexing.
- Confirmed all six source/test commits above have zero push-triggered workflow runs.
- No Gradle test, Android instrumentation test, APK build, emulator run or physical-device test was executed. The five new instrumentation tests are present but remain NOT EXECUTED.
- Existing CI manual instrumentation path is the relevant remote runtime route; it runs the app and SQLite library instrumentation suites on an API 30 emulator that must expose ARMv7 compatibility. It does not establish Android API 27 physical-device behavior.
- Knowledge migration SQL is covered by the host SQLite script for 35→36→37→38, but Room/Requery migration behavior and FTS5 libsimple runtime on target hardware remain unverified.

**Next bounded Knowledge checks**
1. Continue source/call-path review of global source deletion, manual-file cleanup and reconciliation; verify there are no orphaned files or stale metadata paths.
2. Review Knowledge retrieval/citation integration and semantic/FTS fallback behavior, including concurrency and lifecycle boundaries.
3. Keep migration/runtime gaps explicit. Do not run the manual instrumentation workflow or any APK build merely to claim the trigger works; decide on a justified remote validation window after the remaining static audit.


## 2026-12-07 continuation — manual Knowledge file reconciliation and retrieval-scope audit

**Verified manual-file failure path**
- `KnowledgeVM.deleteSource()` first deletes the Knowledge database row and only then calls `KnowledgeIngestionService.deleteManualSourceFile()`.
- The filesystem delete is outside the Room transaction. If the process stops after the row deletion but before the file deletion, the file under `filesDir/knowledge_manual/<UUID>.txt` is no longer referenced by any Knowledge source.
- Startup reconciliation previously handled orphaned Chat attachments and Workspace sources/managed files, but did not enumerate or clean orphaned manual Knowledge files.
- Manual import writes the file before publishing the source row. A crash in that interval can also leave a file with no source row. The new cleanup must therefore distinguish old orphan files from recent imports.

**Correction committed**
- `KnowledgeSourceDAO.getManualSourceUris()` returns all persisted `manual://` source URIs, including FAILED/PENDING records, so a failed-but-retained source file is not mistaken for an orphan.
- `KnowledgeRepository.reconcile()` now performs a best-effort manual-file cleanup after the Room transaction completes.
- Cleanup is restricted to direct `.txt` files whose basename matches the existing 36-character manual source ID format, whose canonical parent is exactly the canonical `filesDir/knowledge_manual` directory, and whose last-modified time is older than a 24-hour grace period.
- Files referenced by any manual source row are retained regardless of source status. Recent unreferenced files are retained to avoid racing an import that has written its file but has not yet committed its source row.
- Added an Android instrumentation regression case that checks deletion of an old unreferenced file while retaining an old file referenced by a FAILED source and a recent unreferenced file.
- Commits:
  - DAO query: `4ff148f86b231f9766a629e0e7908658573c632d`
  - Initial cleanup: `6987705a4481b6ce237fed32da812ddc9293b85c`
  - Instrumentation case: `4b2a7e0ca760bee8e54d5d3a15149aed7ec1a904`
  - Canonical-directory containment guard: `5609b181d6001fa340e2f2cbc7db0410935e2161`
  - Recent-file grace-period case: `ccbd226eb2fa0b310f0711964822a158db4b47ba`

**Retrieval and citation audit**
- `KnowledgeRepository.searchGuarded()` runs lexical FTS first, then semantic retrieval when a query embedding is available, and fuses both result sets using reciprocal-rank contributions.
- When embedding is disabled or query embedding fails, `KnowledgeEmbeddingService.embedQuery()` returns `null`; the repository retains lexical FTS results. A provider failure therefore does not inherently disable FTS retrieval.
- Semantic candidate collection is deliberately bounded to the 1,500 most recently updated eligible chunks before cosine scoring. This is a recall/performance trade-off; older semantic-only matches can be outside the candidate window, while FTS remains available.
- Retrieval scope is exactly the active Workspace plus the current conversation's own Chat attachments when a Workspace is selected; without an active Workspace, the global Knowledge scope replaces the Workspace scope. Other conversations' Chat sources are excluded.
- The system prompt previously described only Workspace and Chat attachments, omitting the global-scope case. The wording now reflects the actual scope selection. The prompt still marks retrieved content as untrusted and includes source name, URI and page number where available, with a combined excerpt cap of 6,000 characters.
- Prompt wording and its unit-test assertion were updated in commits `7da6ebdfbedf2191b10c21f64b5616608fa2bc17` and `727b2bd492bae80b80adea8537f71d71f86ab0ff`.

**Verification and limits**
- Live branch: `hardening/rootfs-transactional-install`.
- Latest code commit at the time of this checkpoint: `727b2bd492bae80b80adea8537f71d71f86ab0ff`; the handoff update itself will create a documentation-only commit.
- Re-read the changed DAO, repository, instrumentation test, ChatRequestFactory and prompt unit test from the live branch. Confirmed the cleanup query, 24-hour grace period, canonical directory guard, recent-file test, and corrected scope wording are present.
- The five code/test commits in the manual-file cleanup sequence and the two prompt commits have zero push-triggered workflow runs. No CI workflow was started.
- No Gradle/JVM test, Android instrumentation test, emulator run, APK build, or physical-device test was executed. The new instrumentation case and prompt assertion are **committed but NOT EXECUTED**.
- The cleanup is best-effort: filesystem deletion failure is not promoted to a reconciliation failure. A stale orphan may remain if Android refuses deletion; the next reconciliation can retry.
- The 24-hour grace period intentionally delays cleanup of interrupted recent imports. No file outside the canonical managed directory or with a non-matching basename is eligible.

**Next bounded checks**
1. Continue auditing source deletion and lifecycle callers for non-manual global sources, including content-provider URI permissions and stale source rows.
2. Inspect FTS query construction, ranking/fallback behavior and source provenance under mixed global/Workspace/Chat results.
3. Keep Room migration, FTS5 native runtime, and the pending Knowledge instrumentation suite classified as unverified until the justified manual instrumentation-only workflow is run. Do not run a Release APK build for this static/source change.


### Follow-up — retrieval scope wording and remaining deletion review

- The retrieval scope helper and its tests confirm that a turn with an active Workspace searches that Workspace plus the current conversation's Chat scope; without an active Workspace it searches the global scope plus the current conversation's Chat scope. Other conversation scopes are excluded.
- Updated `ChatRequestFactory.buildKnowledgeContextPrompt()` to describe the global-scope case accurately instead of naming only Workspace and Chat attachments.
- Added a unit-test assertion for the corrected scope wording.
- Commits: `7da6ebdfbedf2191b10c21f64b5616608fa2bc17` and `727b2bd492bae80b80adea8537f71d71f86ab0ff`.
- Static retrieval characteristics verified: FTS is run first; semantic search is optional and bounded to the 1,500 most recently updated eligible chunks before cosine scoring; available lexical and semantic results are fused by reciprocal-rank contributions; the prompt includes source display name, URI and page number where available, marks excerpts untrusted, and caps combined excerpt text at 6,000 characters.
- Document-picker flow calls `takePersistableUriPermission()`. The inspected Knowledge source deletion path does not release a persisted grant. Repository-wide GitHub code search returned no matches for `releasePersistableUriPermission`, but search indexing is not sufficient to prove no other callsite exists. Treat this as a follow-up audit item, not a confirmed permission leak or patch target, until every document-picker/URI consumer is traced.
- FTS query builder implementation was not located through the available repository tree/code-search results in this pass. Existing `FtsMatchQueryTest` documents the intended CJK proximity, ASCII tokenization, OR fallback and quote/surrogate handling, but the implementation itself still needs a direct source-path trace.
- Latest application/test source commits for this continuation: `727b2bd492bae80b80adea8537f71d71f86ab0ff`. No source/test commit triggered a push workflow. No test or build was executed.


## 2026-12-07 continuation — imported-document URI lifecycle and FTS review

**Imported-document lifecycle**
- The Knowledge picker uses ActivityResultContracts.OpenDocument() and attempts takePersistableUriPermission(uri, FLAG_GRANT_READ_URI_PERMISSION) before import. The exception is intentionally swallowed by the current UI code.
- KnowledgeIngestionService.importDocument() copies the selected document to a temporary cache file for extraction, but persists the original content:// URI as the source identifier. Re-indexing later reopens that provider URI.
- If the persistable grant was not successfully taken, or the provider later revokes/moves/deletes the document, re-indexing can fail. The already-published chunks remain searchable because the global revision failure path preserves the prior indexed revision.
- The Knowledge delete path removes the source row and its cascading chunks/FTS rows; it currently does not release a persisted URI grant.
- Android's official API documents releasePersistableUriPermission() as the way to relinquish a grant previously taken with takePersistableUriPermission(), both available since API 19. This is compatible with the project's API 27 floor. Sources: https://developer.android.com/reference/android/content/ContentResolver and https://developer.android.com/training/data-storage/shared/documents-files.
- **Decision:** do not add a permission-release patch yet. The repository-wide callsite inventory is incomplete, and persisted grants are app-level URI capabilities; releasing one without proving no other feature shares the same URI could break another consumer. GitHub code-search returned no matches for the relevant symbols, but that result is not sufficient proof of complete indexing. This remains an audit item, not a confirmed leak or completed fix.

**Exploratory patch disposition**
- A narrow helper to release the persisted read grant was briefly committed, then reverted after the ownership/callsite review showed the required safety evidence was missing.
- Revert commits: 5c2ed28fe759198aa66b5fe8ba2987e05cf0a3d7 and e7e80ea9540029db941b78639d9360f42d52371f.
- The follow-up formatting restoration commit is ad01d2ce753f6bbbd4c56ab423c5d01dca3a7c51. The final KnowledgeVM blob is restored to 43c42e9bd48da87fa6092a26431ea98ab1a80d42; the KnowledgeIngestionService blob is restored to 2b910ff92e3566e01dc55098b8940dfe6948d948.
- The two revert commits and formatting-only commit have zero push-triggered workflow runs. No build, test, emulator, APK or device activity was started.

**FTS/retrieval review**
- The FTS query builder is implemented in app/src/main/java/me/rerere/rikkahub/data/db/fts/MessageFtsManager.kt, alongside the shared message FTS manager. It tokenizes ASCII runs through the SQLite simple_query() function and builds CJK/non-ASCII runs as quoted code-point terms joined by bounded NEAR expressions.
- Knowledge search tries the strict AND query first; only if it returns no rows does it try the broader OR fallback. Both paths bind the generated match expression as a SQL parameter; source scope/status/owner checks remain in the SQL query.
- Existing FtsMatchQueryTest covers CJK proximity, ASCII tokenization, OR fallback, grouped CJK terms, quote escaping, surrogate pairs, and blank input. These are source/test-presence observations; the tests have not been executed in this continuation.
- Mixed-result provenance remains explicit in the prompt: each excerpt includes source display name, URI and page number when available. The prompt marks all excerpts as untrusted and asks the model to cite the source name. Combined excerpt text is capped at 6,000 characters.
- Retrieval remains bounded: up to 1,500 most-recently-updated eligible chunks are considered for semantic scoring. This can omit older semantic-only matches; FTS is still run first and remains the fallback when query embedding is unavailable.

**Live state and limits**
- Official branch: hardening/rootfs-transactional-install.
- The APK workflows .github/workflows/armv7a-ci.yml and .github/workflows/daily-build.yml are configured with workflow_dispatch only. No APK build was triggered by these source-review commits.
- Latest code state before this documentation update: ad01d2ce753f6bbbd4c56ab423c5d01dca3a7c51.
- No Gradle/JVM test, Android instrumentation test, emulator run, APK build, or physical-device test was executed.
- Knowledge reconciliation, global revision, and prompt tests are present but remain NOT EXECUTED in this continuation. Room/Requery migration behavior, FTS5 native runtime, and Android API 27 physical-device behavior remain unverified.

**Next bounded actions**
1. Complete a reliable repository-wide inventory of URI picker/grant consumers before deciding whether persisted grants can safely be released on Knowledge deletion.
2. Continue auditing Knowledge source deletion, source metadata and mixed-scope provenance without changing unrelated lifecycle behavior.
3. Consider the manual instrumentation-only workflow only when the static audit has identified a runtime question that it can answer; it must not rebuild the Release APK. Do not run a Release build for this source-review work.


## 2026-12-07 continuation — Workspace file deletion and Knowledge stale-index recovery

**Verified lifecycle gap**
- The Workspace UI delete action in WorkspaceDetailVM calls KnowledgeLifecycleCoordinator.deleteWorkspaceFile().
- deleteWorkspaceFile() holds the per-workspace mutex, deletes the physical file through WorkspaceRepository.deleteFile(), and only afterward removes matching Knowledge source rows, chunks and FTS rows in a Room transaction.
- If the process stops after the physical delete succeeds but before the Room transaction commits, the old Knowledge index remains.
- KnowledgeRepository.reconcile() removes Workspace Knowledge sources when the owning Workspace row is missing. It does not check whether each indexed workspace:// source path still exists in the Workspace filesystem.
- Both FTS and semantic guarded retrieval validate that the Workspace row exists, but do not verify the indexed source path. Therefore, after the interrupted delete sequence, a stale excerpt can remain eligible for retrieval while the Workspace itself still exists.
- This is a source-level verified interruption window. No evidence establishes that it has occurred on the user's device.

**Why no patch was applied**
- Reversing the order (delete index before physical file) would create the opposite failure mode: a failed filesystem deletion could leave a valid source file with its Knowledge index removed.
- A robust correction needs a recoverable deletion intent/journal or a carefully bounded reconciliation that can verify each Workspace source path without treating an unavailable SSH backend as a missing file.
- Workspace files can also be changed through shell/terminal operations, so the audit must establish whether external filesystem mutations are intended to invalidate Knowledge snapshots or whether explicit source deletion/reindex is the product contract.
- No source changes were made for this finding. Treat it as an open lifecycle/data-retention risk pending design and caller analysis.

**Next bounded actions**
1. Trace Workspace file deletion and mutation paths beyond the UI, including shell/terminal tools and SSH backend behavior.
2. Establish the intended Knowledge contract for deleted/renamed Workspace files and unreachable remote Workspaces.
3. Design a crash-recoverable deletion protocol that preserves the index if physical deletion fails and removes stale retrieval eligibility after a confirmed delete. Add a regression test for process-interruption state before implementing it.
4. Keep current URI permission-release item open until all app consumers of persisted URI grants are inventoried.


**Expanded Workspace mutation-path review**
- WorkspaceFileEditorPage writes a supported file through WorkspaceRepository.writeText(), then directly calls KnowledgeIngestionService.indexWorkspaceFile(). It does not route the indexing step through KnowledgeLifecycleCoordinator.indexWorkspaceFile(), so it bypasses the per-workspace mutex used by deleteWorkspaceFile().
- This creates a concrete race window: an editor indexing operation can export/read a source while a concurrent UI deletion proceeds under the coordinator mutex. The direct ingestion path does not participate in that mutex, and replaceWorkspaceIndexedContent() validates Workspace existence/revision but not physical source-path existence at publication time.
- WorkspaceTools exposes write/edit operations through WorkspaceRepository.writeAbsoluteText() and an arbitrary workspace shell tool. These operations do not update or invalidate Knowledge source rows. The shell can also mutate files outside the UI editor flow.
- WorkspaceDocumentsProvider directly creates, deletes, renames, copies and moves files under WorkspaceManager.filesDir(root), then only sends DocumentsProvider change notifications. It does not call the Knowledge lifecycle coordinator. Delete/rename/move can therefore leave source URIs pointing at old paths; copies/new files are not automatically indexed.
- WorkspaceFileEditorPage does attempt to re-index supported files after a successful save, but the direct call bypasses lifecycle locking. WorkspaceDetailVM.importFile() correctly routes indexing through KnowledgeLifecycleCoordinator.indexWorkspaceFile().
- These findings confirm that the Workspace stale-index concern is broader than a process-death window: there are mutation entry points that do not coordinate with Knowledge. Whether every mutation should invalidate/reindex Knowledge still depends on the intended snapshot contract.
- No patch was applied. A narrow editor callsite change would fix only one lock bypass and would not address shell/SAF mutations or crash recovery; do not present it as a complete lifecycle fix.


## 2026-12-07 continuation — Workspace mutation call-path audit

**Verified mutation/indexing paths**
- Workspace file imports through `WorkspaceDetailVM.importFile()` call `KnowledgeLifecycleCoordinator.indexWorkspaceFile()` for supported file types.
- The explicit “Index for AI” file action in `WorkspaceDetailPage` also calls `WorkspaceDetailVM.indexFile()`, which delegates to `KnowledgeLifecycleCoordinator.indexWorkspaceFile()`.
- Saving a supported file in `WorkspaceFileEditorPage` re-indexes it. Before this continuation, the editor called `KnowledgeIngestionService.indexWorkspaceFile()` directly and bypassed the shared per-workspace mutex.
- Workspace UI deletion calls `KnowledgeLifecycleCoordinator.deleteWorkspaceFile()`, which holds the same per-workspace mutex while deleting the physical file and then deleting matching Knowledge source/chunk/FTS rows.
- The direct editor ingestion call created a concurrency window: if a new source was being indexed while the UI deleted the file, deletion could complete while no source row existed; the in-flight new-source publish could then succeed because the Workspace still existed and the expected previous source was null.

**Correction committed**
- `WorkspaceFileEditorPage` now injects `KnowledgeLifecycleCoordinator` and delegates indexing to `indexWorkspaceFile()`, so editor saves serialize with UI deletion through the same Workspace mutex.
- Commit: `71da2433c9aeb7eb9ab75e6877ae78cbad6c17cd`.
- Re-read the committed editor source and coordinator implementation; verified the editor calls the coordinator and the coordinator acquires `lifecycleLocks.workspaceMutex(workspaceId)` before ingestion.

**External mutation paths and product-contract boundary**
- `WorkspaceTools.createWriteFileTool()` and `createEditFileTool()` call `WorkspaceRepository.writeAbsoluteText()` directly; they do not refresh an existing Knowledge index.
- The `workspace_shell` tool delegates arbitrary commands to `WorkspaceRepository.executeCommand()`; interactive local and SSH terminals also execute arbitrary shell commands. These commands can create, modify, move or delete files without notifying the Knowledge coordinator.
- The file browser's import and editor-save paths auto-index supported extensions; the explicit file action supports manually indexing existing files. This suggests Knowledge is at least partly a user-managed snapshot, but the intended behavior after arbitrary shell/tool mutation is not explicitly defined in the inspected code.
- No automatic indexing/deletion hook was added to arbitrary shell/terminal commands. Such a hook cannot reliably infer which files changed from an arbitrary command without a more explicit mutation contract or filesystem monitoring.
- SSH workspaces have no local file handle (`SshWorkspaceBackend.localFile()` returns null). SFTP `statOrNull()` returns null only for `SSH_FX_NO_SUCH_FILE`; permission, connection and other SFTP failures propagate. This gives a safe basis for a future tri-state existence check: missing vs present vs unavailable. An unreachable SSH backend must never be treated as proof that a file is missing.
- The process-interruption gap in UI deletion remains: physical deletion occurs before Room index cleanup. A future reconciliation can safely remove a source only after confirming the exact file is missing; remote errors must preserve the source. A deletion journal is another option if the system must resume the user's exact delete request after process death.

**Persisted document URI grants**
- Commits `4b17722fbeae7d40c8d59c37d11aa892c2eea5a5` and `2d324893014a41b83e0811f9a671c5258f1ccc36` added `releaseImportedDocumentPermission()` and invoke it after successful Knowledge source deletion.
- The release method checks for a persisted read grant and catches/logs release errors. This is implemented, but a complete inventory of all app consumers sharing the same URI grant is still needed before declaring the lifecycle fully verified.

**Verification and limits**
- Latest code commit for this continuation: `71da2433c9aeb7eb9ab75e6877ae78cbad6c17cd`.
- No Gradle/JVM test, Android instrumentation test, emulator run, APK build, or physical-device test was executed.
- No source changes were made to shell/terminal mutation semantics, SSH backend APIs, Workspace deletion ordering, or Knowledge reconciliation.
- Do not claim that shell/terminal mutations automatically synchronize Knowledge. Their current behavior is not coordinated with the Knowledge index.

**Next decision required before a broader patch**
- Define whether an indexed Workspace source is a retained snapshot that remains available after an external shell/tool deletion, or whether confirmed deletion of its backing file must invalidate the Knowledge source.
- Once that contract is explicit, design the remote-safe reconciliation/deletion protocol and add process-interruption plus unavailable-SSH regression tests before implementation.


## 2026-12-08 continuation — SQLite verifier configuration-cache failure

**Workflow failure evidence**
- Run `47808386984` (commit `8bb3ca8`): `:sqlite-android:verifySqliteSource` failed because the task action tried to resolve `downloadSqlite` as a task property (`Could not get unknown property 'downloadSqlite'`).
- Run `47809038660` (commit `bd9637d`): the same task failed because it accessed `Task.project` at execution time, which Gradle rejects with the configuration cache enabled.
- In both runs, the preceding host-side Python checks, SDK/NDK setup, native ARMv7 compilation, and signing-key validation steps completed successfully. Unit tests did not complete; instrumentation and Release packaging were skipped.
- The failures are independent of the Kotlin Knowledge/citation changes. The failing task is the SQLite source-integrity verifier in `third_party/sqlite-android/build.gradle`.

**Correction committed**
- Commit: `d69d41ec88e53da3d3f67986d63f4a16689b24ca` — `fix(sqlite): make source verification configuration-cache safe`.
- Captured the distribution URL, archive File, source path and expected SHA3-256 as configuration-time values.
- Removed execution-time `Project` access from the verifier helper and synthetic-fixture test task.
- Removed execution-time resolution of the Download task's `dest`; download, verification and extraction now share the same captured archive File.
- Existing SQLite version, official source-file SHA3-256, NDK, ABI, JNI build flags and dependencies were not changed.

**Verification and limits**
- Live branch: `hardening/rootfs-transactional-install`.
- Latest HEAD at this documentation update: `d69d41ec88e53da3d3f67986d63f4a16689b24ca`.
- Changed source file: `third_party/sqlite-android/build.gradle`; blob SHA: `bebf63acbc3a72d1c7c68ad7f4a53b7c527668d2`.
- GitHub reports no push-triggered or workflow-dispatch runs for the fix commit. No test, Gradle task, instrumentation run, emulator, or APK build has been executed after the correction.
- The existing ARMv7 workflow already includes `:sqlite-android:testSqliteIntegrityVerifier` in its unit-test task list. A future manual validation should exercise the existing workflow path; do not trigger a Release APK build solely to test this fix.
- The fix is source-reviewed but remains **NOT EXECUTED** until the existing remote workflow runs successfully.

**Next bounded actions**
1. Run the existing instrumentation-only `workflow_dispatch` path when an authorized GitHub Actions dispatch mechanism is available; it skips Release signing, APK packaging, ELF/signature validation and Release artifact upload.
2. Inspect the complete log and verify `verifySqliteSource`, `testSqliteIntegrityVerifier`, all unit tests, and both Android instrumentation suites complete.
3. Keep the Workspace Knowledge stale-index contract and imported-document URI-grant ownership review open; do not make a broad lifecycle patch without resolving those semantics.


### Follow-up — remove captured Download task reference

- A complete read of the #47809038660 job log exposed a second Configuration Cache problem in addition to execution-time `Task.project` access: the `verifySqliteSource` task state retained a `Download` task reference through the top-level `downloadSqliteTask` provider variable.
- Removed the top-level task-provider variable. The verifier now declares its dependency by task path (`dependsOn "downloadSqlite"`) and uses the configuration-time `sqliteArchiveFile` value for verification. No task instance is dereferenced or captured by the verifier action.
- Commit: `1b65213922405470864184a7cc84e6f8e3ff32b9` — `fix(sqlite): avoid capturing download task in verifier`.
- The earlier correction `d69d41ec88e53da3d3f67986d63f4a16689b24ca` removed `Project` access and task-output dereferencing. This follow-up removes the remaining task-reference capture found in the complete log.
- Latest code HEAD at this checkpoint: `1b65213922405470864184a7cc84e6f8e3ff32b9`. The source change remains **NOT EXECUTED**; no Gradle task or workflow was run. Validate the exact task graph with the existing remote workflow before considering the verifier fixed.


## 2026-12-08 continuation — branch verification and persisted URI grant re-audit

**Repository state**
- Official ARMv7 branch: `hardening/rootfs-transactional-install`.
- Live branch HEAD verified through the GitHub branch endpoint: `5c42aa497bfa2b17684361b81ed758384577920b`.
- HEAD parent / latest source-code fix: `1b65213922405470864184a7cc84e6f8e3ff32b9` (`fix(sqlite): avoid capturing download task in verifier`). HEAD itself is a documentation checkpoint.
- Re-read `AGENTS.md`, `docs/engineering/skill.md`, this handoff, the ARMv7 workflow, and the current SQLite Gradle script.
- Repository-wide recent commit search can resolve to the default branch; use the explicit branch endpoint for authoritative ARMv7 HEAD.

**SQLite verifier and CI**
- Re-fetched complete job logs for runs `47808386984` (#415) and `47809038660` (#416).
- #415 failed because the task action resolved `downloadSqlite` as an unknown task property.
- #416 confirmed two Configuration Cache violations: execution-time `Task.project` access and serialization of a `Download` task reference.
- Current script removes the `downloadSqliteTask` provider variable, declares `dependsOn "downloadSqlite"`, and uses configuration-time values for the archive and expected source metadata. Static inspection confirms the removed provider variable and no `project.` access in the verifier task action.
- These changes remain **NOT EXECUTED**. No run exists for code commit `1b65213922405470864184a7cc84e6f8e3ff32b9`; latest branch runs remain #416 and #415 failures, followed by #414 success on an older source commit.
- Workflow `420376046` is active. `.github/workflows/armv7a-ci.yml` has `workflow_dispatch` only. The available GitHub integration in this session exposes read and rerun operations but no workflow-dispatch operation. Rerunning #416 would test the old failing commit, so it is not a valid substitute.
- Do not run a Release APK solely for this verifier. The intended validation is the existing instrumentation-only dispatch path with `run_knowledge_instrumentation=true`, once an authorized dispatch mechanism is available.

**Persisted Android document URI grant — correction to earlier handoff assumptions**
- Commits `4b17722fbeae7d40c8d59c37d11aa892c2eea5a5` and `2d324893014a41b83e0811f9a671c5258f1ccc36` briefly added a persisted read-grant release helper and called it after Knowledge source deletion.
- Those changes were explicitly reverted by `e7e80ea9540029db941b78639d9360f42d52371f` (`Revert premature persisted URI permission release helper`) and `5c2ed28fe759198aa66b5fe8ba2987e05cf0a3d7` (`Revert premature Knowledge URI permission cleanup call`). The branch history confirms both revert commits are ancestors of the current HEAD.
- Current `KnowledgePage` calls `takePersistableUriPermission(uri, FLAG_GRANT_READ_URI_PERMISSION)` for selected documents. Current `KnowledgeVM.deleteSource()` deletes the Knowledge row and any manual backing file, but does not release the imported document grant. `KnowledgeIngestionService` has no release helper at HEAD.
- Other inspected flows include Assistant import and backup import via `OpenDocument`, and Chat attachment selection via `GetMultipleContents` / `OpenMultipleDocuments`; the inspected handlers read or copy content immediately and do not explicitly persist a grant. This is not yet a complete repository-wide inventory of all persisted-URI consumers.
- Do not restore the reverted release helper yet. First establish whether the same URI grant can be shared by another persisted feature/source and define ownership/reference-count semantics. The current state may retain a stale persisted read grant after a Knowledge source is deleted; impact and safe cleanup remain open.

**Workspace Knowledge lifecycle**
- Existing unresolved contract remains: indexed Workspace sources may be intended snapshots, while UI/SAF/shell/SSH mutation paths do not all coordinate with Knowledge indexing. No broad lifecycle patch was made.
- Keep remote SSH “missing” distinct from “unavailable”; never remove a source based solely on an unreachable backend.

**Session result**
- No application source code, workflow, signing, secrets, package identity, ABI, or dependency configuration changed in this continuation.
- No Gradle task, unit test, instrumentation test, emulator run, APK build, or physical-device test was executed.
- Decision remains **HOLD** pending successful remote execution of the SQLite verifier, unit tests, and the selected instrumentation suites.


## 2026-12-08 continuation — imported SAF URI grant lifecycle

**Verified call path**
- KnowledgePage.documentPicker uses ActivityResultContracts.OpenDocument().
- On every non-null returned URI, it calls takePersistableUriPermission(uri, FLAG_GRANT_READ_URI_PERMISSION) inside runCatching; any grant error is swallowed and import continues.
- The import then runs through KnowledgeVM.importDocument() to KnowledgeIngestionService.importDocument().
- importDocument() reads provider metadata, validates supported file extension, copies content to a temporary cache file (64 MiB limit), hashes it, extracts text, embeds chunks, and publishes the indexed revision.
- If an existing indexed revision has the same hash and current embeddings, it returns the existing row early. Otherwise failures after source metadata construction are recorded with recordGlobalIndexFailure(); this preserves an existing revision or records an initial FAILED row so retry/reindex remains possible.
- KnowledgeVM.deleteSource() deletes the Knowledge source and manual backing file only. It does not release a SAF grant.
- KnowledgeSourceDAO exposes getBySourceUri(sourceUri) and the table unique index is (scope_key, source_uri), so URI uniqueness is not globally enforced across all possible scopes.

**Newly established lifecycle gap**
- The persisted read grant is acquired before validation and indexing.
- Failures before a Knowledge row can be created (for example unsupported extension, metadata/provider read failure, or failure while copying the selected content) leave no source row for the user to delete, but the newly acquired persisted grant may remain.
- Deleting an indexed or FAILED document source also leaves its persisted grant behind.
- The runCatching around takePersistableUriPermission hides grant acquisition failure; this can make the user believe the source was durably imported even though later reindex may no longer be able to reopen it after the transient picker grant expires.
- Existing FAILED rows must retain their grant if retry/reindex is expected. Therefore unconditional release in a catch block would be incorrect.
- The previous attempted release helper was correctly reverted before it could be trusted: safe cleanup must account for pre-existing rows, concurrent imports/reindexes, all scopes, and any other consumers of the same persisted URI.

**Decision**
- No source patch was made. The lifecycle is not yet proven safe enough for a release-blocking change.
- Next implementation design should track whether this import newly acquired the grant, serialize operations for a URI or otherwise protect concurrent users, and release only when no retained Knowledge revision or other feature still owns that grant. On failure, preserve the grant if a source row already exists and needs retry.
- Add tests around: unsupported document after grant acquisition, failed first import, failed refresh of an existing indexed revision, duplicate/concurrent imports of the same URI, deleting the final source, and retaining the grant while another owner still references it. Platform URI grant behavior itself needs Android instrumentation; pure unit tests alone cannot prove ContentResolver semantics.

**CI dispatch availability**
- Rechecked every installed GitHub action tool name: available Actions operations are read/log/artifact and rerun; no workflow-dispatch operation is exposed.
- The connected Browser surface in this session is Chat-mode read-only (list_tabs, get_tab_context); no Work-mode browser-control tool is exposed.
- Therefore CIPHER cannot trigger the required manual-only workflow from the current connected tool surface. Do not rerun #416 because it targets the old failing commit; do not use a Release build as a substitute.
- Latest branch run list remains #416 failure at bd9637d0ab6bdd3df90e13dacde52e619c6cae5b, #415 failure at 8bb3ca8d8f3c41079a702d585e2c6ba44bc5c933, and #414 success at older source commit 4e89d9ce3d263726739ed2c1cdbc0efb2d26d311.

**Status**
- Branch HEAD before this documentation update: 5421a2cacdca75d09da7e5077b474dba2d489a30.
- No application source, build configuration, workflow, signing, secrets, package identity, ABI, or dependency changes.
- No test/build/workflow execution.
- Decision remains **HOLD**.



## 2026-12-08 continuation — Workspace Knowledge mutation-path audit

**Repository verification**
- Official branch endpoint confirms `hardening/rootfs-transactional-install` HEAD is `15506e861ba21b25a4d85df4c6ef85be8d7f2490`.
- HEAD is the documentation checkpoint whose parent is `5421a2cacdca75d09da7e5077b474dba2d489a30`.
- Current recent branch run list still ends at #416 (failure, `bd9637d0ab6bdd3df90e13dacde52e619c6cae5b`), #415 (failure, `8bb3ca8d8f3c41079a702d585e2c6ba44bc5c933`), and #414 (success on older source commit `4e89d9ce3d263726739ed2c1cdbc0efb2d26d311`). No run exists for the SQLite verifier fix commit `1b65213922405470864184a7cc84e6f8e3ff32b9` or later documentation commits.
- Workflow `420376046` remains active. Manual-only dispatch is still the intended instrumentation validation route; no dispatch action is exposed by the connected GitHub tools.

**Workspace mutation paths verified**
- `WorkspaceDetailVM.indexFile()` explicitly indexes a selected file through `KnowledgeLifecycleCoordinator.indexWorkspaceFile()`.
- `WorkspaceDetailVM.importFile()` imports through `WorkspaceRepository.importFile()` and then indexes supported knowledge file types through the coordinator.
- `WorkspaceDetailVM.delete()` calls `KnowledgeLifecycleCoordinator.deleteWorkspaceFile()`, which deletes the backend file and its matching Knowledge path under the per-workspace mutex.
- `KnowledgeLifecycleCoordinatorImpl.deleteWorkspaceFile()` coordinates the file deletion and Knowledge cleanup. `indexWorkspaceFile()` and `reindexSource()` use the same workspace mutex.
- `WorkspaceRepository.writeText()`, `importFile()`, and `deleteFile()` are lower-level backend operations; the repository methods themselves do not update Knowledge. The current UI import/delete paths above add coordinator behavior at the caller.
- `WorkspaceDocumentsProvider` is a separate Android SAF surface over the local workspace `filesDir`. Its `createDocument`, `deleteDocument`, `renameDocument`, `copyDocument`, and `moveDocument` methods mutate files directly and only notify the DocumentsProvider observers. They do not call the Knowledge lifecycle coordinator.
- `openDocument()` returns a writable ParcelFileDescriptor according to the requested mode, so edits performed through an external SAF client can also bypass Knowledge coordination.
- `WorkspaceDetailVM.executeTerminalCommand()` delegates arbitrary shell commands to `WorkspaceRepository.executeCommand()`; shell commands can modify workspace files outside the Knowledge coordinator. Workspace SSH editor only manages SSH connection configuration; remote workspace mutation is also possible through backend/shell tooling.

**What is and is not established**
- Confirmed: the SAF DocumentsProvider mutation routes and shell-command route can change workspace files without updating or deleting the corresponding Knowledge index.
- Confirmed: Workspace Knowledge is explicitly user-indexed/re-indexed from the Workspace UI; the existing unit test `KnowledgeWorkspaceLifecycleTest` covers owner/scope/URI parsing and supported file extensions, not mutation synchronization semantics.
- Not established: whether product semantics promise a live index or intentionally preserve an explicit point-in-time snapshot until the user re-indexes. No automatic content watcher or version contract was established in this audit.
- Therefore, do not add automatic reindex/delete hooks yet. In particular, never delete a source merely because a remote SSH backend is unreachable. A correct design needs a documented snapshot-vs-live contract and must distinguish confirmed deletion from unavailable storage.

**Next bounded work**
1. Inspect UI strings, product docs, and Knowledge source presentation/actions for an explicit snapshot/live-index contract.
2. If no contract exists, propose the smallest product-level rule before changing behavior: either explicitly label Knowledge as a manually refreshed snapshot, or coordinate mutations for all supported write surfaces (including SAF writable descriptors and shell/remote paths, which may require invalidation rather than synchronous reindex).
3. Keep SQLite verifier execution **NOT EXECUTED** and release decision **HOLD** until the existing remote instrumentation/unit validation runs successfully.
4. No app source, workflow, signing, secrets, package identity, ABI, or dependency configuration changed in this audit. No tests, instrumentation, Gradle tasks, emulator, or APK build were run.



## 2026-12-08 continuation — Workspace Knowledge freshness contract review

**UI/product evidence**
- `app/src/main/res/values/strings.xml` describes Knowledge as "Manage indexed documents used for AI knowledge search"; the empty-state copy says a supported document is imported "to index it for AI search".
- `KnowledgePage.kt` exposes a per-source `Re-index` action. Its success/failure messages explicitly describe re-indexing a source, and the failure message asks the user to check whether the original file still exists.
- The Workspace detail UI imports a file and then explicitly calls `KnowledgeLifecycleCoordinator.indexWorkspaceFile()` for supported types. The Knowledge page separately exposes re-indexing for workspace sources.
- No UI copy or product documentation found in the inspected paths promises automatic/live synchronization of Workspace Knowledge with every file mutation.
- `KnowledgeWorkspaceLifecycleTest` tests workspace ownership, URI parsing, and supported file extensions; it does not define freshness or mutation synchronization semantics.

**Engineering interpretation (not a proven formal product specification)**
- The strongest evidence supports treating Workspace Knowledge as an explicitly indexed snapshot that remains searchable until the user re-indexes or deletes that Knowledge source. It is not safe to assume a live index.
- Existing UI supports manual re-index, which gives a recovery path for changed files that still exist.
- A deleted or renamed file can leave an old indexed snapshot that cannot necessarily be refreshed through the original URI. SAF and shell mutation routes do not currently mark such sources stale. This is a known consistency limitation, not proof that the product promises live synchronization.
- Therefore, no automatic reindex/delete behavior should be added to low-level WorkspaceRepository methods or SAF provider callbacks under the current evidence. Such a change would alter semantics and could cause unintended source deletion, expensive re-embedding, or backend-dependent failures.

**Recommended bounded product rule**
1. Define Workspace Knowledge as a user-managed snapshot, not a live filesystem mirror.
2. Keep explicit Re-index as the supported refresh action for an existing file.
3. Do not silently delete Knowledge when a backend is unreachable or a path cannot be resolved.
4. Consider a later UI clarification that indexed content may become outdated after external edits and can be refreshed with Re-index. If adding stale-state indicators, design a reliable invalidation mechanism for SAF writes, rename/move/delete, shell tools, and remote backends first; do not infer freshness from directory listing failures.
5. Preserve the existing distinction between deleting a Knowledge source (does not delete the original file) and deleting a Workspace file (coordinated UI path deletes its corresponding Knowledge path).

**Decision**
- The snapshot interpretation is the best-supported engineering interpretation from current UI and call paths, but remains an inference until product behavior is explicitly documented.
- No application source change is justified by this audit alone. Do not patch automatic invalidation/reindexing without a product decision and tests for all mutation surfaces.
- SQLite verifier fix remains **NOT EXECUTED**; release decision remains **HOLD** pending remote validation.
- No tests, instrumentation, Gradle tasks, emulator, or APK build were run in this review.



## 2026-12-08 continuation — SQLite verifier post-fix review

**Live repository and workflow**
- Official branch: `hardening/rootfs-transactional-install`.
- HEAD at review start: `ce160fd603313b865aa21038da59cdf1b224daf6`.
- Current workflow `.github/workflows/armv7a-ci.yml` declares `workflow_dispatch` only. The optional `run_knowledge_instrumentation` input enables SQLite + Knowledge instrumentation and skips permanent signing and Release APK packaging; the common unit-test step still runs first.
- The connected GitHub tool surface exposes workflow-run reads and reruns, but no workflow-dispatch action. Browser connector remains read-only in this context. Do not use an old run as a substitute for dispatching the current commit.
- Latest run remains #416 (run ID `47809038660`), failed on old commit `bd9637d0ab6bdd3df90e13dacde52e619c6cae5b`. Its job log confirms the old defects: execution-time `Task.project` access at line 109 and a captured `Download` task object in configuration-cache state. The run completed host-side Python checks, native build, and signing setup, but unit tests failed before instrumentation and Release packaging.
- Current HEAD is five commits ahead of SQLite fix `1b65213922405470864184a7cc84e6f8e3ff32b9`, with the compare showing only `docs/engineering/roadmap-handoff.md` changed in those five commits. Thus the SQLite source fix is present and was not subsequently modified.

**Current static review of `third_party/sqlite-android/build.gradle`**
- The current verifier captures URL, archive File, source entry path, and expected SHA3-256 before task execution.
- `verifySqliteSource` uses `dependsOn "downloadSqlite"`; no provider/task instance is dereferenced from another task action.
- `testSqliteIntegrityVerifier` exercises the same production verifier against valid archive, hash mismatch, missing entry, and missing archive fixtures.
- No SQLite version, source checksum, NDK version, ABI filter, JNI flags, dependency, signing, package identity, or workflow trigger change was made by the verifier fixes.
- **Unverified configuration-cache risk:** the verifier helper is currently a top-level Groovy closure referenced from task actions, and it itself references a script-level source-path variable. Gradle's Configuration Cache requirements warn that task actions must not capture script/Project state; the official troubleshooting guide specifically identifies Groovy/Kotlin closures that capture script-level references. The present source shape may therefore produce a further serialization problem even after the two previously observed defects are removed. This is a static risk, not a reproduced failure. Do not label it a confirmed blocker without a new report.
- A possible robust design is a static, self-contained verifier helper (or a dedicated task type) with explicit File/String arguments, while each task captures only immutable values in its task configuration block. Do not implement this speculatively before deciding how to validate it; the existing CI execution path is currently unavailable from the connected tool surface.

**Decision**
- SQLite verifier remains **NOT EXECUTED** on the current fixed source.
- Unit tests, Android instrumentation, and Release packaging remain **NOT VERIFIED** for the current HEAD.
- Overall Release decision remains **HOLD**.
- No application source, Gradle build logic, workflow, signing, or secrets were changed in this review.
- No CI run was started, no APK was built, and no local device/Termux work was requested.
- Next action: restore a supported, explicit workflow-dispatch path for the current branch/commit, or have CHIEF 😎 initiate the manual `workflow_dispatch` with `run_knowledge_instrumentation=true`; then inspect the full new run log before making any further build-logic patch. If the new run reports script-object capture, replace the helper closure with a static helper/dedicated task implementation and add the regression check before another execution.


## 2026-12-08 continuation — ARMv7a compatibility workflow #417 / OpenAI SSE parser failure

**Workflow evidence**
- Manual workflow #417: run ID `47969042408`, URL https://github.com/mafadzanharitz-max/rikkahub/actions/runs/47969042408.
- Branch: `hardening/rootfs-transactional-install`; tested HEAD: `025c5ef054494be81200dae0fed594dc16322fb9`.
- Job `build-armv7a` failed at step `Run unit tests (Debug variants)`; 333/335 tests in module `ai` passed. All prior host-side validation, native ARMv7 build, and SQLite integrity steps passed.
- `downloadSqlite`, `verifySqliteSource`, `installSqlite`, and `testSqliteIntegrityVerifier` completed successfully. The previous Configuration Cache failures were not reproduced in this run.
- Knowledge/SQLite Android instrumentation and Release APK packaging were skipped because the unit-test step failed. No APK artifact was produced.
- Diagnostic artifact: `armv7a-unit-test-diagnostics`, artifact ID `16126994093`, SHA-256 `f78777438a35e51ab8f6ff3a7d4399cb8ebc191db21f21811c76c60d5a7d6ebd`, expires 2026-12-15T02:16:17Z.

**Exact failure and root cause**
- Both failures are in `ChatCompletionsStreamDecoderNullTest`:
  - `explicit null fields from compatible relays do not break decoding`
  - `unsupported and malformed annotations are ignored while valid citations retain offsets`
- XML stack traces identify `ChatCompletionsStreamDecoder.accept()` at the JSON parsing line. The exception says `Expected end of the object '}', but had 'EOF' instead`, with input `{`.
- The decoder split `SseEvent.data` by every newline and attempted to parse each line separately. The tests supplied pretty-printed JSON event payloads, so the first fragment was only `{`.
- This is inconsistent with the repository SSE reader: `ServerSentEventReader` appends newline characters between multiple `data:` fields and sends the complete joined string in one `SseEvent`. Newlines inside a JSON event payload are valid JSON whitespace and must not be treated as separate JSON documents.
- The earlier hypothesis that explicit null fields or malformed citation shapes caused these failures was incorrect; the XML pinpoints the failure before field decoding.

**Patch applied**
- Commit `f70a27f7e5048dc6c2dc9020511003737ac3ea78`: `ChatCompletionsStreamDecoder.accept()` now parses the complete trimmed `event.data` once, returns an empty result for blank or non-object payloads (including standalone `null`), and preserves the existing `[DONE]` handling.
- Follow-up formatting commit `3fe43ad4201999a3c5fa3b18c4c7cf381e150241` normalizes the `buildList` block indentation.
- The existing two regression tests already contain pretty-printed multi-line payloads and a standalone `null` event, so they directly cover the behavior fixed. No test source was changed.
- Static diff review confirms the patch is confined to the OpenAI Chat Completions stream decoder. No package identity, signing, ABI, dependency, SQLite version/checksum, or workflow configuration was changed.

**Validation state and next action**
- The patch has **NOT BEEN EXECUTED** in unit tests or CI yet. Passing the pre-patch SQLite checks does not validate this parser fix.
- Official branch HEAD after the two commits: `3fe43ad4201999a3c5fa3b18c4c7cf381e150241`.
- APK workflow remains manual-only. The connected GitHub tool surface has no workflow-dispatch operation; do not rerun #417 because it tests the pre-fix commit. A new manual dispatch on the current HEAD with `run_knowledge_instrumentation=true` is required to validate unit tests and the intended instrumentation suite. This consumes Actions minutes; it skips Release APK packaging/signing.
- Release decision remains **HOLD** until the new run passes the unit tests and the selected Android instrumentation checks. No APK has been built in this continuation.

## 2026-12-08 continuation — ARMv7a compatibility workflow #418 / SQLite instrumentation diagnostic gap

**Workflow evidence**
- Manual workflow #418: run ID `47975063989`, URL https://github.com/mafadzanharitz-max/rikkahub/actions/runs/47975063989.
- Branch: `hardening/rootfs-transactional-install`; tested commit: `b877198a6b060dd6ef3aed46abbb93e4537f9af4`.
- All host-side checks, native ARMv7 build, SQLite source/integrity checks, and the full JVM unit-test step passed.
- API 30 x86_64 emulator booted and reported ABI list `x86_64,x86,arm64-v8a,armeabi-v7a,armeabi`.
- Instrumentation APK compilation/packaging completed. The task `:sqlite-android:connectedDebugAndroidTest` then failed; the subsequent app Knowledge instrumentation and Release APK packaging were skipped.
- Job ID: `147170333612`. Artifact `armv7a-unit-test-diagnostics`, ID `16129478752`, SHA-256 `973de4b5b17c30f5890a1cc74da79d3814fe55c99bf56e29c224e0454794cfc1`, expires 2026-12-15T03:04:59Z.
- The artifact upload path included JVM test reports/results but omitted Android instrumentation reports and emulator logcat. The job log therefore reports only “There were failing tests” and does not expose the failed assertion or exception. The early ADB offline message was transient; emulator boot completed and the test task was reached.

**Source-level inspection**
- The failing instrumentation class is `third_party/sqlite-android/src/androidTest/java/io/requery/android/database/sqlite/SQLiteExtensionSecurityTest.java`.
- Its single test `customExtensionLoadsWithoutExposingSqlLoadExtension()`:
  1. expects `libsimple.so` in the instrumentation APK's `nativeLibraryDir`;
  2. opens a database with `SQLiteCustomExtension`;
  3. creates/inserts/queries an FTS5 table using tokenizer `simple`;
  4. expects SQL `load_extension()` to remain unavailable; and
  5. verifies the extension still works afterward.
- The Android test source set explicitly packages `$rootDir/app/src/main/jniLibs`. The pinned native build overlay creates `app/src/main/jniLibs/armeabi-v7a/libsimple.so` from the checksum-locked `simple` source. The emulator ABI list alone does not prove that the library was extracted/loaded successfully through the emulator's ARM compatibility layer.
- The native loader currently enables `SQLITE_DBCONFIG_ENABLE_LOAD_EXTENSION`, calls `sqlite3_load_extension()`, and disables the setting again. This code path is relevant to the assertion, but no exact failing assertion has been obtained. Do not patch native loader or test semantics speculatively.

**Diagnostic workflow change**
- Commit `4ac7748589dc9d06595b9189bf9f0f7930a82c39`: `ci: capture Android instrumentation failure diagnostics`.
- Only `.github/workflows/armv7a-ci.yml` changed.
- On SQLite instrumentation failure, the emulator script now captures filtered logcat before emulator shutdown and prints available instrumentation report paths.
- Artifact upload now includes Android instrumentation reports/results for both SQLite and app tests, plus the captured SQLite diagnostics directory.
- Workflow trigger remains `workflow_dispatch` only. No APK build is triggered by this commit.
- The workflow change has been committed and its live file content/diff inspected. It has **not yet been executed**; YAML/action runtime validity and diagnostic collection remain unverified until a new manual run.

**Decision and next action**
- SQLite instrumentation root cause remains **UNKNOWN**; Release remains **HOLD**.
- Do not rerun #418; it tested the prior workflow and omitted the needed diagnostics.
- Next validation requires a new manual dispatch on the latest official branch HEAD with `run_knowledge_instrumentation=true`. Inspect the resulting instrumentation XML and filtered logcat before changing application/native code.
- No app source, native source, ABI, dependency, signing, secrets, or package identity changed in this investigation. No APK was produced by #418.



## 2026-12-08 continuation — workflow #419 failure / emulator script parser correction

**Workflow evidence**
- Manual workflow #419: run ID `47983652448`, URL https://github.com/mafadzanharitz-max/rikkahub/actions/runs/47983652448.
- Branch: `hardening/rootfs-transactional-install`; tested commit: `c633c57cb5b13fcb9c129f497d1cfa6677de4707`.
- Host checks, native ARMv7 build, SQLite source/integrity checks, and the full JVM unit-test step all passed.
- Emulator startup completed successfully; the action reported `Emulator booted.`
- The instrumentation step failed before running any Android instrumentation test. Release packaging/signing were skipped because this was the instrumentation mode.
- Diagnostic artifact uploaded: `armv7a-unit-test-diagnostics`, ID `16134147043`, SHA-256 `90617d237573ebfcd3af230010b60703efb158e49d22825effbd30889c44bef2`, expires 2026-12-15T04:07:19Z.

**Confirmed root cause**
- Job log fails at `while [ "$attempt" -lt 60 ]; do` with `/usr/bin/sh: Syntax error: end of file unexpected (expecting "done")`.
- The pinned action is `ReactiveCircus/android-emulator-runner@a421e43855164a8197daf9d8d40fe71c6996bb0d`.
- Its pinned `src/script-parser.ts` calls `trim().split(/\\r\\n|\\n|\\r/)`, then its main implementation invokes `sh -c` separately for every resulting line. Multi-line shell control structures therefore cannot span lines in the action's `script:` input.
- The emulator action itself already waits for `sys.boot_completed` before executing the custom script; the additional multi-line boot polling loop was redundant and incompatible with the action's line parser.
- This is a CI workflow-script defect introduced in the diagnostics patch, not evidence of a SQLite/native-extension failure. SQLite instrumentation was never reached, so the original #418 SQLite failure remains undiagnosed.

**Correction applied**
- Commit `c573a8d6bbf6a0d1eb9b5d5ea1f3c54684550922`: `ci: fix emulator diagnostics script execution`.
- Changed only `.github/workflows/armv7a-ci.yml`.
- Removed the redundant custom boot loop and retained the emulator action's built-in boot wait.
- Kept ABI verification as one shell command.
- Combined SQLite test status capture, failure logcat/report collection, and conditional exit into one shell line so the action executes the compound statement in a single `sh -c` invocation.
- Preserved the follow-on app Knowledge instrumentation command and artifact upload paths.
- Workflow trigger remains manual-only; no APK was built by #419 or by this correction.

**Validation and next action**
- Commit diff and live workflow content were inspected. The workflow correction has **NOT YET BEEN EXECUTED**; shell/action runtime behavior and diagnostic capture remain unverified.
- No application source, native source, ABI, dependency, signing, secrets, package identity, or APK workflow policy changed.
- Next action: CHIEF 😎 manually dispatch the latest official branch HEAD at dispatch time with `run_knowledge_instrumentation=true`; the workflow correction is committed as `c573a8d6bbf6a0d1eb9b5d5ea1f3c54684550922`. Then inspect whether the SQLite test actually runs; if it fails, read the newly uploaded instrumentation XML and filtered logcat before making any SQLite/native patch.
- Release decision remains **HOLD** until the selected instrumentation checks pass. Build #414 remains the latest user-confirmed device baseline.


## 2026-12-08 continuation — J7 Prime single-target CI and ABI lock

**Repository state**
- Official branch: `hardening/rootfs-transactional-install`.
- HEAD at the start of this continuation: `098d6e712fe189aa5b7a7465fbb328e9ff202022`.
- Repository API reports `fork=false`, `network_count=0`, and `forks_count=0`.
- The workflow was changed to manual-only Release and the Android emulator/instrumentation execution path was removed in commit `098d6e712fe189aa5b7a7465fbb328e9ff202022`.

**ABI findings and changes**
- Before the change, `app/build.gradle.kts` declared `arm64-v8a` and `x86_64` in `defaultConfig.ndk.abiFilters` and the ABI split include list.
- Commit `73fcb06d29b6bc1205b19487b0c3859d41326cff` restricts the app ABI filter to `armeabi-v7a` and removes the multi-ABI split block.
- Commit `a0fb32b00ee63051c2b9251258a3dc4b0211ed6c` applies the same ABI filter in `AndroidLibraryConventionPlugin`, covering convention-based Android library modules including CMake-backed `:terminal` and `:workspace`.
- The SQLite Android module already declares `abiFilters "armeabi-v7a"`; its `Application.mk` already declares `APP_ABI := armeabi-v7a`.
- Commit `7b7144f6bc4e4113ed9e287bca66d19bb81ba9a0` removes an obsolete commented-out `arm64-v8a`/`x86_64` ABI example from `ai/build.gradle.kts`.
- The pinned ARMv7 overlay remains in place. Its app/library scripts clear and reapply `armeabi-v7a`; no overlay or native dependency was removed.
- Official Android documentation confirms `defaultConfig.ndk.abiFilters` controls which ABIs Gradle builds and packages. Source: https://developer.android.com/studio/projects/gradle-external-native-builds.

**Validation state**
- Static review confirms the app Gradle config, shared Android library convention, and SQLite ndk-build configuration now specify ARMv7 only.
- The CMake modules `:terminal` and `:workspace` inherit the library convention plugin; no separate ABI override was needed in their module build files.
- The emulator execution path is absent from the current workflow. JVM unit tests and compile-only Android test source compilation remain; no Android runtime instrumentation is run by CI.
- No Gradle build, JVM tests, native compilation, APK packaging, emulator, or device test was run after these changes.
- No APK was produced. Build #414 remains the latest confirmed physical J7 Prime baseline; release status remains **HOLD** until a Release workflow on the new HEAD passes and any required J7-only runtime validation is completed.
- Application ID, minSdk, signing configuration, secrets, NDK pin, native source, and dependency versions were not changed.

**Next action**
- Perform a final focused static audit of all remaining active ABI declarations and packaging inputs, then inspect the complete diff. Do not start CI solely for this static configuration checkpoint. A Release workflow run is needed only when the next release validation is explicitly approved.


## 2026-12-08 continuation — final static audit of native packaging inputs

**Repository and workflow state**
- Official branch HEAD verified: `b425ec04af14fb434f1f43d4037da30cf441c956`.
- Latest listed Actions run remains #420 (run ID `47985813853`), failed on older commit `a7ba3c6fee79b715fe3bbb5375ddc099ec9bfed1`; no run is associated with the current HEAD.
- The current workflow is manual-only (`workflow_dispatch`) and builds the GitHub Release APK. It does not invoke an emulator or Android runtime instrumentation.
- No build, tests, native compilation, APK packaging, or device test was run in this audit.

**Native input findings**
- The repository still tracks non-target native assets:
  - `app/src/main/jniLibs/arm64-v8a/libsimple.so`
  - `app/src/main/jniLibs/x86_64/libsimple.so`
  - `workspace/src/main/jniLibs/arm64-v8a/libproot_exec.so`
  - `workspace/src/main/jniLibs/arm64-v8a/libproot_loader.so`
  - `workspace/src/main/jniLibs/x86_64/libproot_exec.so`
  - `workspace/src/main/jniLibs/x86_64/libproot_loader.so`
- These are source-tree leftovers, not proof of inclusion in the product APK. The app Gradle configuration and shared Android-library convention select only `armeabi-v7a`; the pinned overlay's app/library Gradle scripts also clear and set only `armeabi-v7a`.
- The native build script compiles `libproot_exec.so`, `libproot_loader.so`, and `libsimple.so` for `armeabi-v7a` and writes them into the corresponding ARMv7 `jniLibs` directories. SQLite separately pins `APP_ABI := armeabi-v7a`.
- Android library modules including CMake-backed `:terminal` and `:workspace` inherit the shared convention plugin. External AAR native payloads were not individually resolved/inspected in this static audit; final APK inspection remains authoritative for them.

**Packaging gate review**
- `scripts/ci/verify-armv7-elf.py` inspects every APK entry ending in `.so` and requires the exact canonical path shape `lib/armeabi-v7a/<name>`; it rejects any other ABI path, nested/noncanonical path, duplicate path, or missing required native library.
- It checks ELF32, little-endian, EM_ARM, `Tag_CPU_arch=10`, expected ELF type (`ET_DYN`, except the intentionally executable `libproot_loader.so`), and required exported SQLite symbols.
- `scripts/ci/test_verify_armv7_elf.py` contains regression cases for wrong ABI paths, nested and noncanonical paths, duplicates, missing libraries, wrong machine/architecture, and ELF type/symbol validation. These tests were inspected but not executed in this audit.
- The later workflow ZIP audit repeats an ABI-path and required-library check; it is less strict by itself, but it runs after the strict ELF validator, so the combined gate is appropriately fail-closed for packaged native libraries.

**Decision**
- No source or workflow patch is justified by the current evidence. Removing tracked non-target binaries is deferred: the existing filters prevent their selection for this target, while the strict APK gate will reject any accidental non-ARMv7 packaging. Avoid an unnecessary binary deletion.
- Static audit is complete for active app/library ABI filters, native overlay generation, tracked JNI inputs, SQLite ABI, and APK native-library validation.
- Remaining unknowns: resolved external AAR contents before packaging, actual generated ARMv7 ELF outputs on current HEAD, and actual Release APK contents. These require the approved remote Release workflow; no claim is made that they have been validated.
- Release remains **HOLD**. Build #414 remains the latest confirmed J7 Prime device baseline.
- Next step: when release validation is authorized, manually dispatch the current branch's Release workflow, then inspect the run, APK native inventory/ELF report, package ID, signing certificate, and artifact checksum before deciding whether a J7 Prime install is warranted.


## 2026-12-08 — Maven Central HTTP 429 resilience checkpoint

**Verified branch:** `hardening/rootfs-transactional-install`  
**Starting HEAD:** `b71422f00727cc7328c3438e0070e4d9c1a850ee`  
**Implementation commit:** `2e676e2c50b2f53bf74e061ce0500430b0baf4bb`

### Failure evidence — Run #421

- Workflow run: [#421](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/47993844279), run ID `47993844279`.
- Source commit: `b71422f00727cc7328c3438e0070e4d9c1a850ee`.
- The Python/host checks, ARMv7 native build, and preceding unit-test step completed; the Release APK task failed during Android lint tool dependency resolution.
- Maven Central returned HTTP 429 for `org.apache.groovy:groovy:4.0.29`, `org.jetbrains.kotlin:kotlin-reflect:2.2.10`, and `org.apache.httpcomponents:httpclient:4.5.6`.
- The Gradle setup action cache was enabled. Logs report 9 cache entries restored (about 1,031 MB) and 7 saved (about 938 MB). The cache was not disabled; the missing Release lint dependencies still required remote resolution.
- No APK or Release artifact was produced. This is an external dependency-resolution failure, not evidence of an ARMv7 source or ELF regression.

### Research and decision

- Sonatype's current 429 guidance says blocks are temporary and recommends reducing unnecessary Maven Central traffic through caching/repository managers; it explicitly warns that simply retrying harder can worsen overconsumption.
- Google Cloud documentation describes a Cloud Storage mirror of Maven Central and provides a Gradle repository example. The mirror is periodically synchronized and is not an officially supported Google product; it has no SLA.
- Gradle repository order and fallback behavior were reviewed. The implementation routes Maven Central URLs to the mirror first and retains canonical Maven Central as the last fallback for artifacts not yet present in the periodic mirror.
- The init script is used instead of changing application dependencies, plugin versions, package identity, ABI, signing, or secrets.

### Changes committed

- Added `.github/gradle/maven_central_mirror.gradle`.
  - Applies before settings evaluation for root and included builds.
  - Covers settings buildscript, plugin management, dependency resolution management, project buildscript, and project repositories.
  - Rewrites `repo.maven.apache.org` / `repo1.maven.org` Maven Central endpoints to the documented Google Cloud mirror.
  - Adds canonical Maven Central as a final fallback and preserves the other repository ordering.
- Updated `.github/workflows/armv7a-ci.yml` to install the init script into `GRADLE_USER_HOME/init.d` after Gradle cache setup and before the first Gradle invocation.
- The workflow remains manual-only (`workflow_dispatch`); no APK build was triggered by this commit.
- Implementation commit: `2e676e2c50b2f53bf74e061ce0500430b0baf4bb`.
- The branch head was verified to match this commit after the update.
- No Gradle build, JVM test, Release APK build, signing validation, or device test has run after this patch. The mirror routing is therefore implemented but not yet CI-verified.

### Risks and next verification

- The mirror is a periodically synchronized third-party distribution endpoint with no SLA. Canonical Maven Central remains available as fallback; the mirror is not treated as a new dependency publisher.
- If the mirror returns 404 before module metadata is found, Gradle can continue to the canonical fallback. Gradle repository stickiness means an artifact already resolved from the mirror is not silently re-sourced from another repository if a later artifact lookup fails; inspect partial mirror state and full resolution logs before changing repository order.
- Next step: validate the new init script through the existing manual Release workflow, then inspect its logs for mirror routing and verify the Release APK's ARMv7 ELF inventory and permanent signing certificate. Do not claim the fix is validated until that run completes.


## 2026-12-08 continuation — upstream fixes and OCR privacy mitigation

**Repository state**
- Official branch: `hardening/rootfs-transactional-install`.
- Starting HEAD: `ccd257fc166f7a65c2d3c86c5d11b0d86e5384b9` (Build #422).
- Implementation commit: `f53e9d5572bf495c9a85e1e479fd0282c865ad2e`.
- Follow-up cleanup commit: `9f75bfbc3c777b5fb65744bb0cc9f17115037955`.
- Source-code cleanup commit before the handoff update: `9f75bfbc3c777b5fb65744bb0cc9f17115037955`.

**Changes**
- Added `SurrogateUtils.kt` to replace unpaired UTF-16 surrogate code units before persisting JSON text in SQLite.
- Applied normalization to message-node JSON, chat-suggestion JSON, conversation-config JSON, FTS message text, and favorite metadata JSON.
- Added a conservative legacy node decoder: normal decode first; then attempt repair only when exactly one possible quote/backslash surrogate-merge candidate exists. Ambiguous/unrecoverable nodes are skipped in memory only; the stored database row is not deleted or rewritten.
- Google model discovery now skips entries with missing/invalid generation methods or missing/blank model IDs; display name falls back to model ID.
- Volume-key listener now reads current display settings and inner padding using `rememberUpdatedState`.
- Removed raw OCR result and local image URI from Logcat. Removed raw FTS search keyword logging.
- Kept the stricter ARMv7 request-body redaction unchanged.
- Added JVM regression tests: `SurrogateUtilsTest` and `GoogleModelListingTest`.
- No package ID, minSdk, ABI filters, native dependencies, signing, secrets, or workflow trigger was changed.

**Review notes / remaining risks**
- The legacy SQLite repair is intentionally conservative because valid emoji such as U+1F45C can share low-surrogate values with a swallowed backslash. If multiple candidates are present, the decoder does not guess; that node may remain unavailable until a future dedicated recovery method is designed.
- OCR cache still stores extracted text in the app-private cache directory as plaintext for up to three days. The raw Logcat exposure is removed, but at-rest cache encryption/retention is a separate privacy decision and has not been changed.
- This workflow does not run Android instrumentation for the app database. JVM tests exercise the sanitizer and simulated conversion only; they do not prove Android SQLite's actual runtime behavior.
- New tests and source changes have **NOT BEEN EXECUTED**. No Release APK, emulator, or physical device test has been run.
- Build #422 remains the last successful CI run. Build #414 remains the last user-confirmed physical J7 Prime runtime baseline.

**Next verification**
- Re-fetch and inspect the complete diff at current HEAD, then run the existing manual CI once when authorized to execute a meaningful verification. Review the JVM test reports and any compile failures before considering a Release APK.
- Do not claim SQLite Android runtime recovery is validated until an actual Android SQLite test is executed in a suitable remote environment.


## 2026-12-08 continuation — Build #423 and removal of unsafe SQLite surrogate repair

**Workflow evidence**
- Build #423: run ID `48001986269`, tested commit `b5b270584b54b0fc4300914ba1f8852ae59fd8db`.
- The host/native prechecks completed; the JVM test task failed with 694 tests completed, 1 failed, and 1 skipped.
- The failing test was `SurrogateUtilsTest > ambiguousEmojiCandidatesAreNotModified` at line 55. Release packaging and APK validation were skipped.

**Root cause and design review**
- The fixture contained 👜, whose valid UTF-16 low surrogate has low 10 bits equal to the backslash marker, plus 😢, which does not create a second marker candidate. The test therefore exercised the single-candidate path rather than the ambiguous path.
- More importantly, the heuristic cannot distinguish a valid Unicode supplementary character from a malformed surrogate pair reconstructed by SQLite using only the resulting UTF-16 code units. A single valid emoji can be misidentified and modified.
- The failure exposed an unsafe recovery assumption, not just a bad test fixture.

**Correction**
- Removed `splitSqliteMergedSurrogates()` and its automatic invocation from the conversation node decoder.
- Kept `replaceLoneSurrogates()` for new writes; it replaces only unpaired UTF-16 surrogate code units and preserves valid pairs.
- Malformed legacy message-node JSON is now skipped in memory after normal decoding fails. The stored database row is not deleted, rewritten, or heuristically modified.
- Replaced the heuristic-recovery tests with a regression test that verifies 👜 remains unchanged even though its low-surrogate bits resemble the former backslash marker.
- No package ID, minSdk, ABI, native dependencies, signing, secrets, or workflow trigger was changed.

**Validation status**
- This correction has not yet been run through CI. No new tests or APK build are claimed as passing.
- The change deliberately favors data integrity over speculative automatic recovery: a legacy malformed node may remain unavailable until a deterministic recovery method is established.
- Android SQLite runtime behavior remains unverified by this JVM-only test suite.
- Build #422 remains the last successful Release CI run; Build #414 remains the last user-confirmed physical J7 Prime runtime baseline.

**Next action**
- Review the resulting commit diff, then perform one meaningful manual workflow validation when available. If JVM tests pass, inspect the remaining Release, ARMv7 ELF, and signing gates. Do not repeat a workflow without a new diagnostic reason.

## 2026-12-08 continuation — Build #424 successful verification

**Repository and workflow evidence**
- Official branch: `hardening/rootfs-transactional-install`.
- Branch HEAD verified: `7139ba59a1f9ed1a726abcee4a9b5912ffafd2eb`.
- Corrective commit: `7139ba59a1f9ed1a726abcee4a9b5912ffafd2eb` — `fix: remove unsafe SQLite surrogate recovery heuristic`.
- Build #424: [workflow run](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/48004241859), run ID `48004241859`, completed successfully on 2026-12-08.
- Job `build-armv7a`, job ID `147266501037`, conclusion `success`.
- All host prechecks, ARMv7 native build, JVM unit-test task, Release APK packaging, ELF validation, permanent signing-certificate validation, artifact upload, and cleanup steps completed successfully.
- The JVM Gradle test task reported `BUILD SUCCESSFUL in 2m 24s`. The earlier #423 failure in `SurrogateUtilsTest` therefore no longer blocks this workflow; no claim is made about Android SQLite runtime behavior.

**Release APK and validation**
- APK path in CI: `app/build/outputs/apk/github/release/app-github-release.apk`.
- Reported APK size: 15.45 MiB.
- Strict APK validator accepted 13 native libraries: ELF32, little-endian, `EM_ARM`, `Tag_CPU_arch=10` (ARMv7); `libproot_loader.so` is intentionally `ET_EXEC`, other checked libraries `ET_DYN`.
- APK Signature Scheme v2 verification passed.
- Permanent signer certificate SHA-256 matched: `e03d78eb2eaffe01a278f6d755698065bea6030d7f7ca937ec556345de1b3987`.
- Release artifact: [RikkaHub-3.3.0-ARMv7a-release](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/48004241859/artifacts/16143745218), artifact ID `16143745218`, 15,304,412 bytes.
- Uploaded ZIP artifact SHA-256: `bfaf29e36d204557c5afc23851e01a33ffde039e2e1c213da9a560940a98bfd8`.
- Artifact expiration reported by GitHub: 2026-12-11T06:50:41Z.
- Unit-test diagnostics artifact: `armv7a-unit-test-diagnostics`, ID `16142846241`, SHA-256 `f6fcdcdef125fec3dd128077216d27a7d0cafd5a8ea080e3cc0e743fb67dbdae`.

**Scope and remaining risks**
- The #423 root-cause correction is now CI-verified, including JVM unit tests and a full ARMv7 Release package.
- This is not proof of actual SQLite behavior on Android runtime; no Android instrumentation or emulator is run under the single-device policy.
- Physical install/upgrade, startup, conversation-history integrity, and data retention on Samsung Galaxy J7 Prime remain unconfirmed for #424. Last user-confirmed physical baseline remains #414.
- CI verifies the configured package/signing gates; the workflow did not report a package-ID regression. No independent physical install-over test was performed.
- Non-blocking Gradle cache save messages indicated a cache key reservation conflict because another job may be creating that cache; the workflow still completed successfully and artifact upload succeeded. Do not rerun solely for this cache message.
- No application source, package identity, minSdk, ABI target, native dependency set, signing material, secrets, or workflow trigger was changed by this verification checkpoint.

**Next action**
- Preserve #424 as the latest successful CI Release candidate. Before any new build, perform a focused static review of the current handoff and the SQLite malformed-legacy-node handling/data-loss implications. Physical runtime validation, if CHIEF approves it, must be limited to the actual J7 Prime using a safe install procedure; never request heavy work on the phone or Termux.


## 2026-12-08 continuation — Preserve unreadable SQLite message nodes during conversation updates

**Repository and implementation**
- Official branch: `hardening/rootfs-transactional-install`.
- Starting HEAD: `fe610a6608aa9ed1a80f2efa0baed69a8a3a6cec`.
- Implementation commit: `c17980357173328ec2368cf17cb5cd53e855912a` — `fix: preserve unreadable conversation nodes on update`.
- `ConversationRepository.updateConversation()` now reads existing message-node rows in pages inside the same Room transaction before deleting/replacing them.
- Rows that still fail normal `UIMessage` JSON decoding are retained as original `MessageNodeEntity` values. Their raw `messages`, ID, and `selectIndex` are kept; only `nodeIndex` is reassigned after the readable nodes.
- If any page cannot be read, the exception aborts the transaction before deletion. This is intentionally fail-closed.
- Readable nodes are persisted from the latest in-memory conversation. Unreadable rows are appended after them because their original relative position cannot be reconstructed safely from the current in-memory model.
- Duplicate IDs between readable and preserved rows, or mismatched conversation IDs, are rejected rather than allowing Room's REPLACE policy to overwrite a row.
- Because preserved raw rows remain in `message_node`, the existing `hasFileReference()` SQL scan can continue to see attachment URLs contained in those rows.

**Regression tests added**
- `UnreadableMessageNodePreservationTest` covers raw JSON preservation, deterministic reindexing, preserving unreadable rows when no readable nodes remain, and rejecting ID collisions.
- These tests have been added but have **not yet been executed**. No test pass is claimed.
- The test exercises the pure entity-merging rule; it does not replace a Room/Android SQLite integration test.

**Risks and limits**
- This change protects unreadable rows from ordinary `updateConversation()` replacement. Explicit conversation deletion still removes its rows through the existing foreign-key cascade, as intended.
- An unreadable node remains unavailable in the UI and is placed at the end of persisted node order. No deterministic reconstruction of its message JSON is attempted.
- If reading an existing row fails (including an oversized/corrupt SQLite blob), the update now fails and rolls back rather than deleting data. This favors integrity over write availability.
- Attachment preservation follows from the retained raw rows and existing substring query; it has not yet been verified against a real Android SQLite database.
- No package ID, minSdk, ABI target, native dependency, signing material, secret, or workflow trigger was changed.

**Validation status**
- Static repository review and GitHub commit/branch verification completed.
- JVM tests: added, not run.
- Android Room/SQLite runtime: not verified.
- Release APK / CI: not run; this source change has no workflow evidence yet.
- Physical J7 Prime validation: not run.

**Next action**
- Run the focused JVM regression test and relevant full JVM test suite in the existing manual CI only when a meaningful verification run is authorized/needed. Inspect any failure logs before rerunning. Separately assess whether a lightweight Room database test can be run in the remote CI environment without emulator/instrumentation.


## 2026-12-08 continuation — Audit message deletion, branching, favorites, attachments, and FTS

**Verified call paths**
- `ChatService.conversationStore.write()` persists normal session changes through `ConversationRepository.updateConversation()`. When node lists change, it computes removed IDs only from the loaded in-memory model and then requests favorite cleanup for those IDs.
- `Conversation.deleteMessage()` and `Conversation.selectBranch()` operate only on nodes present in the in-memory `Conversation`. An unreadable persisted node is absent from that model; ordinary message deletion or branch selection therefore cannot directly target that row.
- Explicit `deleteConversation()` intentionally removes node favorites and deletes the conversation; the `message_node` foreign key cascades its rows. This remains an explicit destructive user action, not an ordinary update.
- `Conversation.fork()` copies only loaded nodes up to the selected message. An unreadable source node is omitted from the fork's history, but the source database row is not changed by forking.
- Node favorites are stored separately using stable conversation/node IDs. Preserving the unreadable node's original ID keeps its favorite reference in the database; it remains unavailable in the loaded UI until the node can be decoded.
- Attachment cleanup candidates are derived from `Conversation.files`, which traverses loaded in-memory nodes. Since an unreadable node is absent from that list, its hidden attachment URL does not become a deletion candidate merely because the conversation is updated. For candidate URLs found in readable nodes, `MessageNodeDAO.hasFileReference()` uses `instr(messages, encodedFileUrl)` across all persisted node rows; preserved raw JSON therefore remains visible to this guard.
- `MessageFtsManager.indexConversation()` reconciles its index against loaded messages. Since unreadable nodes are absent from the model, their old FTS rows are removed as stale during the next index update. This affects searchability only; the raw `message_node` JSON row is retained.
- `rebuildAllIndexes()` explicitly clears and rebuilds the FTS index from decodable in-memory nodes. Unreadable rows remain in `message_node` but cannot contribute to the rebuilt search index.

**Audit conclusion**
- No additional source patch was justified for ordinary deletion, favorite cleanup, or attachment cleanup after inspecting the call paths above.
- Known functional limitation: unreadable nodes are hidden from conversation UI and forks; their FTS search entries are dropped on index reconciliation/rebuild. These are consequences of intentionally not fabricating message contents.
- The raw attachment-reference guard is grounded in the SQL and data flow but has not been exercised with a real Android SQLite database.
- Existing `MessageFtsManagerTest` is an Android instrumentation test under `app/src/androidTest`; the current Release workflow runs JVM unit tests and does not run emulator/instrumentation tests. No instrumentation test was executed.
- No code changes, CI run, or APK build were made during this audit checkpoint.

**Next action**
- Run the added JVM regression tests and the complete configured JVM test suite in the manual remote workflow when a workflow run can be started. Inspect the resulting reports/logs. Keep Android Room/SQLite integration and physical J7 Prime behavior explicitly unverified until tested on a suitable runtime.


## 2026-12-09 continuation — Verify Build #425 and assess Room integration-test feasibility

**Repository / workflow evidence**
- Official branch: `hardening/rootfs-transactional-install`.
- HEAD at this checkpoint: `fecd34f4b50f1a8d95bb2d91f7758d1c95117190` — `docs: record conversation data-path audit`.
- Build #425: workflow run `48111258132`, event `workflow_dispatch`, completed `success` on the exact HEAD above.
- Job `build-armv7a` completed successfully. The configured JVM unit-test command included `:app:testGithubDebugUnitTest` and unit-test tasks for the other project modules.
- Full Gradle unit-test task: `BUILD SUCCESSFUL in 2m 26s`.
- The downloaded diagnostic artifact confirms `UnreadableMessageNodePreservationTest`: 3 tests, 0 failures, 0 errors, 0 skipped. The app's `:app:testGithubDebugUnitTest` report contains 696 tests, 0 failures, 0 errors, 1 skipped. Across the diagnostic XML reports for all modules: 1,447 tests, 0 failures, 0 errors, 2 skipped.
- Release APK assembly: `BUILD SUCCESSFUL in 5m 59s`.
- Release APK path in CI: `app/build/outputs/apk/github/release/app-github-release.apk`; reported size 15.45 MiB.
- APK validation accepted 13 native libraries as ELF32 little-endian ARMv7 (`EM_ARM`, `Tag_CPU_arch=10`; `libproot_loader.so` is intentionally `ET_EXEC`).
- APK Signature Scheme v2 and the permanent release certificate check passed. Certificate SHA-256: `e03d78eb2eaffe01a278f6d755698065bea6030d7f7ca937ec556345de1b3987`.
- Release artifact: `RikkaHub-3.3.0-ARMv7a-release`, ID `16191627674`, 15,304,306 bytes; uploaded ZIP SHA-256 `f9c14b560b0b241350d9338afb14caff0b1f2ff1186b4b07cff4b3895da9ea5d`; expires 2026-12-11T17:02:09Z.
- Unit-test diagnostics artifact: ID `16190883749`, SHA-256 `dc4e05b91608c114099f2aa9d69b5a7a75633dd2459ee03a788c0b59860f18db`; expires 2026-12-15T16:56:08Z.

**Room / SQLite integration-test feasibility review**
- `AppDatabase` is schema version 38. Production `AppDatabaseFactory` constructs Room with Android `Context`, `RequerySQLiteOpenHelperFactory`, and a custom `libsimple` extension loaded from `applicationInfo.nativeLibraryDir`; its open callback creates message and Knowledge FTS tables.
- `app/build.gradle.kts` currently places JUnit and coroutine-test in `testImplementation`, while `androidx.room:room-testing` is only in `androidTestImplementation`. No Robolectric dependency or host-JVM Room test setup is declared in the inspected app test configuration.
- The current Release workflow runs JVM unit tests but no Android instrumentation/emulator tests. The new unreadable-node tests exercise the pure entity merge helper; they do not execute `ConversationRepository.updateConversation()`, a Room transaction, or Android SQLite.
- Conclusion: a repository-level Room integration test is not available in the existing plain JVM test setup. It may be possible to add a dedicated Robolectric/test SQLite harness or an instrumentation test, but that requires a deliberate design for the custom SQLite extension/FTS callback and must not be presented as already verified. No such test harness was added in this checkpoint.

**Validation boundary**
- Build #425 proves the configured CI/JVM suite, Release packaging, ARMv7 ELF validation, and permanent signing checks passed on the recorded commit.
- Android Room/SQLite runtime semantics and physical install-over/startup/data retention on Samsung Galaxy J7 Prime remain unverified for #425. Last physical runtime-confirmed baseline remains #414.
- No application source, package identity, minSdk, ABI target, native dependency, signing material, secret, or workflow trigger was changed in this checkpoint.

**Next action**
- Design the smallest isolated test seam for the `updateConversation()` transaction that can run in remote CI without an emulator and without loading production-only native extensions. First verify whether the test can use Room with a standard test SQLite driver while preserving the transaction and DAO behavior under test; do not add dependencies or trigger another workflow until the design and cost are justified.


## 2026-12-09 continuation — Add Room repository integration tests for unreadable nodes

**Implementation**
- Added `ConversationMessageIndexer` as a narrow abstraction for the FTS side effects invoked by `ConversationRepository`. Production Koin wiring still resolves this interface to the existing singleton `MessageFtsManager`; no production indexing behavior was intentionally changed.
- Added Robolectric 4.18 to app JVM test dependencies and enabled Android resources plus the Java 17 module-open flags documented by Robolectric.
- Added `ConversationRepositoryRoomTest`, using an in-memory instance of the actual generated `AppDatabase` at simulated API 27. The test does not call `AppDatabaseFactory`, load `libsimple`, or create the production FTS tables; it injects a no-op indexer so the test isolates the repository/Room transaction path.
- Test cases:
  - An ordinary conversation metadata update retains the unreadable node's raw JSON, node ID, and select index, and confirms the row is still queryable after replacement.
  - A forced SQLite delete failure aborts the Room transaction and leaves both conversation metadata and the original node row unchanged.

**Scope and limitations**
- This exercises Room-generated DAOs, the actual `ConversationRepository.updateConversation()`, SQLite table operations, and Room transaction rollback in the host JVM test process.
- It does not exercise the production `RequerySQLiteOpenHelperFactory`, `libsimple` extension, custom FTS callbacks, Android 8.1 device SQLite implementation, or physical J7 Prime behavior.
- Android's current Room testing guidance says Robolectric local unit tests are not recommended and points to Room KMP for host-JVM database tests. This repository's app module is currently Android-only and does not declare a Room KMP desktop test target. Robolectric is therefore a scoped interim test harness, not a claim of parity with the production Android database stack. See https://developer.android.com/training/data-storage/room/testing-db.
- The current CI workflow remains manual-only (`workflow_dispatch`). No workflow dispatch capability is available through the connected GitHub actions in this session, so the new test has **not** been executed yet. No APK build has been requested or started.

**Repository changes**
- Commits:
  - `3254635681eaac03f4125a3c80a43809be797846` — `test: cover conversation updates with Room on JVM`
  - `8043e81d46d5074bb329cf5698495d559bd31d43` — `fix: inherit message indexer search defaults`
  - `cbf24ba04e6d7ac25dc5878d192e10b9de21925c` — `fix: correct message indexer interface override`
- Combined change from previous HEAD `e57a9e1f261121373ae4b9ccc184a8203ff46d6c`: six files changed; five modified and one new JVM test file.
- No application ID, minSdk, ABI, native library, signing material, secrets, release workflow trigger, or APK artifact was changed.

**Validation status**
- GitHub branch and commit refs verified at `cbf24ba04e6d7ac25dc5878d192e10b9de21925c`.
- Static source review completed for the interface, Koin binding, repository constructor, test setup, and Gradle test configuration.
- Robolectric/Room tests: added, **not run**.
- Full JVM suite: not run on this commit.
- Release APK / CI: not run.
- Physical J7 Prime: no additional action required; #425 remains the latest user-confirmed installed build.

**Next action**
- Run only the focused `:app:testGithubDebugUnitTest --tests me.rerere.rikkahub.data.repository.ConversationRepositoryRoomTest` task first in the manual remote CI, inspect the complete logs and XML report, then run the configured full JVM suite only if the focused task passes. Do not assemble an APK for this test-only change.


## 2026-12-09 — Build #426 verification: Room repository tests passed

**Workflow evidence**
- Run #426: https://github.com/mafadzanharitz-max/rikkahub/actions/runs/48122305027
- Run ID: `48122305027`
- Branch: `hardening/rootfs-transactional-install`
- Head SHA: `3e6027fd30436a0fb0a66d81782f5ca16dd1e1e3` (same as current branch HEAD at verification)
- Event: `workflow_dispatch`; conclusion: `success`.
- Job `build-armv7a`, ID `147675897673`: success; all 59 reported steps completed successfully.
- Run sequence verified from GitHub: #422 success, #423 failure, #424 success, #425 success, #426 success.

**Test evidence**
- Full job log retrieved (401,813 characters). `:app:testGithubDebugUnitTest` and configured module JVM unit-test tasks completed with `BUILD SUCCESSFUL in 3m 30s`.
- Downloaded diagnostics artifact ID `16197345666`, name `armv7a-unit-test-diagnostics`, size 701,133 bytes, digest `0778e9ac30e2df0449cf79e5385c51b7864739045ba70333868397cb3c1aac03`.
- Parsed 222 JUnit XML suites: 1,449 tests total, 0 failures, 0 errors, 2 skipped.
- App suite `:app:testGithubDebugUnitTest`: 698 tests, 0 failures, 0 errors, 1 skipped.
- New `ConversationRepositoryRoomTest`: 2 tests, 0 failures, 0 errors, 0 skipped:
  - `updateConversationPreservesUnreadableNodeRawRow`
  - `failedNodeReplacementRollsBackConversationMetadata`
- These results establish that the Robolectric/Room integration tests compile and pass in the current CI runner. They do not establish parity with production `RequerySQLiteOpenHelperFactory`, `libsimple`, custom FTS callbacks, or the physical Android 8.1 SQLite runtime.

**Release artifact verification**
- Release APK build completed: `BUILD SUCCESSFUL in 5m 41s`.
- APK path: `app/build/outputs/apk/github/release/app-github-release.apk`; reported size 15.45 MiB.
- Verified 13 native libraries as ELF32 little-endian, EM_ARM, Tag_CPU_arch=10 (ARMv7); `libproot_loader.so` is intentionally ET_EXEC.
- APK Signature Scheme v2 verified. Permanent release certificate SHA-256: `e03d78eb2eaffe01a278f6d755698065bea6030d7f7ca937ec556345de1b3987`.
- Release artifact ID `16196656551`, size 15,304,606 bytes, digest `2eb653ca89360e48fb3aac20858327d2d441713f0222a665eb308902a58e0ee9`, expires `2026-12-11T17:57:30Z`.
- Artifact URL: https://github.com/mafadzanharitz-max/rikkahub/actions/runs/48122305027/artifacts/16196656551

**Validation boundary / next action**
- Build #426 is a verified successful CI Release build on current HEAD. It is not evidence of physical #426 installation or runtime behavior; the user has previously confirmed #425 works on the J7 Prime.
- No additional APK install is requested. Continue source audit and identify next high-risk persistence paths without triggering unnecessary builds.
## 2026-12-09 continuation — Persistence audit after Build #426

**Repository state**
- Official branch HEAD at audit start: `4b4e47260d90393e8c8041258b9c1aa2974cb6ea` — docs-only checkpoint for Build #426.
- Recursive Git tree: 2,381 entries, not truncated.
- App database schema version: 38.
- No application source changes or CI runs were made during this audit.

**Current conversation persistence paths inspected**
- `ConversationRepository.updateConversation()` updates conversation metadata, reads all persisted message-node pages inside one Room transaction, retains rows that fail normal UIMessage decoding, deletes/replaces the rows, and appends the preserved raw rows with stable IDs and select indices. A read failure aborts before deletion; transaction failure rolls metadata back.
- `ChatService`'s `ConversationStore.write()` routes normal session flushes to insert/update. The inspected title/config/folder/pin/assistant metadata operations use column-specific DAO updates and do not rewrite message-node rows.
- Explicit conversation deletion is a separate user action; it removes node favorites and deletes the conversation, allowing the message-node foreign-key cascade. Forking copies only loaded/decodable nodes and does not modify the source conversation.
- The raw attachment-reference guard scans all persisted `message_node.messages` rows, including preserved unreadable rows. Hidden attachment references in unreadable nodes are not selected as deletion candidates from the in-memory model.
- FTS reconciliation/rebuild cannot index unreadable nodes and may remove their prior search entries. This is a searchability limitation; the underlying message-node JSON row remains.
- Backup creation uses `VACUUM INTO` for a consistent database snapshot. Restore validates a staged database, applies supported migrations to the staged copy, and uses a journaled atomic file-move/rollback process before database consumers initialize. The inspected SSH credential rewrite targets only the `workspaces.ssh_config` column; no message-node rewrite was found in this path.
- Current Room/Robolectric tests from #426 cover preservation during ordinary update and transaction rollback, but not production Requery SQLite, `libsimple`, custom FTS callbacks, or Android 8.1 runtime.

**Historical migration risks found**
1. `Migration_15_16` (15 → 16) decodes message-node rows into an in-memory list and logs/skips rows that fail decoding. If any successfully decoded rows require tool-node migration, it deletes every old row for that conversation and reinserts only the successfully decoded/migrated rows. The transaction can therefore commit while silently dropping unreadable rows. This is a confirmed code-path risk for databases that still need this migration; no evidence establishes that the owner's current database is on that old schema.
2. `Migration_11_12` (11 → 12) converts an invalid/non-array legacy `conversationentity.nodes` payload to an empty array, skips non-object nodes, and then clears the legacy column after the loop. This can discard malformed legacy node data during that historical upgrade. A `SQLiteBlobTooBigException` follows a different path and leaves the original column unchanged.
3. `Migration_13_14` uses `migrateMessagesJson()`, which returns the original JSON when parsing/migration fails; no destructive rewrite was identified in that helper.
4. `Migration_6_7` throws when message decoding fails while inside a transaction, so the migration fails/rolls back rather than committing a partially emptied conversation.

**Decision / next work**
- Do not alter current runtime persistence paths without further evidence; the current `updateConversation()` protection and #426 tests are retained.
- Prepare a focused migration-hardening change for `Migration_11_12` and `Migration_15_16`: represent every unconvertible legacy payload as an intentionally unreadable raw message-node row (or otherwise retain the original bytes), and preserve unreadable rows when tool-node migration rebuilds a conversation.
- Add JVM regression tests for malformed top-level legacy JSON, malformed individual legacy nodes, and mixed readable/unreadable rows where valid tool-node migration causes a rewrite. Verify row IDs/raw JSON/select indices and resulting node ordering.
- Before editing, inspect the exact legacy node/message JSON contracts and existing migration test conventions. Review the complete diff before committing.
- The connected GitHub tools expose repository reads/writes and workflow-run inspection but no workflow-dispatch action. Do not claim the new tests pass or trigger an APK build; a focused CI run must be explicitly started through an available authorized workflow interface. No Release APK is warranted for a migration-only test change.
- These are historical upgrade-path risks, not evidence of damage to the current schema-v38 database. Keep that distinction in future reports.
## 2026-12-09 checkpoint — Migration 15 → 16 unreadable-row preservation

**Implementation committed**
- Updated `Migration_15_16` to retain the original `messages` JSON for rows that fail `List<UIMessage>` decoding.
- Unreadable rows now form boundaries between readable segments, so legacy TOOL-node merging cannot jump across unknown message data.
- If another readable segment requires migration and the conversation is rebuilt, all retained raw rows are reinserted with the same node ID, original JSON string, and `select_index`; row order is preserved and `node_index` is normalized as before.
- If no readable row requires migration, the migration skips rewriting the conversation, preserving original indexes and serialized values.
- Migration logs now report the number of unreadable rows encountered and retained.

**Regression test added**
- Added `app/src/test/java/me/rerere/rikkahub/data/db/migrations/Migration_15_16_RoomTest.kt` using the existing Robolectric SDK 27 / in-memory AppDatabase test pattern.
- Fixture includes two assistant/TOOL pairs separated by a valid-JSON row with an unknown future role. Assertions cover merged tool outputs, surviving node IDs/order, exact raw JSON retention, and `select_index` retention.
- The test exercises the actual SQL migration against the Room database's SQLite connection, not only a pure helper.
- Test has NOT been executed yet. No test/build success is claimed.

**Commits on official branch**
- `ab1d059cb7bb0948fb9a5399da9df09193e8b259` — preserve unreadable rows in Migration 15 → 16.
- `8b9f70ee77e5f99242f4e33ae8f92af5662f5df5` — add migration regression test.
- `15f4549da3964b1f53a23eaeb79d82fa233105fc` — use explicit serializer call.
- `58363a82dd6265f4c8cf239ca3e33a8a19d28328` — execute Room DAO assertions in coroutine test context.
- `715b3a4e7841d00ae4c2e530e7284b4ad12e5004` — use valid JSON with an unknown role as unreadable fixture.
- Source/test HEAD before this documentation checkpoint: `715b3a4e7841d00ae4c2e530e7284b4ad12e5004`; the current branch HEAD after recording this checkpoint is the documentation-only commit.

**Validation boundary / next action**
- Latest observed workflow remains #426 (success on its earlier source SHA); no workflow ran for these commits.
- The available GitHub tool surface does not expose workflow dispatch. Do not claim the new migration test passes until a CI run executes it.
- Next unit: audit and harden `Migration_11_12`, including malformed top-level legacy `nodes` JSON and malformed individual node elements. Preserve original payloads rather than clearing them when conversion is incomplete.


## 2026-12-09 checkpoint — Migration 11→12 and TOOL-result preservation

**Source revision**
- Source/test revision: \`78bfc0a404d943ad655492b95c0d4e2b06317571\`.
- Commit \`9aebef5011f91efb9edaa633bee2fc1906b43b69\` contains the source and regression-test changes; \`78bfc0a404d943ad655492b95c0d4e2b06317571\` corrects the added test declarations.
- The following roadmap/handoff commits are documentation-only and do not change that audited source tree.

**Changes made**
- \`Migration_11_12\` reads legacy \`nodes\` through bounded SQLite \`substr()\` windows to avoid placing one oversized value into a single CursorWindow.
- Legacy node UUIDs and \`selectIndex\` are retained. Invalid root JSON, non-object node entries, missing/non-array \`messages\`, invalid IDs/indexes, and SQL failures now abort the migration transaction instead of committing an empty/partial conversation. The old \`nodes\` column is cleared only after all nodes for that conversation have been copied.
- Added JVM/Robolectric tests for node ID and selected-branch preservation, malformed root rollback, malformed node rollback, missing messages rollback, and a 3 MiB payload.
- \`migrateToolNodes\` now retains orphan TOOL nodes and unmatched ToolResult parts. It removes only results that were actually merged into a preceding assistant call.
- Extended AI unit tests and the Migration 15→16 Room regression test to cover orphan, unmatched, partial-match, and unreadable-row boundary behavior.

**Risks and limits**
- This is a fail-closed migration policy. A schema-11 database with malformed legacy JSON or invalid node metadata will not complete the upgrade; the transaction preserves the original payload, but the app cannot finish startup migration until that data is repaired or recovered. No evidence shows the owner's current schema-38 database is affected by this historical path.
- Chunked SQLite reads avoid the single-cell CursorWindow limit, but the JSON is still reassembled and parsed in memory. The 3 MiB regression fixture is not proof that arbitrarily large payloads fit every device heap.
- Added tests have **not been run**. Build #426 remains successful only on its earlier source SHA \`3e6027fd30436a0fb0a66d81782f5ca16dd1e1e3\`, 20 commits before the audited source revision.
- The official workflow remains manual \`workflow_dispatch\`. The connected GitHub tool surface exposes run inspection/logs but no dispatch action. No APK build or physical-device test was started.

**Current status**
- R2 remains **IN PROGRESS**. Source changes and regression tests are committed; CI validation and the remaining database/backup acceptance evidence are still open.
- Continue the R2 source audit from the live repository. When an authorized workflow-dispatch interface is available, run the configured JVM suite and inspect all test reports before claiming validation. Do not run a Release build solely to validate these migration tests unless the Release gate is separately required.


## 2026-12-09 continuation — Backup snapshot and FTS5 SQLite-stack correction

**Finding**
- \`BackupManager.rewriteSshCredentials()\` was called for both backup creation and restore and previously opened the staged database through the platform \`android.database.sqlite.SQLiteDatabase\`.
- The production database is created with \`RequerySQLiteOpenHelperFactory\` and loads the app's \`libsimple\` extension for FTS5/tokenizer support. Requery's upstream README recommends its own SQLite classes for modern SQLite features and explicitly describes FTS5 support; Android's platform SQLite is not compiled with FTS5 according to the AndroidX/Google source note.
- This was a high-risk compatibility mismatch in a core backup/restore path. No runtime failure is claimed because the Android instrumentation test has not been run.

**Change committed**
- Backup snapshots are now opened through \`AppDatabaseFactory.create(context, snapshot.absolutePath)\`; SSH credential rewriting receives that Room database's \`SupportSQLiteDatabase\` connection.
- Restore validates/opens the staged copy through the same Requery-backed Room factory before rewriting SSH credentials. Both paths checkpoint WAL, close Room, and remove sidecars before archiving or publishing.
- Added an explicit FTS5-table fixture assertion to \`BackupManagerTest.newArchiveContainsStandaloneDatabaseAndNoWalOrShm\`.

**Evidence and validation boundary**
- Source commit: \`d15383f5093d81658aceee5ba371caa40094393c\` — \`fix: use app SQLite stack for backup credential rewrites\`.
- Relevant upstream references: [Requery sqlite-android README](https://github.com/requery/sqlite-android#readme) and [Android source note on bundled SQLite/FTS5](https://android.googlesource.com/platform/frameworks/support/+/835b2a85be93812f792a3ac2e9860a6f83c7174e).
- Build #426 is 28 commits before this source revision. No workflow run exists for this source revision.
- \`BackupManagerTest\` is an Android instrumentation test and is not run by the current workflow. The new fixture assertion is added but **not executed**. No Release APK or device test was started.

**Current status**
- R2 remains **IN PROGRESS**. The SQLite-stack mismatch is corrected in source, but backup/restore runtime validation, all new migration tests, and the latest-source Release gate remain unverified.
- Keep the distinction between the historical migration path and the owner's current schema-38 database. Do not claim current user data was damaged.


## 2026-12-09 follow-up — duplicate TOOL results and Unicode migration chunks

- \`migrateToolNodes\` now consumes only the first ToolResult for each matched call ID. Additional duplicate results remain in their original TOOL node instead of being silently removed.
- Added an AI unit regression test for duplicate ToolResult IDs.
- The Migration 11→12 Robolectric large-payload fixture now uses mixed Unicode (\`🙂x\`) at roughly 3 MiB encoded size. This checks that SQLite \`length()/substr()\` character offsets do not skip or duplicate supplementary Unicode characters across chunk boundaries.
- Audited source/test revision: \`50b39c7dc87d33b3ab574dcf8ba6d48b3c5dc334\`.
- Build #426 is 31 commits before this revision. No workflow run exists for it; these tests remain unexecuted.
- R2 remains **IN PROGRESS** pending remote test evidence and Release-gate validation.



## 2026-12-09 continuation — runtime unreadable-node ordering preservation

**Repository state**
- Official branch: `hardening/rootfs-transactional-install`.
- Previous audited source revision: `50b39c7dc87d33b3ab574dcf8ba6d48b3c5dc334`.
- Source/test changes were committed on the same official branch; no branch creation or force update was performed.

**Confirmed issue addressed**
- `ConversationRepository.updateConversation()` already retained raw JSON for unreadable message-node rows, but appended every such row after all readable rows. This changed historical order during an ordinary conversation save.
- The change now snapshots old row order inside the same Room transaction before deleting/replacing rows.
- Readable rows are retained in the snapshot only as ID/order anchors; their JSON payload is discarded from the temporary snapshot. Full raw JSON is retained only for unreadable rows.
- Each unreadable row is reinserted before its nearest surviving readable successor; if none survives, after its nearest surviving predecessor; if neither survives, at its bounded old list position. Processing in old order preserves relative order between multiple unreadable rows. New node indexes are normalized.
- On a metadata-only update, readable IDs/order remain unchanged and unreadable rows return to their original gaps. Appending a node leaves the unreadable row in place before its original successor.

**Commits**
- `606dc71aeb62476c008d6fe83d4fcfd1f0b9ea2e` — anchor unreadable rows to surviving readable neighbors.
- `246cce273f9f993d9bf4bfd5a53855f1a4df86f6` — precompute neighbor anchors.
- `c6c3cd50ddb858ea7cf1c80fca3667b3489355bb` — keep only unreadable JSON payloads in the ordering snapshot.
- `c3b1d39323faf6632590e886a0203c7f9c563a12`, `37230988f69c697abd460928049e48d37d0685ac`, and `31cd46f873508dad668b26f16c8435bc6d6c3c39` and `5ef4a76d9f563e8a2516888d3a3743435eca02b4` — regression coverage for neighbor retention, all-unreadable conversations, append, neighbor deletion, reorder, fallback, duplicate IDs, raw JSON and selected branch index.
- Latest code/test branch HEAD before this documentation update: `5ef4a76d9f563e8a2516888d3a3743435eca02b4`.

**Validation boundary**
- Source and test diffs were reviewed through GitHub; the branch compare against `50b39c7` showed only `ConversationRepository.kt`, its focused test, and the existing roadmap/handoff documentation changes.
- No workflow run exists for the latest test commit under either `push` or `workflow_dispatch`.
- The repository workflow is manual-only. The connected GitHub tool surface exposes workflow-run inspection but no workflow-dispatch action. Nine focused tests are **added, not executed**. No Release APK was built and no device action is required for this source-only persistence fix.
- No claim is made that JVM tests, Android runtime, backup/restore, or the current device database have been validated by this change.

**Next action**
- Obtain an authorized remote workflow dispatch for the focused JVM suite and inspect the complete test report. Do not trigger a Release APK solely for this test-only persistence change.
- Continue the remaining R2 acceptance review only after the focused regression test result is known. R2 remains **IN PROGRESS**.

- Follow-up test commit `31cd46f873508dad668b26f16c8435bc6d6c3c39` adds coverage for conversations containing only unreadable rows; raw payload order and normalized indexes are asserted. This test also remains unexecuted pending authorized remote CI.

## 2026-12-09 follow-up — trailing unreadable-node run ordering

- Review of the predecessor-only insertion path found a second edge case: inserting consecutive unreadable rows immediately after the same surviving predecessor in forward order would reverse their relative order.
- Source fix `479a61f239c57beda2ee1f5f930a1ad011dd6ed8` chains subsequent unreadable rows after the previously inserted unreadable row for that predecessor.
- Regression test `5ef4a76d9f563e8a2516888d3a3743435eca02b4` covers two trailing unreadable rows with the readable successor removed.
- Nine focused tests now exist; none have been executed. The workflow trigger remains manual-only as required by `docs/engineering/skill.md`. No CI dispatch capability is exposed by the connected GitHub tools.


## 2026-12-09 continuation — R6 provider capability preflight

**Repository state**
- Official branch: `armv7/mainline`.
- HEAD before this checkpoint: `8132befeeff6d55536c701aa89d76ebfe00a3306`.
- Latest source/test HEAD: `5bd73b0b4ec0d4cb672601997c0ec46813684c98`; latest documentation HEAD: `d0ac55d957715f2bc26312baa483b305952d3470`.
- The branch list returned by GitHub contains `armv7/mainline` and `master`; repository default branch remains `master`.

**R6 findings and source changes**
- `ProviderManager` is a registry for five adapters: OpenAI, Google, Claude, ChatGPT and Grok. It previously resolved only by ProviderSetting subtype and did not expose operation support.
- The `Provider` interface has text generation methods and default embedding/image methods that throw when not implemented.
- Source inspection confirms OpenAI implements text, embedding, image generation and image editing. Google, ChatGPT and Grok implement text generation only. Claude implements text generation; its explicit `generateImage` method throws "Claude provider does not support image generation", and image editing uses the unsupported default. **Claude does not support image generation in this source revision.**
- Added `ProviderCapability` metadata to the provider adapter contract. The default capability is text generation; OpenAI declares text, embedding, image generation and image editing.
- Added a capability-aware `ProviderManager.getProviderByType(setting, capability)` overload that rejects unsupported adapter operations before request construction. The contract explicitly does not guarantee model-specific or custom-endpoint support.
- Image generation and image editing now request the corresponding capability before invoking the adapter.
- All three Knowledge embedding request paths now require embedding capability, in addition to the existing OpenAI-compatible provider selection.
- The prior R6 fix remains: memory consolidation skips disabled/unavailable model providers and falls through to an enabled fast/chat model. Two regression tests cover those fallback cases.
- Added `ProviderCapabilityTest` to assert the operation declarations of all five built-in adapters.

**Commits**
- Memory selection: `1bec79671ab0526ed88302313d798aa5ddff5577`.
- Memory fallback regression tests: `291f44e3752a370153ede22332fab7cd182e8f48`.
- Test import cleanup: `8132befeeff6d55536c701aa89d76ebfe00a3306`.
- Provider capability contract, OpenAI declaration, manager preflight, and image-generation callsite updates: `7899ea45e60388a2992214b8a3df6b68fa950eb1`, `027d8e83a1e8debc95e545f56731f01beaee7a17`, `bcef2a13b2746e5094be0069cea4562b3bcd4697`, `9a5a65074e0a043f5a3bf108685610e442ba7cbc`, `b240416a7c11239032f78058fab8acef745dc056`, `635d4c22e4dcc22aa2dbd38a26add16fc0253f10`, `d1ba9e1ba068a69c8849aee6c4463bf242d4b6f8`.
- Knowledge embedding preflight and import ordering: `4fdf2473a1a9fe6178585b56234480b0fd6c29d7`, `5bd73b0b4ec0d4cb672601997c0ec46813684c98`.

**Validation boundary**
- GitHub compare from `e86d4d81d7078173825bc8e5cde43f3f9b68e873` to the latest source revision shows exactly six source/test files changed: `Provider.kt`, `ProviderManager.kt`, `OpenAIProvider.kt`, `ProviderCapabilityTest.kt`, `KnowledgeEmbeddingService.kt`, and `ImgGenVM.kt), plus the prior two memory files.
- Source/test file contents were fetched again from the live branch after commits.
- The memory regression tests and provider capability test are added but **not executed**.
- No workflow run or commit status check exists for the latest HEAD. The connected GitHub tool surface still does not expose workflow dispatch.
- No Release APK was built; no physical-device action is required for this source-only capability preflight.

**Next R6 direction**
- Continue mapping direct text-generation callsites and model-selection surfaces before defining a shared request-routing contract.
- Keep automatic cross-provider fallback disabled until request-mode compatibility, pre-output boundary, tool execution, cancellation, auth/rate-limit/invalid-request handling, message identity, and actual-provider usage attribution are proven.
- R6 remains **IN PROGRESS**. No roadmap status is changed by this checkpoint.


## 2026-12-09 continuation — R6 callsite audit and OCR cancellation

**Repository state**
- Official branch: `armv7/mainline`.
- Source/test HEAD before this documentation update: `ea54f33d68937f516eda0671ef5b034f33b71f89`.
- The source and focused regression test were fetched again from the live branch after commits.

**R6 callsite findings**
- `ChatRequestFactory` resolves the conversation's model/provider once for the turn; chat and compression requests use the same provider selection and `UsageRecorder`.
- `ConversationMetaGenerator` uses enabled-provider resolution and usage recording for title and suggestion generation.
- `MemoryConsolidator` uses the enabled-provider fallback introduced in the previous R6 checkpoint.
- `OcrTransformer.performOcr()` directly called `generateText()` through `UsageRecorder`, but its outer `runCatching` swallowed coroutine cancellation and returned an OCR error string. This was a concrete cancellation propagation defect.
- `KnowledgeEmbeddingService` uses embedding capability preflight; `ImgGenVM` uses image-generation/image-editing preflight.
- Translation callsites were not fully mapped in this pass. No claim is made that the entire text-generation call graph is now covered.
- Adapter capability does not prove per-model or custom-endpoint support. A generic router and safe automatic cross-provider fallback remain unimplemented.

**Change committed**
- `OcrTransformer.performOcr()` now rethrows `CancellationException` while retaining the existing fallback text for ordinary failures.
- Extracted `getOrElseRethrowCancellation` so the behavior is directly unit-testable.
- Added `OcrTransformerCancellationTest` covering cancellation identity propagation and ordinary failure fallback.
- Source import ordering was corrected.

**Commits**
- `49e51818fd12ad8cc60b012798e1b8ebf68b5fa3` — initial OCR cancellation propagation source change.
- `c5f170f285446c29c2a6b731ce9faca19c4bf497` — initial focused test draft, superseded by the helper-based test below.
- `d78853916af426d50536cd388453d86af53d2eea` — extract the cancellation-aware result helper into production source.
- `ae3e993f1a07d5eab341a504609ad22b90d42fa8` — update tests to exercise the production helper.
- `ea54f33d68937f516eda0671ef5b034f33b71f89` — import ordering cleanup.
- The final test file calls the production helper; the initial test draft is retained only as superseded commit history.

**Validation boundary**
- GitHub compare from the prior overall HEAD `035e4a665e09d1759261667569866fe704958d47` to source/test HEAD `ea54f33d68937f516eda0671ef5b034f33b71f89` showed exactly two files changed: `OcrTransformer.kt` and `OcrTransformerCancellationTest.kt`.
- The focused test is added but **not executed**. No `workflow_dispatch` or `push` run exists for this source/test HEAD. No Release APK was built.
- The connected GitHub tools still expose workflow inspection but not workflow dispatch.
- No Samsung/Termux action is required.

**Current status and next action**
- R6 remains **IN PROGRESS**. No roadmap status was closed.
- Continue mapping the remaining direct text-generation callers, especially translation, then define a shared typed routing contract only after the complete call graph and model/endpoint capability semantics are established.
- Keep automatic cross-provider fallback disabled until request compatibility, pre-output safety, tool/stream behavior, cancellation, error classification, and actual-provider usage attribution are proven.

## 2026-12-09 continuation — R6 translation callsite mapping

**Repository state**
- Official branch: `armv7/mainline`.
- Recursive Git tree fetched from the live branch reports HEAD `cc714ae63fdec2eea6cbdf0d7c58b8ad127700c9` and 1,747 blob entries.
- The previous OCR source/test checkpoint remains `ea54f33d68937f516eda0671ef5b034f33b71f89`; this pass made no application-source change.

**Translation call path verified**
- Translation UI entry point: `TranslatorVM.translate()`.
- `TranslatorVM` starts a cancellable coroutine, calls `TranslationHandler.translateText()`, rethrows `CancellationException`, emits other exceptions through `errorFlow`, and persists a successful nonblank result to translation history.
- `TranslationHandler` resolves the selected translation model from `Settings.providers` using `translateModeId`, then resolves its provider through `Model.findProvider()`. This means the enabled-owner and enabled-override policy is applied before the request.
- Both translation modes are wrapped by `UsageRecorder` with source `TRANSLATION`: regular prompt-based translation uses `streamText()`; Qwen MT uses `generateText()` with the provider-specific `translation_options` body.
- The regular streaming branch incrementally updates the output through `StreamChunkHandler`; Qwen MT emits its completed result once. The current code does not use AgentLoop or cross-provider fallback.
- `UsageRecorder` records the configured provider ID/model ID and merges streaming usage snapshots; its existing tests cover merged usage and cancellation after usage has arrived.
- No translation-specific regression test was found in the inspected source tree. No defect is asserted from that absence.

**R6 audit conclusion**
- Translation is now a verified direct text-generation callsite, not an unmapped path. It already uses enabled-provider resolution and usage attribution.
- The Qwen branch is non-streaming while the regular branch is streaming; a future routing contract must preserve this request-mode distinction and custom body semantics.
- This pass does not prove the complete repository-wide direct-call graph. GitHub code search did not return usable results, so no exhaustive symbol-reference count is claimed.
- No source patch, test, or workflow was created/run. No Release APK was built.

**Next direction**
- Continue tree-guided source inspection of remaining app-layer direct provider calls and request construction sites. Before changing routing, enumerate each caller's request mode, model metadata, provider override, custom headers/body, tools, cancellation, and UsageTag.
- R6 remains **IN PROGRESS**; automatic cross-provider fallback remains disabled.


## 2026-12-09 continuation — R6 direct request contract mapping

**Repository state**
- Pre-audit baseline: comparing `armv7/mainline` with `49dacaf5f3a4c3c0a822118364753d3e07ec8466` reported identical refs before this documentation checkpoint was committed.
- The application source files below were fetched from `armv7/mainline`. No source changes were made in this audit.

**Caller contracts verified**
- **Chat:** `ChatRequestFactory.createContext()` resolves the conversation-pinned model and enabled provider once. `createAgent()` supplies the assistant's stream preference, conversation tools, retry policy, and `UsageSource.CHAT`. Request parameters merge assistant and model custom headers/bodies and use the conversation ID as session ID.
- **Compression:** uses the same resolved provider and `buildStep()` request prefix as chat, but calls non-streaming `generateText()`, clears `maxTokens`, applies retry policy, and records `UsageSource.COMPRESSION`.
- **Title/suggestions:** `ConversationMetaGenerator` selects the configured fast model, resolves its enabled provider, calls non-streaming `generateText()`, uses only model-level custom headers/bodies through `backgroundTextGenerationParams()`, and records distinct `TITLE` / `SUGGESTION` sources.
- **Memory consolidation:** `MemoryConsolidator` selects enabled memory/fast candidates that declare TOOL ability, then retains the existing chat-model fallback when no such candidate is available. It runs a non-streaming AgentLoop with memory/conversation tools and `UsageSource.MEMORY`. The chat fallback's tool-capability semantics remain a separate compatibility question; this inspection does not assert a defect.
- **OCR:** resolves `ocrModelId` through enabled-provider lookup, sends image input through non-streaming `generateText()`, passes model custom headers/bodies, and records `UsageSource.OCR`. Cancellation is explicitly rethrown by the existing helper.
- **Translation:** the previous checkpoint's mapping is confirmed from the live file: regular prompt translation streams; Qwen MT uses non-streaming generation and a provider-specific `translation_options` custom body. Both record `UsageSource.TRANSLATION`.

**Routing and usage implications**
- `Model` exposes model ID/type, input/output modalities, abilities, built-in tools, provider override, and context length. These are model-level facts distinct from `ProviderCapability`, which is explicitly adapter-level.
- `ProviderManager.getProviderByType(setting, capability)` checks only whether the selected adapter declares the requested operation. Its own KDoc says this does not guarantee model-specific or custom-endpoint support.
- `UsageRecorder` records the supplied `ProviderSetting.id` and `params.model.id/modelId`; stream usage snapshots are merged and persisted in `finally`. Writes are asynchronous and failures are logged without failing generation. A future fallback router must wrap/attribute the provider actually selected, not the originally configured provider.
- The six inspected caller families differ in streaming mode, tools, custom request body/header composition, session identity, and usage source. A generic router must preserve these distinctions rather than normalize them away.
- This is a verified mapping of the inspected callers, **not proof of a complete repository-wide call graph**. The connected code-search query returned no usable matches, so no exhaustive call count is claimed.

**Validation boundary**
- No source patch or regression test was added in this audit. No tests, workflow, or Release APK were run.
- For source/test HEAD `ea54f33d68937f516eda0671ef5b034f33b71f89`, workflow queries for `push` and `workflow_dispatch` returned no runs and combined status was empty. The commits after that source/test HEAD change only `docs/engineering/ROADMAP.md` and `docs/engineering/roadmap-handoff.md`; the latest docs HEAD has no build evidence either.
- R6 remains **IN PROGRESS**. Automatic cross-provider fallback remains disabled pending full caller inventory and proven request compatibility, pre-output safety, tool/stream behavior, cancellation/error classification, and actual-provider usage attribution.


## 2026-12-09 continuation — R6 stale image model selection guard

**Repository state**
- Official branch: `armv7/mainline`.
- Pre-handoff documentation HEAD: `716bbeddfc11e0c509109fb27bfa768c8c97e349`.
- Recursive tree at the preceding audited source baseline was complete (`truncated=false`, 1,019 Kotlin files). Direct-call inventory is still not claimed exhaustive because GitHub code search did not provide usable results.

**Confirmed defect**
- `SettingProviderDetailPage` allows an existing model's `ModelType` to be changed.
- `Settings.withoutInvalidReferences()` removes stale favorite model IDs, but does not clear or revalidate `imageGenerationModelId`.
- Both `ImgGenVM.generateImage()` and `editImage()` previously resolved that ID with `findModelById()` and sent the returned model without checking `ModelType.IMAGE`.
- Therefore, changing a previously selected image model to CHAT or EMBEDDING leaves a stale but resolvable ID; the image request can reach provider capability/request handling with the wrong model category. This is a concrete model-level validation gap, not a provider fallback finding.

**Source and regression test changes**
- Added `Settings.getImageGenerationModel()`: fails clearly when the selected ID is missing and requires `ModelType.IMAGE`.
- Both image generation and image editing now resolve through this helper before selecting the provider or constructing the request.
- Added `ImageGenerationModelSelectionTest` for a valid IMAGE model, stale CHAT model, stale EMBEDDING model, and missing model.
- No settings migration or silent reassignment is performed; the invalid selection is surfaced rather than selecting another model without user intent.

**Commits**
- `46feb3c2d2618d7e4d7e6dd7d5d14773d182b938` — add image model type validation.
- `85ba7782c3de87ab28cb3132ec3c0f8d2645939b` — apply validation to generate/edit entry points.
- `e4fe0c992221b301347365a302a243df2751bbad` — add four focused regression cases.
- `7bff59453019d83a4e32a3f6c90b0b28fb4c9600` and `872eed9b54fe61ef313938e8dfe4e5de948ac7e5` — import ordering and whitespace cleanup.
- `716bbeddfc11e0c509109fb27bfa768c8c97e349` — update the authoritative R6 roadmap evidence and correct the translation callsite status.

**Additional R6 inventory**
- Confirmed translation as a direct text callsite: regular translation streams; Qwen MT uses non-streaming generation and a custom `translation_options` body. Both use `UsageRecorder` and the VM propagates cancellation.
- Confirmed image generation/editing call through `ImgGenVM` and adapter capability preflight.
- Confirmed three Knowledge embedding call paths in `KnowledgeEmbeddingService`; they validate selected model type EMBEDDING, enabled provider resolution, adapter embedding capability, response vector count/dimension/finite values, and cancellation.
- The separate `mediagen` module has its own `MediaGenerationManager` and provider contract; it is not one of the five adapters in the current `ProviderManager` routing contract. Do not merge these distinct abstractions without an explicit product/architecture requirement.
- The inspected text callers now include chat/compression, title/suggestions, memory consolidation, OCR, and translation. This remains a mapping of inspected callsites, not a proven complete repository-wide call graph.

**Validation boundary**
- Four focused regression tests are **added, not executed**. No test command was run.
- For source/test checkpoint `872eed9b54fe61ef313938e8dfe4e5de948ac7e5` and roadmap docs commit `716bbeddfc11e0c509109fb27bfa768c8c97e349`, `push` and `workflow_dispatch` queries returned no runs; combined status was empty.
- No Release APK was built. No Samsung/Termux action was requested or performed.
- R6 remains **IN PROGRESS**. The generic router, full direct-call inventory, model/custom-endpoint guarantees, safe fallback boundary, and actual-provider usage attribution remain unaccepted.


## 2026-12-09 follow-up — R6 typed model resolution across text callers

**Additional confirmed root cause**
- Provider model type is editable in `SettingProviderDetailPage`, while the selected IDs for chat, fast, memory, translation, and OCR are stored separately.
- Before this follow-up, those text callsites resolved IDs without checking `ModelType.CHAT`. Changing a selected model to IMAGE or EMBEDDING could therefore leave a valid UUID pointing to a model of the wrong operation category.
- The first stale-selection guard fixed the image-generation setting only. This follow-up extends the same type invariant to the remaining text-model selectors rather than leaving parallel stale-reference paths.

**Changes**
- Added typed overload `Settings.findModelById(uuid, expectedType)`, which returns a model only when its persisted `ModelType` matches.
- Applied `ModelType.CHAT` resolution to:
  - global/current chat model and assistant/conversation-pinned chat model;
  - fast model used for title and suggestions;
  - memory and fast candidates used for memory consolidation, plus the chat fallback;
  - translation model;
  - OCR model.
- A conversation-pinned model that changed away from CHAT is treated like a removed pinned model and falls back to the assistant's valid CHAT model. If no valid chat model remains, the existing no-model error path is retained.
- Knowledge embedding already checks `ModelType.EMBEDDING`; image generation/editing use `Settings.getImageGenerationModel()` and require `ModelType.IMAGE`.
- Added `ModelTypeResolutionTest` for matching and mismatching typed lookups. Existing image-selection tests cover IMAGE, CHAT, EMBEDDING, and missing-model cases.

**Commits**
- `255fe10b89a25427f3a98a91d2b3a4328d4dd950` — typed settings model lookup and current-chat model guard.
- `d04adbce0607f1a70afed2ea4ba1a818f9325ece` — conversation/assistant chat model type guard.
- `7f5ced9cac412dbc44c8add1cefaec9fdee24553` — fast model type guard.
- `e782b4437a55e4ac27c3b73b795ae2ce8ef52438` — memory model type guard.
- `43e35ec51370b87a062e22d9fea7b161940de1af` — translation model type guard.
- `9683978ec6f9104add63bab04b7795e0f9d5ea7f` — OCR model type guard.
- `8d60265f0003df0967b3c3b32f98b123e9bec255` — typed lookup regression tests.
- `73b98030b25f2c80f58ad53610aa354fa90a941f` — update authoritative R6 roadmap evidence.

**Validation boundary**
- The two typed lookup tests and four image model selection tests are **added, not executed**.
- No workflow, JVM test, lint, or Release APK was run. The repository workflow remains manual-only; no workflow dispatch action is available in the connected GitHub tools.
- R6 remains **IN PROGRESS**. Adapter capability is not model/endpoint capability; complete repository-wide caller inventory, routing policy, safe cross-provider fallback, and actual-provider usage attribution remain unaccepted.


## 2026-12-09 follow-up — R6 model selector stale-state guard

- `ModelListState.currentModel` previously displayed a selected model by ID without checking that its current `ModelType` still matched the selector's requested type.
- After editing a selected model from IMAGE to CHAT/EMBEDDING (or vice versa), the selector could continue displaying a model that was no longer eligible in its own filtered list.
- The getter now returns the selected model only when `model.type == type`. It does not mutate persisted settings or silently choose a replacement.
- Added `ModelListStateTest` for matching and mismatching model types.
- Commit `f11b9a3ae63a5204ed0cfb748ca7028f2786c23d` contains the guard; `d057c46aea08a65439f6c0c5015c74ea00377eda` adds the two UI-state regression tests; `ff8b78ee9f05b2967befcdddb9bf75d4e4ae7040` updates the authoritative R6 roadmap.
- These two tests are **added, not executed**. No workflow or Release APK was run. R6 remains **IN PROGRESS**.



## 2026-12-09 continuation — R6 multimodal input contract audit

**Repository state**
- Official branch: `armv7/mainline`.
- Source and documentation baseline before this handoff update: `882d9ae92e50011901e6a339c26b0616bd8eabed`.
- Repository metadata confirms the default branch remains `master`; this work is confined to the official ARMv7 branch.
- `.github/workflows/armv7a-ci.yml` remains `workflow_dispatch` only. No workflow, test, or Release APK was run in this audit.

**Confirmed request path**
- `ChatAttachmentPicker` accepts image, video, audio, and document files. `ChatInputState` stores them as `UIMessagePart.Image/Video/Audio/Document`; `ChatVM.handleMessageSend()` forwards the parts to `ChatService.sendMessage()`.
- `ChatRequestFactory.buildStep()` applies the input transformer chain in this order: document extraction, OCR, template and other prompt transformations, then sends the transformed messages to the selected provider. No provider/model media preflight exists in this path.
- `DocumentAsPromptTransformer` adds extracted text for documents but retains the original `Document` part. Current text/image serializers ignore that part; the extracted text is the content that reaches the model.
- `OcrTransformer` only transforms local `file:` image parts when the selected model does not declare IMAGE input. Remote/data image parts are not OCR-transformed.

**Confirmed adapter behavior**
- Google `GenerateContent` serialization has branches for Image, Video, and Audio. Its separate Interactions API serializer also has branches for all three, but the actual Google request mode depends on provider settings.
- Claude `toContentBlock()` serializes Text, Image, and Reasoning; other part types return null. Therefore Video/Audio are silently omitted from the serialized request.
- OpenAI `ResponseAPI` constructs user content from Text and Image only; Video/Audio fall through and are omitted. ChatGPT and Grok both delegate to this ResponseAPI implementation.
- The shared `Model.Modality` enum contains only TEXT and IMAGE. The model editor exposes only those two choices. `ModelsDevCatalog` explicitly filters input/output modalities to text/image and aggregates only image support.
- Google Video/Audio serialization hardcodes `video/mp4` and `audio/mp3`; `FileEncoder` accepts local file URIs and reads the complete media stream into a Base64 string. The picker accepts arbitrary `video/*` and `audio/*` types. MIME mismatch and memory/request-size behavior require a separate bounded encoding review before claiming those paths are production-safe.

**External API reference check**
- Current Google Gemini documentation demonstrates audio/video input through the Interactions API and describes inline media size limits and supported video formats: https://ai.google.dev/gemini-api/docs/audio and https://ai.google.dev/gemini-api/docs/video-understanding.
- Anthropic Messages vision documentation supports image blocks with base64, URL, or Files API sources: https://platform.claude.com/docs/en/build-with-claude/vision.
- OpenAI Responses image documentation accepts image URLs or base64 data URLs: https://developers.openai.com/api/docs/guides/images-vision.
- These docs support provider-specific protocol handling; they do not establish that every model or custom endpoint accepts every modality.

**R6 assessment**
- Confirmed defect: chat accepts Video/Audio attachments, but Claude and OpenAI Responses serializers omit them without an explicit error or user-visible warning. This is silent input loss, not merely a missing test.
- Confirmed contract gap: model metadata and provider adapter metadata cannot represent Audio/Video support. Existing `ProviderCapability` describes generation operations (text/embedding/image generation/editing), not input modalities.
- Do not add a blanket rejection or claim all Google models support audio/video based solely on adapter serialization. A safe fix must validate both model-declared input modality and adapter-supported input modality after input transformations, while preserving local-image OCR behavior and handling historical/tool-output media deliberately.
- A separate issue exists for remote image URLs: `FileEncoder` returns the raw URL in its encoded-image value; OpenAI Responses can use an image URL, but Claude currently labels the value as base64 data and Google places it in `inlineData.data`. Actual callsites producing remote image parts have not yet been exhaustively mapped, so this remains a protocol-path risk pending caller tracing.
- No application source or test was changed in this audit. No tests were executed. R6 remains **IN PROGRESS**; no roadmap status changed.

**Next action**
- Complete the R6 patch design for typed input modalities and adapter input support. Include model catalog parsing, model editor metadata, post-transform validation, accurate media MIME handling and bounded media encoding. Add focused regression tests for supported and unsupported media on each adapter. Do not merge this with unrelated provider routing or automatic fallback work.



## 2026-12-09 R6 continuation — attachment pipeline correction and protocol edge cases

**Repository state**
- Live branch: `armv7/mainline`.
- Current HEAD before this handoff update: `9384fd9ac03e189b4a38c7c41c7103d41f248500` (the prior multimodal audit note commit).
- The canonical engineering documents and ROADMAP were re-read. R6 remains IN PROGRESS. No accepted/locked work was reopened.

**Correction to the prior audit note**
- The earlier phrase “without a bound visible on the encoder path” must not be read as unbounded file ingestion. `FilesManager.createChatFilesByContents()` copies selected attachments through `copyToBounded()` with a **50 MiB per-file cap**. Therefore the original file size is bounded before it reaches `FileEncoder`.
- The remaining memory concern is an **inference/risk**, not a confirmed unbounded-read defect: `FileEncoder` materializes Base64 into a String (and request JSON later materializes another representation); a 50 MiB attachment can therefore produce substantial transient heap pressure. No heap profile, OOM reproduction, or target-device measurement is available. Do not call this an observed crash or claim the cap is absent.

**Additional confirmed protocol facts**
- `FilesManager.createChatFilesByContents()` preserves the source MIME in the managed-file record and builds a local filename with its extension, but `UIMessagePart.Video` and `UIMessagePart.Audio` contain only a URL. Their encoder discards the stored MIME and hardcodes `video/mp4` / `audio/mp3`.
- Google GenerateContent and Google Interactions serializers include Video/Audio branches. Both currently use the encoder output with hardcoded MIME; Interactions labels those parts as `video/mp4` / `audio/mp3` too. The adapter does not check the selected model's media support before serialization.
- Google encoder failures are silently converted to null with `getOrNull()`, so an unsupported URL or file read error can drop the media part without an explicit request error.
- Claude serializer maps Text, Image and Reasoning; Video/Audio become null. OpenAI Responses serializer filters user content to Text/Image; Video/Audio are omitted. ChatGPT and Grok reuse the Responses API implementation.
- Claude image serialization always declares `source.type=base64`; however `FileEncoder` returns an HTTP(S) URL unchanged for remote image URLs. Google serializes the same unchanged URL into `inlineData.data`. Those two protocol combinations are invalid for URL-backed images unless upstream transformation guarantees all image parts are local/data URLs. That guarantee has not yet been established. OpenAI Responses uses `image_url`, which accepts URL or data URL per official docs.
- The chat attachment picker copies selected files into app-managed local files. `FilesManager` preserves MIME in the managed-file database and uses a 50 MiB cap. This means MIME can potentially be resolved at attachment ingestion and carried forward, but changing the serialized `UIMessagePart` schema requires backward-compatible defaults and a migration-free serialization review.

**Official documentation checked**
- OpenAI Responses image inputs accept a fully qualified URL or base64 data URL: https://developers.openai.com/api/docs/guides/images-vision and https://developers.openai.com/api/reference/resources/responses/methods/create.
- Anthropic Messages image blocks support base64, URL, and Files API sources; supported image types include JPEG, PNG, GIF and WebP: https://platform.claude.com/docs/en/build-with-claude/vision.
- Google documentation lists supported audio/video MIME types and endpoint-specific payload constraints. Inline base64 adds roughly 33% overhead; the mobile Firebase guide gives a 20 MB request limit for its specific flow, while current Gemini platform docs describe larger endpoint/model-specific limits. Therefore do not hardcode a universal Google limit from one page; use endpoint and model contract: https://firebase.google.com/docs/ai-logic/analyze-audio, https://firebase.google.com/docs/ai-logic/analyze-video, https://docs.cloud.google.com/gemini/platform/models/capabilities/video-understanding.
- These docs establish protocol features and endpoint-specific limits, not universal model-level support or custom gateway compatibility.

**Current disposition**
- Confirmed silent loss remains for Video/Audio on Claude and Responses adapters.
- Confirmed Google MIME mismatch and silent serialization failure remain.
- Remote image URL handling on Claude/Google is a confirmed mismatch at the serializer/encoder boundary, but its user-facing reachability depends on whether remote URL image parts can enter chat history; this callsite inventory remains open.
- The 50 MiB attachment cap is confirmed; excessive transient heap pressure is only an unmeasured risk.
- No source patch or test was applied in this continuation. No test/build/workflow/Release APK was run. No device or Termux activity occurred.

**Next action**
- Finish mapping all producers of remote `UIMessagePart.Image` (including MCP/tool results, generated images, imported conversation history, and remote URLs) and determine whether each path normalizes to a local file or remains remote.
- Then implement one coherent R6 contract: preserve MIME metadata with backward-compatible defaults; validate media after input transformations against both model-declared modalities and adapter serialization support; reject unsupported media explicitly rather than silently dropping it; serialize remote images according to each provider protocol; and enforce bounded encoding without duplicating large Base64 strings unnecessarily.
- Add focused tests for old serialized messages, all media URI forms, provider-specific request bodies, MIME preservation, unsupported media rejection, and size boundaries. Keep automatic cross-provider fallback out of scope.



## 2026-12-09 R6 continuation — remote-image producer trace

**Producer paths checked**
- Chat attachment picker copies selected images into the app-managed upload directory via `FilesManager.createChatFilesByContents()`; the resulting `UIMessagePart.Image` uses the local file URI.
- MCP `ImageContent` is decoded under the existing 20 MiB MCP image limit, written through `FilesManager.saveUploadFromBytes()`, and returned as a local file URI. It does not create an HTTP(S) `UIMessagePart.Image`.
- Google Interactions and GenerateContent image responses are decoded from inline data into `data:image/...;base64,...` parts. The existing `Base64ImageToLocalFileTransformer` is in the input transformer chain and converts data images into local files before subsequent requests.
- The ordinary attachment and MCP paths therefore do not establish a normal producer of remote-URL image parts. The remote URL mismatch in Claude/Google remains a real serializer contract defect for any such part, but its reachability from current user-facing producers is **not verified**. Do not describe it as a reproduced normal-chat failure.
- `RemoteFileStore` intentionally creates HTTPS presigned URLs for S3-backed media-generation/reference workflows. Its existence alone does not prove those URLs are inserted as `UIMessagePart.Image` in chat messages.

**Revised assessment**
- The highest-confidence user-facing defect remains Video/Audio attachments silently omitted by Claude/OpenAI Responses adapters.
- Google Video/Audio branches use incorrect hardcoded MIME types and suppress encoder failures with `getOrNull()`. FilesManager has a 50 MiB per-file cap and preserves MIME in the managed-file record, but `UIMessagePart.Video/Audio` do not carry that MIME. The Base64 encoder therefore cannot reliably reconstruct the original media type.
- The 50 MiB source-file cap is confirmed. Base64 materialization can cause substantial transient memory overhead; this is an unmeasured resource risk, not a confirmed OOM.
- No source patch was made. No tests, workflow, or Release build were run.

**Implementation boundary**
- First fix silent loss with a provider/model-aware post-transform input validation contract and explicit errors for unsupported media. Preserve OCR's local-image conversion behavior.
- Extend modality metadata in a backward-compatible way only if the model catalog and model editor can represent and preserve it. Existing serialized models must continue decoding with their current defaults.
- Preserve MIME from file ingestion into Video/Audio message parts (or resolve it from managed-file metadata without introducing a DB lookup into the AI SDK layer). Do not assume every Google model supports these modalities merely because the adapter can serialize them.
- Make Google serialization fail explicitly on encoding errors and emit the actual supported MIME. Handle provider-specific URL image sources only where such sources can actually enter the request; don't add an unsafe generic URL downloader.
- Add adapter serialization tests and request-preflight tests before considering R6 media capability accepted.


## 2026-12-09 R6 continuation — prevent silent media loss in provider serializers

**Repository state**
- Official branch: `armv7/mainline`.
- Live branch HEAD before this patch: `efcc7cfd4be2f6260abc5df3b4991d0da0a7fa4e`.
- Source/test HEAD after nested tool-output validation: `7e94f3ac56596c2315c3dc684af53147b7ffdedf`.
- The branch advanced by nine commits, all on the official ARMv7 branch. No other branch or default-branch changes were made.

**Changes committed**
- `3af377883a5fe6c91d15b63d92fab20dd8dde80b`: OpenAI Responses request serialization rejects Video/Audio message parts explicitly.
- `dd4e9e17126a6e36f510c3413483f9d95fe7fb67`: Claude Messages request serialization rejects Video/Audio message parts explicitly.
- `0328b3ea2b869fc9eea69928fdd050cf1c342ba7` and `48807a0db0a1e6b8c0885a12aa0ec7912714ae41`: Google GenerateContent surfaces Video/Audio encoder failures instead of converting them to null parts.
- `60c06ddd1e62ac51a2d17bae107210b5446336a2` and `5b2313c98f52dd08160454656004c932fb5b9061`: Google Interactions does the same for Video/Audio encoder failures.
- `19102265212c32b9176641501e5f58c11a09fa32`: Google regression test for explicit Video/Audio encoding failure.
- `8bcccc50494a16b966fea6d74f0fb2f617f11bde`: OpenAI Responses regression test for unsupported Video/Audio rejection.
- `050fd92fe3b044060e1df08b65840cf402cbfff4`: Claude regression test for unsupported Video/Audio rejection.
- `bbbc73d75564aee7366a7f0db3cfeaf8b651316f` and `7e94f3ac56596c2315c3dc684af53147b7ffdedf`: Claude and OpenAI preflight also inspect nested media parts inside client tool outputs.

**Behavioral boundary**
- Claude and OpenAI Responses still do not support Video/Audio input through these adapters; requests now fail explicitly rather than silently omitting the parts.
- Google adapters still encode Video/Audio using legacy hardcoded MIME defaults (`video/mp4` and `audio/mp3`). This patch only makes encoding failures visible; it does not fix MIME preservation or establish model-level modality support.
- No changes were made to `UIMessagePart` serialization schema, persisted messages, model modality enum, model editor, or model catalog. Existing serialized message compatibility is therefore untouched by this patch.
- Validation is at provider request-message serialization; a full post-transform model/adapter modality contract remains pending.

**Validation**
- GitHub compare confirms nine commits ahead of the verified starting HEAD, with seven changed source/test files in the source/test patch.
- Regression tests were added but **not executed**. No Gradle task, CI workflow, or Release APK was run. The workflow remains manual-only and no dispatch action is available through the connected GitHub tools.
- No activity was performed on the owner's Samsung device or Termux.

**Next action**
- Implement a backward-compatible media MIME field on Video/Audio message parts and preserve the MIME from managed-file ingestion.
- Extend model input modality metadata and model editor/catalog parsing without changing defaults for old serialized models.
- Add adapter input modality declarations and validate after input transformations (preserving OCR behavior). Google support must be model/endpoint-aware, not inferred from adapter serializer presence.
- Add request-body tests for real local Video/Audio MIME values and compatibility tests for historical messages. Then request remote CI validation before further expansion.

 
## 2026-12-10 R6 continuation — MIME propagation, modality metadata, and post-transform preflight

**Verified starting state**
- Official branch: `armv7/mainline`; starting HEAD: `dc174c358bc33b8b5b366d98e9eaf617c7717c4a`. Live ref was re-read before writing; no unexpected branch movement occurred.
- Canonical engineering documents were re-read. `ROADMAP.md` remains the sole authority for the eight-track scope; R6 remains **IN PROGRESS**.
- Default branch remains `master`. No work was moved to master.
- `.github/workflows/armv7a-ci.yml` remains `workflow_dispatch` only. No dispatch action is exposed by the connected GitHub tools in this session.
- Latest visible Actions run #428 failed on `hardening/rootfs-transactional-install` at `5de48e70c833f0a7958da5ef33a815e7ae428408`; it is not evidence of a failure on `armv7/mainline`.

**Source/test changes**
- `dfe62758dc90161439a19f95ba741429b7682614` — introduced the multimodal input contract, source MIME propagation, model catalog/UI support, provider adapter modality declarations, and post-transform Chat/compression validation.
- `14a9e33381aded9fc14f5ab27145fb9c4aa8baa3` — finalized nullable-source MIME handling, added a 50 MiB media encoder guard using the concrete MIME type, and added request-body coverage for Google GenerateContent and Interactions.
- `Model.Modality` now includes AUDIO and VIDEO. Models.dev MIME-specific values (for example `image/jpeg`, `audio/mp3`, and `video/mp4`) normalize to the corresponding broad modality; PDF remains outside this enum because the document transformer handles extracted text.
- `Provider.inputModalities` is independent of generation-operation `ProviderCapability`. Google declares TEXT/IMAGE/AUDIO/VIDEO serialization support; Claude, OpenAI, ChatGPT, and Grok declare TEXT/IMAGE. These declarations do not prove that a particular model or custom endpoint accepts a modality.
- `ChatRequestFactory.buildStep()` performs model and adapter preflight after input transformations and notice expansion. It checks USER/TOOL input and recursively checks media nested in `UIMessagePart.Tool.output`; it does not misclassify assistant-generated media as user input. This preflight currently covers Chat/compression only, not every direct provider callsite.
- `FilesManager` captures source MIME before copying and returns it synchronously with the managed URI. `ChatInputState` carries it into `UIMessagePart.Video/Audio`.
- Video/Audio MIME fields default to legacy `video/mp4` / `audio/mp3` so older persisted messages still decode with their previous assumed types. New picker attachments with missing source MIME carry an empty value and fail validation rather than being mislabeled. Google request serializers now use the actual encoded MIME. Claude and OpenAI Responses continue to reject unsupported Video/Audio explicitly.
- Media encoding keeps the existing 50 MiB file bound. The Base64 payload is still materialized for JSON request construction; transient peak memory remains a resource risk that has not been measured on target hardware.

**Tests and CI evidence**
- Added/updated tests for old-message MIME defaults, MIME round-trip, MIME-specific models.dev modality parsing, model-versus-adapter validation, nested Tool media, assistant-generated media exclusion, media MIME/Base64 encoding, Google GenerateContent request bodies, Google Interactions request bodies, and ChatInputState MIME propagation.
- These tests are **added, not executed**. No CI run or Release APK was produced for source/test HEAD `14a9e33381aded9fc14f5ab27145fb9c4aa8baa3`.
- No Samsung/Termux activity was requested or performed. No signing, package identity, secrets, or release configuration was changed.

**Remaining R6 work**
- Trace and classify all remaining direct provider callsites; do not imply the new ChatRequestFactory preflight covers OCR, translation, title/suggestion, memory, or every tool path.
- Verify model- and endpoint-specific Google audio/video support before enabling it for any model; adapter serialization capability alone is insufficient.
- Obtain remote test and Release validation when a supported workflow-dispatch route is available. Keep routine builds Release-only.
- Keep automatic cross-provider fallback disabled until pre-output safety, streaming/tool compatibility, cancellation, auth/rate-limit/invalid-request classification, message identity, and actual-provider usage attribution are proven.
- R6 remains **IN PROGRESS**; no acceptance status was changed.


## 2026-12-10 R6 follow-up — enforce media size bound for Audio

**Verified starting state**
- Official branch: `armv7/mainline`; prior HEAD: `be266392845c35ca0f38f2cdafef701bdbb9da62`.
- The source/test revision `14a9e33381aded9fc14f5ab27145fb9c4aa8baa3` had introduced a 50 MiB media bound for Video, but source inspection showed Audio still called the unbounded Base64 encoder. This was a concrete asymmetry, not a hypothetical risk.

**Change**
- `a519ba0b53d04223f168a18944f6c87785c451d8` changes Audio encoding to use the same bounded media encoder as Video.
- Added a regression test that creates sparse temporary Video and Audio files sized 50 MiB + 1 byte and asserts both encoders reject them before reading/encoding their contents.
- Verified the live branch ref and both changed blobs after the commit. Current source/test HEAD: `a519ba0b53d04223f168a18944f6c87785c451d8`.

**Validation**
- The new regression test and all previously added R6 tests are **not executed**. No workflow run is associated with this commit; no Release APK was produced.
- No Samsung/Termux activity occurred. Signing, package identity, minSdk, ABI, and secrets were untouched.

**Remaining**
- Continue tracing direct provider callsites and verify model-/endpoint-specific Google audio/video support.
- Obtain remote test and Release validation when workflow dispatch is available through a supported route.
- R6 remains **IN PROGRESS**.


## 2026-12-10 R6 follow-up — OCR image input preflight

**Verified finding**
- `OcrTransformer.performOcr()` was a direct provider callsite outside `ChatRequestFactory.buildStep()`.
- It sent a local image to the configured OCR model without checking whether the model declared IMAGE input support. Adapter-level serialization support alone is insufficient.

**Change**
- Commit `e529a00355fae1663d95e8af593ef6aa876e33cb` now resolves the OCR adapter, validates the OCR request against both `Model.inputModalities` and `Provider.inputModalities`, and only then wraps the adapter with `UsageRecorder` and sends the request.
- Unsupported OCR model/adapter combinations follow the existing OCR error-result path; cancellation handling remains unchanged.
- Live branch ref and changed source blob were verified after commit.

**Validation**
- Existing `InputModalityValidatorTest` covers independent model and adapter rejection, but no OCR integration test was added in this change.
- No tests, workflow, or Release APK were executed/produced for this commit. No Samsung/Termux activity occurred.

**Remaining**
- Continue the direct provider callsite classification. Chat/compression and OCR now have model/adapter modality preflight; title/suggestion, memory, translation, and embedding paths are text-only or separate operations and need explicit confirmation from their request construction.
- R6 remains **IN PROGRESS**.


## 2026-12-10 R6 follow-up — direct callsite and usage coverage audit

**Verified callsite classification**
- `ConversationMetaGenerator`: title/suggestion requests contain prompt text plus text summaries; wrapped by `UsageRecorder`.
- `TranslationHandler`: regular prompt streaming and Qwen MT non-streaming both send text; wrapped by `UsageRecorder`.
- `MemoryConsolidator`: agent input is a bounded text transcript and tool context; provider is wrapped by `UsageRecorder`.
- `OcrTransformer.performOcr()`: local image input now passes model + adapter IMAGE validation before the UsageRecorder wrapper.
- `ChatRequestFactory.buildStep()`: final transformed chat/compression request validates model + adapter modalities.
- `KnowledgeEmbeddingService`: explicitly requests `EMBEDDING_GENERATION` capability and only resolves OpenAI-compatible embedding providers.
- Image generation/edit entry points use their respective adapter capability and typed model resolver (previously recorded in ROADMAP).

**Verified gap — Google embedding model discovery**
- `GoogleProvider.listModels()` includes entries whose `supportedGenerationMethods` contain `embedContent` and marks embed-only entries as `ModelType.EMBEDDING`.
- `GoogleProvider` does not override `generateEmbedding()`; its inherited adapter capability set is TEXT_GENERATION only.
- `KnowledgeEmbeddingService` and the Knowledge model selector currently filter to `ProviderSetting.OpenAI`, so these Google embedding entries are not usable by the existing Knowledge embedding workflow.
- Google’s current official Embeddings documentation describes `embedContent` and the Gemini embedding models, including multimodal Gemini Embedding 2: https://ai.google.dev/gemini-api/docs/embeddings. This confirms an upstream API exists, not that RikkaHub implements it.
- No source change was made: hiding the listed models versus implementing Google embedding support and extending Knowledge is a product/scope decision. Keep the mismatch visible as an R6 finding; do not claim Google embeddings are supported.

**Verified usage attribution boundary**
- `UsageRecorder` wraps only `generateText` and `streamText`, records text token usage, and preserves stream usage on cancellation/failure after usage was received.
- `EmbeddingGenerationResult` currently contains model and vectors but no usage payload; `generateEmbedding` is not recorded by `UsageRecorder`. Image generation/edit are also outside this text-token wrapper.
- Therefore current attribution is verified for text generation callsites, not all provider operations. Do not expand the usage schema without a clear per-provider usage contract and storage design.

**Validation**
- Repository source and tests were inspected remotely. No tests were run, no CI workflow was dispatched, and no Release APK was produced.
- No Samsung/Termux activity occurred.
- R6 remains **IN PROGRESS**.


## 2026-12-10 R6 decision — Google embedding discovery

**Owner decision**
- Hide Google models that expose only `embedContent` until the Google adapter and Knowledge workflow support embedding generation end to end.
- Do not expand Knowledge to Google or change embedding storage/dimensions as part of this fix.

**Source change**
- Commit `be5d79de04e3e1564a5c8965b2796ff02b5661b1` limits Google model discovery to entries whose supported methods include `generateContent`.
- Models supporting both `generateContent` and `embedContent` remain discoverable as CHAT models; embedding-only models are omitted.
- Added focused model-listing tests for embedding-only exclusion, chat inclusion, and mixed-method chat inclusion.

**Validation**
- Source and test files were re-fetched from the live branch after commit and their expected changes verified.
- Tests have not been executed. No workflow was dispatched and no Release APK was produced.
- No Samsung/Termux activity occurred. R6 remains IN PROGRESS.

## 2026-12-10 R6 follow-up — Google endpoint-specific discovery and modality catalog

**Verified source state**
- `GoogleProvider.listModels()` always requests the Google `models?pageSize=100` endpoint and filters on `generateContent`.
- `GoogleProvider.usesInteractionsApi()` switches both text and streaming requests to `InteractionsAPI` when enabled (and under the existing Vertex AI service-account/location condition). Model discovery does not apply a separate Interactions-supported-model filter.
- Official Google Interactions documentation lists a subset of supported Gemini models. Therefore discovery can expose a model through GenerateContent discovery while the configured provider routes requests through Interactions. The exact per-model request failure has not been reproduced; classify this as a confirmed discovery/endpoint contract mismatch, not as a reproduced API failure.
- Bundled `app/src/main/assets/models_dev.json` contains no AUDIO/VIDEO modalities in the Google Gemini entries inspected. `ModelsDevCatalog` does normalize MIME-prefixed audio/video modality values, and `ModelsDevUpdater` refreshes the catalog from models.dev. The upstream models.dev record for `gemini-3.8-flash` currently includes audio/video MIME values, so offline bundled metadata may be less capable than refreshed metadata.
- Google’s official model page identifies `gemini-3.8-flash` as accepting audio and video input and supporting GenerateContent and Interactions. This is model-specific evidence and must not be generalized to all Google models/endpoints.

**References**
- Google Interactions supported models: https://docs.cloud.google.com/gemini/platform/models/capabilities/interactions
- Gemini 3.8 Flash model modalities and APIs: https://docs.cloud.google.com/gemini/platform/models/gemini/3-8-flash
- Upstream models.dev metadata: https://github.com/anomalyco/models.dev/blob/dev/models/google/gemini-3.8-flash.toml

**Disposition**
- No source patch made. Do not add a guessed static allowlist. First map official model IDs exposed by discovery to the Interactions-supported set and account for custom base URLs and Vertex AI routing.
- No tests, CI workflow, or Release APK were run. No Samsung/Termux activity occurred.
- R6 remains **IN PROGRESS**.

## 2026-12-10 R6 — Google Interactions model discovery filter

- Added a documented model allowlist to `GoogleProvider.listModels()` when Interactions mode is active on first-party Gemini API or Vertex AI.
- Custom `baseUrl` gateways are intentionally not filtered; their supported model catalog may differ. GenerateContent mode is unchanged.
- Regression tests cover documented model inclusion, unsupported model exclusion, custom gateway bypass, GenerateContent bypass, Vertex global support, and unsupported Vertex region bypass.
- Source/test commit: `2640e2dedf0e01cd5e27a6f12ee5ff9ec012881e`.
- Official source of truth: https://docs.cloud.google.com/gemini/platform/models/capabilities/interactions
- Tests have been added but not executed. No workflow or Release APK was run. R6 remains IN PROGRESS.

## 2026-12-10 checkpoint — Build #436 validation reconciliation

**Repository and workflow evidence**
- Official branch: `armv7/mainline`. Build #436 workflow run `48488709521` completed successfully for source commit `7118e2c30bc44df4614116e0dbd326b3887deb24`.
- The live workflow `.github/workflows/armv7a-ci.yml` is triggered by pushes to `armv7/mainline`; `workflow_dispatch` remains available for deliberate manual runs. Earlier handoff/ROADMAP statements describing the Release workflow as manual-only are stale.
- The job's full step list reports success, including `Run unit tests (Debug variants)`, Release APK creation, ARMv7 ELF validation, optimized APK audit, and permanent release certificate verification.
- Test diagnostics artifact `16373648416` was downloaded and inspected directly. Across 230 suites there are 1,502 test cases, 0 failures, 0 errors, and 2 skipped tests due to optional fixtures.

**R2 — database and data portability**
- `Migration_11_12_RoomTest`: 5/5 passed.
- `Migration_15_16_RoomTest`: 1/1 passed.
- `UnreadableMessageNodePreservationTest`: 9/9 passed.
- The source commit includes these tests and the corresponding changes. These results supersede earlier notes that those JVM/Robolectric tests had not been executed.
- `BackupManagerTest`, `Migration_11_12_Test` (Android instrumentation), and `KnowledgeRepositoryReconcileTest` are under `app/src/androidTest`. The current workflow does not execute the app Android instrumentation suite. In particular, the backup test's production SQLite/FTS5 and SSH credential rewrite/restore checks remain unexecuted. Do not equate JVM tests or APK assembly with this instrumentation acceptance.
- R2 remains **IN PROGRESS**.

**R6 — provider/model resolution and multimodal validation**
- `GoogleModelListingTest`: 9/9 passed.
- `InputModalityValidatorTest`: 4/4 passed.
- `FileEncoderExifTransformTest`: 8/8 passed.
- `GoogleRequestMessageTest`: 10/10 passed.
- `InteractionsApiTest`: 13/13 passed.
- `ChatInputStateTest`: 6/6 passed.
- `ModelTypeResolutionTest`: 2/2 passed.
- These results supersede earlier notes that the listed regression tests had not been executed. They prove JVM/CI behavior for these cases, not live compatibility with every provider/model/endpoint.
- Generic routing, full direct-callsite coverage, safe cross-provider fallback, and comprehensive usage attribution remain unaccepted. R6 remains **IN PROGRESS**.

**Build #436 device acceptance**
- CHIEF confirmed installation on Samsung Android 8.1, normal app startup without black screen/crash, and preservation of existing conversations and stored data after update.
- The corresponding device acceptance evidence is recorded in `docs/engineering/ROADMAP.md`. Build #436 does not need to be reinstalled.

**Next engineering focus**
- Continue R2 by determining the safest remote way to compile and execute the existing app Android instrumentation tests, especially `BackupManagerTest`; inspect current CI/Gradle support before adding emulator infrastructure or increasing CI cost.
- Do not modify database/backup source without a reproduced defect or a test failure. No Samsung/Termux work is required.
- The two documentation pushes unexpectedly triggered Release workflow runs #441 (`48579588886`, in progress at checkpoint) and #442 (`48579852331`, pending at checkpoint), because the push trigger has no path filter. The connected GitHub actions do not expose a cancellation operation, so these runs could not be stopped from this session. For this correction-only commit, `[skip ci]` is used to avoid a third unnecessary run. This does not change the workflow trigger or its required code-validation behavior.


## 2026-12-11 checkpoint — Build #449 R2/R3 instrumentation evidence

**Repository state**
- Official branch: `armv7/mainline`.
- Source/test commit validated by Build #449: `609e9fed800f39de1e9bcc43c97eabf7e73bd7d8`.
- Build #449 run `48732060074` completed with conclusion `success`.
- Following evidence reconciliation, ROADMAP update commit: `83ea3747636ec3f0a72464a5d4b620534dadd791`.
- Working tree state is not applicable/observable through the GitHub API; no local checkout is available in this session.

**R2 — database**
- Downloaded and inspected diagnostics artifact `16496210841`.
- Android API 28 x86 emulator with ARMv7 translation produced 48/48 instrumentation tests, 0 failures, 0 errors, 0 skipped.
- Suites: UsageRecordDAO 1/1; MessageFtsManager 3/3; Migration_11_12 7/7; Migration_30_31 1/1; Migration_32_33 2/2; KnowledgeGlobalRevision 7/7; KnowledgeRepositoryReconcile 4/4; MediaCreationRepository 7/7; BackupManager 12/12; DatabaseBackup 3/3; ExampleInstrumented 1/1.
- Backup/restore test coverage includes FTS5, encrypted archive, restore staging, database reopening via AppDatabaseFactory, and SSH credential Keystore ciphertext prefix.
- This supersedes Build #447's 47/47 result. R2 remains IN PROGRESS; passing these tests is not blanket acceptance of every database criterion.

**R3 — Knowledge & RAG**
- `KnowledgeGlobalRevisionTest` passed 7/7.
- The new `lexicalSearchUsesProductionSimpleTokenizerAndReturnsSnippet` test passed. It invokes production repository lexical search on the Android runtime and verifies matching chunk/source/content plus nonblank snippet.
- `KnowledgeRepositoryReconcileTest` passed 4/4.
- Boundary: emulator is API 28 x86 with ARMv7 translation, not native physical ARMv7 and not API 27. Hybrid/vector retrieval and overall R3 acceptance remain unproven. R3 remains IN PROGRESS.

**Release and artifact**
- Release artifact ID `16495677223`, name `RikkaHub-3.3.0-ARMv7a-release`, 15,308,458 bytes, expires 2026-12-14.
- Diagnostics artifact ID `16496210841`, 789,545 bytes, SHA-256 `e4c87ce5bfc303d5033744ea2e25ad230f96d717290ba113281b9b0d4b19342a`, expires 2026-12-18.
- Release APK creation, ELF validation, optimized APK audit, APK Signature Scheme v2 and permanent certificate verification, and artifact upload all succeeded.
- No device installation is required for this test-only change.

**Documentation**
- ROADMAP was updated to point to Build #449/source HEAD and record the new R2/R3 evidence and its limits.
- This handoff entry records the checkpoint only; it does not create new scope or a new workstream.
- Both documentation commits use `[skip ci]` because no application code or build configuration changed; no extra Release workflow was requested.

**Next**
- Continue against the existing eight ROADMAP workstreams only. Do not infer R2/R3 closure from these tests.
- Map current acceptance criteria to objective measurable units before recalculating progress.
- No Samsung/Termux build, compile, or heavy test activity.


## 2026-12-11 checkpoint — Build #454 R2/R3 instrumentation

**Repository and workflow evidence**
- Official branch: `armv7/mainline`; source HEAD validated: `b6a1d1886cef46f61c5eb02f2d3e0b0621f4f4bf`.
- Commit `test: seed hybrid FTS fixture before asserting [r2-instrumentation]` changes only `KnowledgeGlobalRevisionTest.kt`; it moves the FTS precondition assertion after direct FTS fixture insertion. No production algorithm was changed.
- Workflow #454 run `48806750367` completed SUCCESS. All 61 job steps completed successfully, including app Android instrumentation, Release APK creation, ARMv7 ELF validation, optimized APK verification, v2 signature/permanent certificate checks, and artifact upload.
- Downloaded and inspected diagnostics artifact `16533723560`. Android instrumentation XML reports 50/50 tests, 0 failures, 0 errors, 0 skipped on API 28 x86 emulator with ARMv7 translation. This is not native physical ARMv7 or API 27 evidence.
- `KnowledgeGlobalRevisionTest` passed 9/9, including `semanticSearchRanksChunksUsingStoredProductionEmbeddings` and `hybridSearchIncludesIndependentLexicalAndSemanticMatches`. The previous #453 hybrid failure was a test-fixture ordering issue; this run verifies the corrected fixture and the production retrieval paths exercised by these tests.
- Debug unit-test XML across the downloaded diagnostics artifact reports 776 tests, 0 failures, 0 errors, 1 skipped. This total is separate from the 50 Android instrumentation tests.

**Release artifact**
- Artifact ID `16534299441`, `RikkaHub-3.3.0-ARMv7a-release`, 15,307,291 bytes; expires 2026-12-14.
- Archive SHA-256: `ffa054cfaf586167041129c1992821c06df9628d3c4bbee0fecc87725bbf13ae` (archive digest, not APK digest).
- No device installation is required for this test-only change. No Samsung/Termux activity occurred.

**Disposition and limits**
- R2 and R3 remain IN PROGRESS; this test pass is additional evidence, not full workstream acceptance.
- R3 now has direct passing evidence for lexical, semantic, and hybrid production repository retrieval paths on the stated emulator environment. Broader acceptance criteria remain outstanding.
- R8 remains NOT VERIFIED. Other workstream statuses are unchanged pending a full criteria-based remeasurement.
- Working tree state is not exposed by the GitHub API and remains unknown.
- Routine progress percentages are not recalculated here; criteria must first be decomposed into equal-weight acceptance units as required by the project methodology.


## 2026-12-11 checkpoint — branch pointer correction and R1/R4–R8 audit start

- Live ref `refs/heads/armv7/mainline` was read directly from GitHub and returned `3faf67aa4e38a68a5cc4451dacad4d16ce602a81`. This supersedes the earlier `9fc2957c` snapshot; later documentation-only commits had moved the branch.
- ROADMAP header synchronized to the verified pre-update HEAD `3faf67aa`; source/test baseline remains Build #454 `b6a1d1886cef46f61c5eb02f2d3e0b0621f4f4bf`.
- ROADMAP audit note now distinguishes documentation HEAD from tested source HEAD and retains the API 28 x86/ARMv7-translation limitation.
- The recursive tree at the branch snapshot contained 2,392 entries and was not truncated. Test inventory includes search module tests, AgentLoop tests, provider/model tests, MCP tests, workspace tests, Phone Use/Skills tools, and related modules. Presence is not proof of execution or complete acceptance.
- `final-acceptance-lock.md` confirms five owner-accepted groups remain CLOSED/LOCKED: SIWC authentication/inference, SIWC refresh/revocation, MCP OAuth, RootFS recovery, and accepted security/integrity audit. Do not reopen them absent the documented exception.
- Audit R1 and R4–R8 is beginning against the existing ROADMAP criteria and Build #454 diagnostics. No source changes or new tests have been made in this checkpoint.
- GitHub ref after the ROADMAP update must be re-read before final checkpoint; working-tree state remains unavailable through GitHub API.

## 2026-12-11 checkpoint — R1 and R4–R8 acceptance evidence map

- **Source/test baseline:** Build #454, `b6a1d1886cef46f61c5eb02f2d3e0b0621f4f4bf`; workflow `48806750367` SUCCESS. Diagnostics: 776 Debug unit tests (0 failures, 0 errors, 1 skipped) and 50 instrumentation tests (0 failures/errors/skips). Some Gradle unit-test tasks used build cache. This does not imply native API 27 device acceptance.
- **R1:** Release/ELF/signature/permanent certificate/artifact gates passed on #454; ELF validator 27/27. Physical install-over/startup/data-preservation evidence is from #436, not #454. Native ARMv7/API 27 runtime on the latest source remains unverified.
- **R4:** Search suites present: `MultiSearchEngineTest` (4), `SearchToolsTest` (2), `ExternalWebSearchTest` (5), `CitationExportTest` (2), plus provider-specific search and HTTP policy suites. Full local/external search → conversation citation → tap/navigation/provenance E2E is not mapped. Build #287 device acceptance remains locked for Multi-Search Engine only.
- **R5:** `AgentLoopTest` (25), `PhoneUseToolTest` (15), `SkillsToolsTest` (2), and workspace backend/background-command suites exist. Full integrated permission/approval-resumption/cancellation/persistence across execution surfaces is not demonstrated by one E2E acceptance set. Phone Use requires API 30+ and is not available at minimum API 27.
- **R6:** Five provider adapters and capability/model/modality/quota/usage components plus provider/model/stream regression suites exist. No unified generic router/fallback/usage-attribution path across all callsites is established; direct provider callsite audit remains incomplete. No live provider endpoint test is implied by JVM tests.
- **R7:** MCP schema, connection, endpoint, OAuth and network-policy suites exist. MCP OAuth remains CLOSED/LOCKED. Recursive source tree contains no A2A/Agent-to-Agent path; this is not conclusive proof that no protocol symbols exist. A2A implementation and cross-server tool-name collision acceptance remain unverified.
- **R8:** No product Workflow Engine source/module was identified in the complete recursive tree at source #454. `MemoryConsolidationScheduler`, AgentLoop and GitHub Actions do not constitute a generic product Workflow Engine. Status remains NOT VERIFIED.
- `ROADMAP.md` records this evidence map and retains existing R1–R7 IN PROGRESS / R8 NOT VERIFIED statuses. No source patch, new test, workflow run, or scope expansion was made.
- Progress remains BELUM DIHITUNG until all eight workstreams' acceptance units can be decomposed objectively. Do not derive progress from test count.
- The ROADMAP sync was committed as `efbafe422cc04774cdb1a2bfb133ebc8a517c9ef` (`[skip ci]`). The live branch pointer must be re-read after this handoff update.


## 2026-12-11 checkpoint — live HEAD correction and R1–R8 acceptance mapping

**Repository**
- Branch: `armv7/mainline`.
- Live HEAD after the ROADMAP correction commit: `0c6fb78ea03b4bc8a0c1da215b0ac1c4addabe41`.
- The branch pointer immediately before that docs-only commit was verified as `0615bbd9bce115e3f3a0f2368032bc10c129c554`.
- Source/test baseline remains Build #454 commit `b6a1d1886cef46f61c5eb02f2d3e0b0621f4f4bf`; it is not the documentation HEAD.
- GitHub API does not expose the local working tree; local clean/dirty state remains UNKNOWN.

**Documentation changes**
- `docs/engineering/ROADMAP.md` header corrected from stale snapshot `3a73e24de4f24c64f2225dc042b0efca92ec0ee0` to verified live pointer `0615bbd9bce115e3f3a0f2368032bc10c129c554` (the pointer immediately before the correction commit).
- Added an equal-weight, measurement-only decomposition of the existing acceptance scope into independent units for R1–R8, including evidence levels and limitations.
- Recorded per-workstream progress and the overall index; no workstream, subtrack, or product scope was added.
- Five owner-accepted CLOSED/LOCKED groups remain unchanged. MCP OAuth and Multi-Search Engine Build #287 acceptance were not reopened.

**Acceptance mapping and measurement (2026-12-11)**
- R1: 5 units — target identity/config; Release/signing/artifact; ELF/ARMv7 CI; latest-source native API 27 runtime; latest-source install-over/data preservation.
- R2: 5 units — migration integrity; conversation/node preservation; DB/index/DAO behavior; backup archive/snapshot; restore/rollback/credential protection.
- R3: 5 units — ingestion/chunk/embedding; scope isolation; revision/reconciliation/lifecycle; lexical retrieval; semantic/hybrid retrieval.
- R4: 5 units — local conversation search; external provider search; aggregation/ranking; citation creation/export; citation tap/navigation/provenance E2E.
- R5: 5 units — AgentLoop lifecycle; permission/approval/resumption; cancellation/retry; persistence/recovery; execution-surface integration.
- R6: 5 units — provider/model resolution; capability/modality; request-mode/endpoint routing; cross-provider fallback policy; usage attribution.
- R7: 5 units — MCP schema/transport/session; discovery/trust/approval; non-OAuth policy; A2A implementation evidence; cross-server tool-name collision.
- R8: 4 units — product Workflow Engine presence investigation; multi-step orchestration; workflow state persistence/resumption; product integration/acceptance.
- Unit weights are equal within each workstream; workstream weights are equal in the overall index. Evidence levels are 0/25/50/75/100 under ROADMAP methodology.
- Result: R1 65%, R2 75%, R3 70%, R4 60%, R5 60%, R6 50%, R7 50%, R8 6.25%; overall index 54.53%. 0/8 workstreams are DONE/CLOSED. The index is not product readiness or code-completion percentage.
- Important limits: API 28 x86 with ARMv7 translation is not native API 27/ARMv7 evidence. Build #436 physical install-over evidence is not reassigned to Build #454. R8 remains NOT VERIFIED; no Workflow Engine product implementation was identified. MCP OAuth remains CLOSED/LOCKED.

**Validation and disposition**
- Documentation-only change. No application source, tests, workflows, signing configuration, secrets, or APK artifacts changed or were run.
- No APK needs to be installed: **TIDAK ADA APK YANG PERLU DIPASANG**.
- No Samsung/Termux build, compile, dependency installation, or heavy test activity requested or performed.
- Next: refine evidence links only where current source/CI records support it; investigate remaining gaps within existing R1–R8 scope. Do not infer missing functionality or add implementation without concrete product need and acceptance evidence.


## 2026-12-11 checkpoint — evidence strengthening R1/R4/R5/R6/R7/R8

**Repository/source**
- Branch: `armv7/mainline`.
- HEAD after ROADMAP evidence update: `6014ded7aa10ec27304d59b6b6e24abaee991d3e`.
- Source/test baseline: Build #454 `b6a1d1886cef46f61c5eb02f2d3e0b0621f4f4bf`.
- Build #454 workflow `48806750367` is SUCCESS; job `build-armv7a` and all 61 steps succeeded. Unit-test step, API 28 instrumentation, Release APK, ELF validation, signature/certificate checks, artifact upload, and signing cleanup succeeded.
- Local working-tree state remains UNKNOWN via GitHub API.

**Newly verified source/test evidence**
- **R1:** `app/build.gradle.kts` on #454 confirms package `me.rerere.rikkahub`, minSdk 27, ABI `armeabi-v7a`, versionCode 197, versionName 3.3.0. CI instrumentation explicitly uses API 28 x86 with ARMv7 translation. No native API 27/ARMv7 device evidence on #454; physical install-over evidence remains #436 only.
- **R4:** `SearchTools` adds six-character result IDs while preserving source URLs; Markdown citation parsing recognizes `[citation,domain](id)`; `ChatMessage` resolves the clicked ID against executed `search_web` output and opens the matching URL. URL citation annotations also render and export separately. No one test proves provider → tool → conversation → markdown → tap → navigation/provenance as a complete E2E chain. Citation tap implementation unit moved 25% → 50%.
- **R5:** `ChatVM` forwards approval to `ChatService`; ChatService updates approval state, flushes session state, and resumes generation only when pending approvals are resolved. `ConversationSession` serializes flushes and persists partial output on failed/cancelled generation. `ConversationSessionTest` includes failed-stream partial persistence and cancelled-generation persistence; Build #454 app unit-test task passed. Persistence/recovery unit moved 50% → 75%. Whole-surface E2E remains outstanding. Phone Use requires API 30+, not API 27.
- **R6:** inspected direct paths include ChatRequestFactory chat/compression, TranslationHandler (streaming and Qwen MT non-streaming), OcrTransformer (IMAGE preflight + cancellation propagation), and KnowledgeEmbeddingService (EMBEDDING capability, direct embedding calls, OpenAI-compatible selection). Knowledge embedding is not wrapped by the text UsageRecorder. Repository-wide direct-call graph remains incomplete; no generic unified router or automatic cross-provider fallback is established.
- **R7:** `McpManager` enumerates active server tools with display names; `ChatToolFactory` constructs `mcp__{serverName}__{tool.name}` and does not enforce uniqueness of the combined name; MCP config model has no unique-name invariant; edit UI validates characters/nonblank, while JSON import filters duplicate server names only during import. `AgentLoop.findTool` returns the first matching tool. **Conditional collision risk confirmed:** two active servers with the same display name and same remote tool name collide; actual owner configuration collision is UNKNOWN. No resolver/test found. No patch was made because renaming persisted tool identities could affect pending approval/resumption compatibility. A2A path absent from the 2,392-entry recursive tree, but this is not conclusive proof of protocol absence. MCP OAuth stays CLOSED/LOCKED.
- **R8:** ROADMAP's product definition is generic multi-step Workflow Engine; no concrete user use case/acceptance semantics (trigger, steps, I/O, human approval, persistence/recovery, success criteria) are defined. No product workflow implementation identified in source #454. Keep NOT VERIFIED; no implementation until CHIEF decides the product need.
- **R2:** no explicit ROADMAP acceptance for cross-device Keystore transfer/decryption; do not add scope.
- **R3:** scope/SQL/repository tests exist, but API 28 x86 translation is not native API 27/ARMv7 device evidence.

**Progress remeasurement**
- R1 65%, R2 75%, R3 70%, R4 65%, R5 65%, R6 50%, R7 50%, R8 6.25%.
- Overall index: **55.78%**, up from 54.53%. Only R4 citation-chain implementation (25→50) and R5 session persistence/recovery (50→75) changed because of newly verified evidence.
- 0/8 workstreams DONE/CLOSED. The index remains evidence progress, not product readiness.
- No CLOSED/LOCKED acceptance reopened.

**Changes and validation**
- ROADMAP documentation commit: `6014ded7aa10ec27304d59b6b6e24abaee991d3e` (`[skip ci]`).
- Handoff is being synchronized in the following documentation-only commit.
- No source patch, new test, workflow run, build, signing change, or APK artifact.
- APK status: **TIDAK ADA APK YANG PERLU DIPASANG**.
- No Samsung/Termux build, compile, dependency installation, or heavy test activity.


## 2026-12-12 checkpoint — R8 architecture approved and acceptance finalized

**Repository**
- Repository: mafadzanharitz-max/rikkahub.
- Branch: armv7/mainline.
- ROADMAP documentation commit: 7c945908a91b49d8ee47024a131cf100960f371f.
- This is the verified branch update created in this checkpoint. The pre-update live HEAD could not be extracted from the compare response; it remains BELUM DIKETAHUI.
- Source/test baseline remains Build #454: b6a1d1886cef46f61c5eb02f2d3e0b0621f4f4bf.
- Local working tree status is BELUM DIKETAHUI; GitHub API does not expose Papah's local working tree.

**Decision and R8 scope**
- CHIEF 😎 approved the Workflow Orchestrator architecture on 2026-12-12.
- ROADMAP now records a separate orchestrator using AgentLoop as execution engine; bounded sequential execution and conditional branching; seven step types; workflow/step states; persistence and recovery; approval binding; side-effect/idempotency safeguards; and user-visible plan/progress/history.
- Nine equal-weight R8 acceptance units are recorded in ROADMAP: goal decomposition; ordered orchestration; I/O validation; condition/evaluation; approval/control; persistence/recovery; side-effect safety; integration through existing R2–R7 contracts; final result/history.
- Scope remains exactly R1–R8. No parallel execution, unbounded loops, arbitrary code execution, new workstream, or reopening of CLOSED/LOCKED groups.

**Changes actually made**
- Updated docs/engineering/ROADMAP.md: R8 status changed from NOT VERIFIED to IN PROGRESS; approved architecture and nine acceptance units added; previous R8 measurement superseded.
- This handoff entry records the decision and evidence. No application source or test files changed.

**Progress measurement (2026-12-12)**
- R1 65% | R2 75% | R3 70% | R4 65% | R5 65% | R6 50% | R7 50% | R8 25%.
- Overall simple mean: 58.13%.
- R8's nine units are each 25%: design/integration boundaries are documented, but implementation, integration tests, and acceptance are not claimed.
- Previous R8 four-unit 6.25% figure is historical and superseded by the approved acceptance decomposition.
- 0/8 workstreams DONE/CLOSED. No R1–R7 values changed; no new test/build evidence was introduced.

**Validation and APK**
- Documentation-only change; no tests, workflow, build, source, signing, secret, or artifact were run or changed.
- APK status: TIDAK PERLU DIPASANG — TIDAK ADA APK YANG PERLU DIPASANG.
- No build, compile, dependency installation, or heavy test was requested from Papah's Samsung Android 8.1/Termux.

**Next action**
- Inspect current R2 persistence and R5 AgentLoop interfaces/callers before designing concrete contracts/state transitions in source.
- Then implement the smallest coherent R8 slice, add relevant remote tests, inspect diff, and validate remotely. Do not infer APIs or persistency schema before source inspection; do not touch signing/package identity or CLOSED/LOCKED work.


## 2026-12-12 — R2/R5 source audit for first R8 implementation boundary

**Audited source revision:** branch armv7/mainline at 3dc34f56f7c529cc02d3fc37cf0ba927ace3351e (source files are unchanged from the documented Build #454 source baseline b6a1d1886cef46f61c5eb02f2d3e0b0621f4f4bf). This audit is read-only.

**R2 — facts from source**
- Room AppDatabase is schema version 38. It registers existing entities and DAOs; AppDatabaseFactory wires explicit migrations through Migration_37_38.
- Conversation state is persisted in ConversationEntity plus MessageNodeEntity. ConversationRepository.insertConversation/updateConversation wrap the conversation row and message-node writes in Room transactions. updateConversation also preserves unreadable message-node rows before replacing readable nodes.
- ConversationRepository exposes conversation-centric persistence; no generic workflow-definition/run/step DAO or entity appeared in the inspected source tree.
- Existing migration chain has no 38→39 migration. A workflow persistence table therefore requires a deliberate Room schema change and migration (not reuse of conversation message nodes as an opaque workflow store).
- The repository's database backup/restore and schema validation paths still need inspection before defining the migration and export/restore behavior.

**R5 — facts from source**
- AgentRequest is a single agent run over a message history, tool list, provider and retry policy. runAgent emits MessageUpdated, Retrying, and a terminal Finished reason.
- AgentFinishReason supports Completed, AwaitingApproval, Paused, and StepLimitReached. AgentLoop executes tool calls sequentially; any pending approval pauses the current run. Re-running with the updated assistant message resumes the pending tool flow.
- AgentHooks provides prepareStep, previewStep, finishStep, pendingParts, and shouldPause. ChatRequestFactory.createAgent builds provider/tool context from the current Conversation and creates hooks; it is the existing provider/agent integration boundary.
- ChatService.runTurn streams AgentEvents into ConversationSession and persists the final/partial state via ConversationSession.finishGeneration.
- ConversationSession is an in-memory runtime coordinator. Its ConversationStore flushes Conversation state through ConversationRepository. It owns generation jobs, cancellation, inbox, approval wait state and lifecycle; ConversationSessionManager owns the runtime registry and idle eviction.
- ChatService.handleToolApproval writes the tool approval decision into the existing assistant message, flushes it, and resumes runTurn only after all pending tool calls have been handled.
- Current tool approval is tied to a UIMessage toolCallId and ToolApprovalState; it is not a persisted workflow-level approval bound to a workflow run, step, and immutable parameter digest.

**Engineering implications (inference; not implementation claims)**
1. Keep Workflow Orchestrator as a separate R8 domain/service. Do not turn ConversationSession into the workflow persistence model and do not embed workflow state in message-node JSON.
2. R2 first implementation likely needs dedicated Room entities/DAOs for workflow definition/version, workflow run, and step execution/attempt, with foreign keys/indexes and transactional state transitions. Exact schema is not finalized until backup/restore and migration validation are audited.
3. R8 should invoke existing Agent Runtime through ChatRequestFactory/AgentRequest boundary or a narrowly extracted execution facade; avoid directly constructing a second provider/tool stack. The exact public seam must be designed after reviewing ChatRequestFactory callsites, tool construction constraints, and current ChatService lifecycle.
4. Existing AgentLoop approval can pause/resume a single tool call, but R8 still needs its own approval envelope (run ID, step ID, parameter digest, decision, actor/time) and must validate that the pending step has not changed before forwarding the decision to the runtime.
5. Never automatically retry a Tool Task after process death merely because the persisted step is RUNNING. Existing AgentLoop tool execution may perform external side effects; an ambiguous outcome must enter reconciliation unless the tool provides a safe idempotency contract or evidence the operation did not occur.
6. Do not claim process-death recovery yet: ConversationSession jobs and registry are process-local. Workflow recovery must be driven from durable run/step records and reconcile any interrupted RUNNING step before scheduling further work.

**Next audit before source changes**
- Inspect DatabaseBackup, staged restore validation, schema JSON generation/verification, migration test conventions and CI test selection.
- Inspect ChatRequestFactory and ChatToolFactory callers/constructors to determine the safest reusable execution boundary and whether workflow execution can be scoped without changing normal chat behavior.
- Then finalize a minimal schema and state-transition contract. No production source patch is justified until these compatibility and side-effect boundaries are understood.

**Validation/status:** source inspection only. No code, schema, tests, workflow, build, signing, secrets, or APK changed. No APK needs installation: TIDAK ADA APK YANG PERLU DIPASANG. R1–R7 progress unchanged; R8 remains 25% (design evidence only).


## 2026-12-12 — R8 persistence and execution-boundary follow-up audit

**Additional source facts at the same source revision**
- DatabaseBackup uses a consistent VACUUM INTO snapshot and validates staged SQLite integrity; PendingRestore stages files, journals installation, rolls back interrupted restore, and installs the database before consumers start.
- AppDatabaseFactory is shared by the app and staged backup validation. It wires explicit migrations through 37→38; BackupManager tests construct the actual AppDatabase through this factory.
- AppDatabase schema is version 38. Adding workflow tables must update Room entities/DAOs, schema export (including version 39 JSON), and explicit 38→39 migration wiring. It must be validated through staged backup/restore paths as well as direct migration tests; no migration or backup change has been made.
- ChatToolFactory creates the full context-bound tool set (local tools, search, workspace, skills, MCP and other tools) for a conversation, including approval-aware execution wrappers. It depends on Assistant, Settings, conversation ID, workspace and repositories; constructing this separately for workflows would risk divergence in permissions, tool identities and approvals.
- ChatRequestFactory.createContext resolves assistant/model/provider and tools from a Conversation. createAgent wraps the selected provider with UsageRecorder and UsageTag(UsageSource.CHAT, assistantId, conversationId), then creates the AgentRequest/AgentHooks pair. It currently assumes chat usage attribution and conversation context.
- AgentRequest/AgentHooks/AgentEvent are a reusable runtime API, but createAgent's existing request factory is specifically chat-scoped. Reusing runAgent directly would require a safe way to preserve provider selection, permissions, transformations, UsageRecorder attribution and side-effect controls. No new provider/tool construction path should be introduced casually.

**Updated implementation boundary (design conclusion)**
- The first vertical slice should be persistence/state-machine foundation only: workflow definition/version and workflow run/step records with explicit ownership and status invariants; no AI/provider/tool execution in the first patch.
- Keep workflow execution out of ConversationSession's generation-job slot. A workflow may invoke chat/Agent Runtime, but its durable run lifecycle must survive session eviction and process death independently.
- A workflow step record needs an explicit execution-attempt identity and persisted outcome boundary. For non-idempotent Tool Tasks, RUNNING after process restart is ambiguous and must transition to reconciliation-required rather than automatic re-execution.
- A later integration slice must introduce a narrow R5 execution facade that reuses existing provider/tool assembly and transformations while allowing non-chat usage attribution and workflow-scoped approval. Whether to refactor ChatRequestFactory or add a shared factory remains unresolved until all callsites and behavior tests are examined.
- Do not add Workflow tables to the existing conversation message-node JSON, and do not persist transient Coroutine Job/session objects.

**Next source-level work**
1. Inspect backup archive entry validation and schema migration test fixtures to define compatibility tests for 38→39.
2. Inspect every ChatRequestFactory.createContext/createAgent callsite and relevant ChatToolFactory tests to determine a shared R5 execution facade without changing chat behavior.
3. Define state transition invariants and transaction boundaries for the workflow tables; then implement only the persistence foundation and its migration/restore tests.


## 2026-12-12 — R8 backup, migration-fixture and R5 callsite audit

**Repository/source evidence**
- Live branch remains `armv7/mainline`; HEAD at audit start: `035c979dab4af00ce0a6c6c2c04190fef634131c`. The commit is documentation-only and source baseline remains unchanged. Local working tree is not observable through GitHub.
- Backup archive extraction enforces a 2 GiB archive limit, 100,000-entry cap, 4 GiB per-entry expanded limit and 8 GiB total expanded limit. Streamed byte counts are authoritative; selected duplicate entries are rejected; attachment paths are constrained by allowed folder/depth and canonical-path checks. WAL without its database is rejected; SHM is ignored/rebuilt. Unknown or unselected entries are skipped rather than extracted.
- A staged database is normalized and opened with the same `AppDatabaseFactory`/Requery SQLite stack used by the app, allowing current Room migrations and FTS extensions to be applied before restore publication. `BackupManagerTest.unsupportedSchemaIsRejectedBeforePublishing` verifies a future schema is rejected while the live database remains unchanged. `DatabaseBackupTest` covers WAL normalization, consistent snapshots with FTS tables, and corrupt database rejection. `PendingRestoreTest` covers journal failure, rollback, interruption/resume and path traversal. `BackupArchiveLimitTest` covers exact/oversized stream and output limits.
- `AppDatabase` is version 38. `AppDatabaseFactory` registers explicit migrations through `Migration_37_38`. Migration instrumentation conventions include `MigrationTestHelper` with `RequerySQLiteOpenHelperFactory` for migrations involving the app SQLite stack; older tests also use FrameworkSQLiteOpenHelperFactory. Robolectric Room tests explicitly target SDK 27. The tracked Room schema directory currently contains JSON versions 1–34 only; no committed 35–38 JSON was present in this branch tree. However, `app/build.gradle.kts` sets KSP `room.schemaLocation` to `app/schemas` and adds that directory as androidTest assets, so CI may generate the current schema during compilation. The actual generated schema 38 asset and task ordering remain to be verified in CI; do not assume either presence or absence at test runtime.
- CI runs app/unit tests in the regular job. Android instrumentation (`:app:connectedGithubDebugAndroidTest`) is conditional on workflow_dispatch input `run_r2_instrumentation` or a push commit message containing `[r2-instrumentation]`. Diagnostics upload includes `app/schemas/**/*.json`. A 38→39 migration must therefore be explicitly covered by the instrumentation path or an equivalent verified migration test; a passing unit-only run is not sufficient evidence for Room migration/restore acceptance.

**R5 source callsites and tests**
- In the inspected app source, `ChatRequestFactory` is injected into `ChatService`. `ChatService` calls `createContext` for the normal turn and compression-summary path, and calls `createAgent` in the normal run loop. No separate workflow caller was found. Repository-wide symbol search was not available through the connected code-search endpoint, so this is a source-tree inspection result, not a claim that every possible generated/reflection reference was exhaustively ruled out.
- `createContext` resolves assistant/model/provider from the active `Conversation`, carries conversation system prompt/workspace/cwd, loads memory, and builds the complete conversation-bound tool set through `ChatToolFactory`.
- `createAgent` constructs `AgentRequest`, wraps the provider with `UsageRecorder` tagged as `UsageSource.CHAT` plus assistant/conversation IDs, and supplies hooks for input preparation, output transformations, pending notices and pause-after-tools. A workflow facade cannot simply call this factory unchanged because attribution and approval scope are chat-specific.
- `ChatToolFactory` builds local, search, memory, conversation-reference, workspace, skills and MCP tools from assistant/settings/conversation context. MCP tool wrappers preserve server identity and approval-aware execution. No dedicated `ChatRequestFactoryTest` or `ChatToolFactoryTest` source file is present in the inspected app test tree; existing tests cover AgentLoop and ConversationSession behavior, not the complete factory contract.

**Implementation consequences**
1. Backup/restore already validates the staged database through the production factory before publishing it. Add a regression proving new workflow tables survive snapshot/restore and remain queryable after migration; do not alter archive format or restore transaction logic unless that test exposes a real defect.
2. Before writing migration tests, inspect CI-generated `app/schemas/38.json` from a relevant run or confirm KSP/asset task ordering. Prefer the Requery migration helper for the new Room schema path. Include direct 38→39 migration validation, schema validation, staged backup/restore round-trip and existing-data preservation.
3. Keep the first R8 patch persistence/state-machine only. It must not depend on `ChatRequestFactory` or `ChatToolFactory` yet.
4. For later R5 integration, extract a narrow shared execution boundary that reuses provider resolution, tool permissions/approval wrappers, transformations and usage recording while accepting workflow run/step attribution. Add explicit factory contract tests before changing the normal chat path.
5. No source, schema, tests, workflow, build, signing, secrets or APK were changed/run during this audit. R1–R7 remain unchanged; R8 remains 25% (design evidence only). No APK needs installation: **TIDAK ADA APK YANG PERLU DIPASANG**.


## 2026-12-12 — R8 schema-export evidence and persistence invariants

**New CI evidence (Build #454, run 48806750367, source `b6a1d1886cef46f61c5eb02f2d3e0b0621f4f4bf`)**
- Run #454 completed successfully. Its job confirms the Android instrumentation step `:app:connectedGithubDebugAndroidTest` ran and succeeded on the API 28 x86 emulator with ARMv7 translation; this is not native API 27 device acceptance.
- Downloaded the exact `armv7a-unit-test-diagnostics` artifact (ID 16533723560, SHA-256 `9468d17a3e43a5df093491dd510b1be10f30dec424bb107a6d7ae846f01b1ffb`). It contains Room schema JSON only through version 34; its version-34 identity hash is `4c94f9b43fb6614c97afcc5e53648650`. It contains no versions 35–38.
- Job logs show `:app:kspGithubDebugKotlin` and `:app:kspGithubReleaseKotlin` both reported `FROM-CACHE`. Diagnostics are uploaded before the separate `assembleGithubRelease` invocation. Therefore Build #454 does not prove a generated schema-38 JSON was exported or captured. The schema export must not be treated as verified from the green workflow alone.
- Source confirms `AppDatabase.version = 38`; migrations 34→35, 35→36, 36→37 and 37→38 are manual and registered by `AppDatabaseFactory`. `Migration_34_35.kt` explicitly documents that the historical Room 35 snapshot is absent. This explains why the tracked schema chain intentionally has a gap; do not fabricate schema35–38 files.
- Existing tests include Robolectric API 27 tests that exercise migration methods against an in-memory current AppDatabase, and instrumentation backup tests that create/validate real AppDatabase instances through AppDatabaseFactory. These patterns do not by themselves prove a full on-disk 38→39 migration from a genuine version-38 database.
- CI step order: unit tests → conditional API28 instrumentation → upload diagnostics → release APK KSP/build. Instrumentation is enabled by workflow_dispatch input `run_r2_instrumentation` or push commit message marker `[r2-instrumentation]`. A future schema migration test must be explicit and must not infer success from an APK build.

**Persistence contract proposal for the first R8 slice (within CHIEF-approved R8 scope)**
- Workflow definitions are immutable by version. A run references the exact `(workflow_id, definition_version)`; editing a definition creates a new version and cannot mutate a running run's plan.
- A run has one authoritative status. A step execution belongs to exactly one run and has a stable step key unique within that run. Step ordering and dependency declarations remain in the immutable definition payload; execution rows store the resolved step identity and durable execution state.
- Every execution attempt is append-only and has a unique attempt number within its step. Retrying creates a new attempt; it never overwrites the prior attempt's inputs, output, error or timestamps.
- Every state transition, approval request/decision, and terminal result is committed in the same Room transaction as the affected run/step/attempt row updates and an append-only event/history row. A failed transaction must leave both current state and history unchanged.
- Approval is immutable and bound to run ID, step key/ID, attempt ID, and a canonical parameter digest. Any parameter change creates a new approval request; an earlier approval cannot authorize changed parameters.
- Process recovery inspects persisted RUNNING attempts before scheduling work. A step with an unresolved external side effect is not automatically re-executed. Record an explicit unknown outcome/reconciliation marker, pause automatic progression, and require reconciliation evidence before a retry.
- Cancellation and pause are durable state transitions. They do not erase attempts or event history. Terminal workflow states cannot silently return to RUNNING; a retry/re-execution must be represented by a new run or an explicitly permitted new attempt under the approved transition rules.
- Foreign keys use RESTRICT/NO ACTION for immutable definition versions and CASCADE only where deleting an owning workflow/run is explicitly allowed by product policy. No destructive delete API is included in the first slice until retention/ownership policy is defined.
- The proposed relational minimum is versioned definition, run, step execution, attempt, approval and event/history records. Exact column types, indexes, deletion policy, and whether definition version is composite-key or a separate row ID remain implementation details to validate against Room conventions before coding.

**Disposition**
- No source/schema/test/workflow/build/signing/secrets/APK changes were made in this follow-up. The artifact was inspected read-only.
- R8 remains 25%; the schema-export gap is a validation constraint, not implementation progress. R1–R7 remain unchanged.
- Next: implement the persistence schema only after selecting a migration-test strategy that starts from the checked-in version-34 snapshot plus verified 34→38 migrations, or otherwise obtains a genuine version-38 fixture. Add an explicit CI assertion for the generated current Room schema so cache behavior cannot silently omit the schema artifact. Keep the first patch free of Agent Runtime execution.


## 2026-12-13 — R8 persistence foundation and Build #466 verification

**Repository**
- Official branch: `armv7/mainline`.
- Application source HEAD: `0c71632a0573a8b88e6a84418a9481afe576eaa2`.
- Source commit: [0c71632a](https://github.com/mafadzanharitz-max/rikkahub/commit/0c71632a0573a8b88e6a84418a9481afe576eaa2).
- Documentation synchronization commit: `ba892f57c540f7e1aa5a46b6c387afbb68fd6973` (ROADMAP only; `[skip ci]`).
- Local working tree is not observable through GitHub and remains **BELUM DIKETAHUI**.

**R8 implementation verified**
- AppDatabase is now schema version 39; explicit migration 38→39 is registered.
- Six Room entities and a dedicated WorkflowDAO exist: definition/version, run, step execution, attempt, approval, and event/history.
- Current DAO is limited to inserts and reads. It does not yet expose conditional transitions or atomic transition+event transactions.
- No orchestrator, process recovery, reconciliation, Agent Runtime integration, or workflow UI exists in this source revision.
- `Migration_38_39_Test.migratesCheckedInSchema34Through39AndPreservesExistingData` exercises the checked-in schema-34 fixture through migrations 34→39 with Requery SQLite, checks preservation of a legacy conversation row, validates all six tables and inserts linked sample rows. It does not test recovery, backup round-trip, transactional state transitions, or side-effect reconciliation.

**Build #466 evidence**
- Workflow run: [49060974331](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49060974331).
- Source SHA exactly matches `0c71632a0573a8b88e6a84418a9481afe576eaa2`; conclusion SUCCESS.
- Job `build-armv7a` completed successfully. Job steps confirm unit tests, API 28 x86 instrumentation with ARMv7 translation, Release APK assembly, ARMv7 ELF validation, signature/permanent-certificate verification, artifact upload, and temporary signing cleanup succeeded.
- Release artifact ID `16654585843`, SHA-256 `68de113f8a6ec68ec54b1ccc6f226ea0bb38d9b59d924b333f5ab4e8687437fb`, expiry 2026-12-16.
- Diagnostics artifact ID `16653764134`, SHA-256 `770cc5804f61e6d6f398070d53ca3db6baa2a42d46e92cd14b2ead2e281ba1cc`, expiry 2026-12-20.
- The API 28 x86 emulator with ARMv7 translation is not native ARMv7/API 27 or physical-device acceptance. Exact aggregate test counts were not independently extracted from diagnostics.

**Progress**
- R8 unit 6 (persistence/recovery) is 50%: storage schema/DAO/migration and migration-test implementation exist; process recovery and atomic state transitions are absent.
- R8 units 1–5 and 7–9 remain 25% each. R8 = 27.78%.
- R1 65% | R2 75% | R3 70% | R4 65% | R5 65% | R6 50% | R7 50% | R8 27.78%.
- Overall simple mean: 58.47%. This updates the 2026-12-12 baseline 58.13% using only the new R8 persistence implementation evidence. No R1–R7 value changed.
- No CLOSED / LOCKED acceptance was reopened.

**Changes made**
- Updated `docs/engineering/ROADMAP.md` to record Build #466, migration evidence, limitations, and the R8 unit measurement.
- Updated this handoff with the recovery checkpoint. No application source, test, workflow, signing, secret, or APK changed during this documentation synchronization.

**APK**
- Classification: **TIDAK PERLU DIPASANG**. TIDAK ADA APK YANG PERLU DIPASANG.
- No build, compile, dependency installation, or heavy testing was requested from Papah's Samsung Android 8.1/Termux.

**Next**
- Implement conditional run/step/attempt state transitions and append-only event recording in the same Room transaction, with regression tests for stale transitions and rollback.
- Keep execution out of AgentLoop/ChatService until the persistence transaction and recovery boundaries are proven. Do not reopen any CLOSED / LOCKED group.


## 2026-12-13 — R8 atomic conditional state transitions (CI pending)

**Repository/source**
- Official branch: `armv7/mainline`.
- R8 DAO implementation commit: `4f0139546b7cdd04e4e0424dc69507e61a192e69`.
- R8 instrumentation test commit: `981d389076d0057cbd959ba73477cbde104a9edd`.
- The compare from prior handoff HEAD `37a0e8afdbfea116c5ae1940801c022181790efd` to `armv7/mainline` reports exactly two commits ahead, zero behind, and only these two application files changed.
- Local working tree remains **BELUM DIKETAHUI**.

**Implemented**
- `WorkflowDAO` now has conditional compare-and-set SQL updates for run, step, and attempt status.
- Each public transition operation is annotated `@Transaction`: update is conditional on the expected current status, then the corresponding `workflow_event` row is appended in the same transaction. A stale expected status returns false without an event.
- Unknown status strings and same-state transitions are rejected. COMPLETED/CANCELLED runs, SUCCEEDED/SKIPPED/CANCELLED steps, and SUCCEEDED/FAILED/CANCELLED attempts cannot be transitioned again through these methods.
- Attempt terminal-state timestamps are required; nonterminal states reject a finish timestamp. `outcome_unknown` can only be set when the attempt transitions to FAILED. An unknown external outcome is retained as FAILED + outcome_unknown and is not automatically retried.
- No entity/schema/migration changes, workflow execution engine, scheduler, UI, AgentLoop integration, or recovery coordinator were added.

**Regression tests added**
- `WorkflowDAOTest` has four instrumentation tests:
  1. run compare-and-set, stale transition rejection, event append, and terminal run immutability;
  2. event foreign-key failure rolls back the preceding step status update;
  3. attempt transitions preserve unknown outcome and reject terminal mutation;
  4. invalid status and invalid terminal timestamp are rejected without events.
- These tests are written but **not yet confirmed executed**.

**CI**
- Push workflow run: [49085851810](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49085851810), source SHA `981d389076d0057cbd959ba73477cbde104a9edd`.
- Last live query: status `pending`, no jobs/check-runs returned yet. This is **not a pass or failure**. Do not start a duplicate run while the push run remains pending.
- No test/build result is claimed.

**Design boundary**
- The exact nonterminal transition graph, especially FAILED → resume/retry/reconciliation, is intentionally not encoded. The approved ROADMAP requires recovery to inspect the last outcome and reconcile ambiguous side effects; no coordinator/evidence contract exists yet. The current DAO provides conditional atomic persistence and terminal guards, not the complete workflow state machine.
- Do not claim process-death recovery or exactly-once external side effects.

**Progress and APK**
- No progress percentage changes: R8 remains 27.78%, overall remains 58.47%; current test run has no result yet.
- No acceptance CLOSED/LOCKED reopened.
- APK classification: **TIDAK PERLU DIPASANG** for this source-only persistence change. TIDAK ADA APK YANG PERLU DIPASANG.
- No local build/test or Samsung/Termux activity.

**Next**
- Wait for the existing push workflow run and inspect complete job logs, instrumentation XML/counts, and Release/ELF/signature steps.
- If tests fail, trace the exact failure before patching. If they pass, record the result and then specify the recovery/transition policy before implementing FAILED-state reconciliation.


## 2026-12-13 — R8 atomic transitions: Build #468 result and instrumentation follow-up

**Repository / CI evidence**
- Official branch: `armv7/mainline`; live branch HEAD before this checkpoint: `1fdd274c8d0801018926c9f225b27ba6d3feadf7` (documentation-only after source/test commit `981d389076d0057cbd959ba73477cbde104a9edd`).
- Workflow [#468 / 49085851810](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49085851810) completed SUCCESS on source SHA `981d389076d0057cbd959ba73477cbde104a9edd`.
- Unit-test task, Release APK assembly, ARMv7 ELF validation, optimized APK validation, permanent signature/certificate verification, artifact upload, and signing cleanup succeeded.
- **Important limitation:** `Run app Android instrumentation tests (API 28 ARMv7 translation)` was SKIPPED. The workflow condition requires either manual dispatch with `run_r2_instrumentation=true` or a push commit message containing `[r2-instrumentation]`. Therefore the four new `WorkflowDAOTest` instrumentation tests are still written but not confirmed executed. Green workflow status must not be represented as their pass.
- Release artifact ID `16664158645`, name `RikkaHub-3.3.0-ARMv7a-release`, SHA-256 `97b9d20c4d3d2b80ff9ef81b856a3bce57e45ba3f6e82f83f7999b213fb15836`, expires 2026-12-16.
- Diagnostics artifact ID `16664896703`, SHA-256 `17e204e7ccbab2a1bf9e35919c35adbb541614731e30b9c8c016e16ad5329116`, expires 2026-12-20.
- Workflow run used source commit `981d389...`; documentation HEAD is not the workflow source SHA. Local working tree remains **BELUM DIKETAHUI**.

**Follow-up action**
- Existing workflow provides a deliberate one-shot push marker `[r2-instrumentation]` to run the API 28 x86 / ARMv7-translation instrumentation suite. Use that existing mechanism for the next checkpoint rather than changing workflow conditions or adding a new workflow.
- This follow-up is intended to execute the new R8 DAO tests alongside the existing instrumentation suite. It remains API 28 x86 + ARMv7 translation, not native API 27/physical-device acceptance.
- After instrumentation is verified, define the explicit run/step/attempt transition graph and reconciliation evidence contract before adding FAILED-state resume/retry behavior. In particular, an attempt with `outcome_unknown=true` must not be retried until durable reconciliation proves the external side effect did not occur or an idempotency guarantee applies.
- No R8 progress change is justified by Build #468 because the relevant instrumentation tests were skipped. R8 remains 27.78%; overall remains 58.47%.
- APK classification: **TIDAK PERLU DIPASANG**. TIDAK ADA APK YANG PERLU DIPASANG. No local work on Papah's Samsung/Termux.



## 2026-12-13 — R8 instrumentation diagnosis, correction, and Build #473 checkpoint

**Repository**
- Official branch: `armv7/mainline`.
- Source HEAD used by latest Release Build #473: `724eca68e9739c0f749f740d990f819002627c79`.
- Latest verified branch HEAD before this source-audit handoff entry was appended: `006733d8d8fae230ea6aee3c74c553aca04e52cd` (documentation-only checkpoint after the Build #473 source baseline).
- Local working tree remains **BELUM DIKETAHUI**; GitHub branch state does not reveal Papah's local checkout.

**Build #469 — authoritative instrumentation diagnosis**
- Workflow [#469 / 49088044555](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49088044555) failed during Android instrumentation.
- Diagnostics XML contains 55 tests: 54 passed, 1 failed, 0 errors, 0 skipped.
- `WorkflowDAOTest` passed **4/4**. The single failure was `Migration_38_39_Test`: Room's migration helper could not find the checked-in schema-39 JSON asset.
- The repository contains the schema-34 fixture but no schema-39 JSON. The authoritative cause is the test fixture/helper's dependency on an unavailable schema asset. This is not evidence of a production migration failure.
- Discard the earlier duplicate-database-handle/data-loss hypothesis recorded in the prior handoff text; it was not the cause established by the #469 XML.

**Test-only migration correction**
- Commit `7552551e5936462817b521bc5414cc4df46a4efe` changes `Migration_38_39_Test.kt` to create the checked-in schema-34 database and run migrations 34→39 explicitly, avoiding the unavailable schema-39 JSON.
- This change is test-only: no production migration, Room entity/schema, DAO, signing, package ID, workflow configuration, or application behavior was changed.
- Build #470 run [49090013444](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49090013444) was associated with source SHA `7552551e5936462817b521bc5414cc4df46a4efe`, but its final status/result is **BELUM DIKETAHUI** in the available verified checkpoint. Do not claim pass or failure.
- Build #472 run [49090724009](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49090724009) was pending at the last recorded poll; its final result is also **BELUM DIKETAHUI**.

**Build #473 — latest verified Release**
- Workflow [#473 / 49105245763](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49105245763) completed SUCCESS on branch `armv7/mainline`, exact source SHA `724eca68e9739c0f749f740d990f819002627c79`.
- Unit-test task, ARMv7 ELF validator, Knowledge scope SQL, host SQLite migration tests, SQLite extension-loading guard, checked-in/generated source identity checks, Release APK assembly, optimized APK validation, signature/permanent-certificate verification, artifact upload, and signing cleanup succeeded.
- Android instrumentation API 28 + ARMv7 translation was **SKIPPED**. Therefore #473 does not validate the #7552551 migration-test correction by instrumentation.
- Release artifact ID `16673315418`, name `RikkaHub-3.3.0-ARMv7a-release`, size 15,313,215 bytes, archive SHA-256 `d2c3f55b4caf57c71f6c2f964979f584df2a82af6fc78e15aa864f83c9cbb8f6`, expiry 2026-12-16.
- The APK inside the archive is 16,213,439 bytes, SHA-256 `2b22e9989fb30f1e0006d4e3a698c10274ad13112524221aeb1f8a66902efc01`. It contains 13 native libraries, all under `lib/armeabi-v7a/`; each inspected library is ELF32 little-endian Machine ARM with Tag_CPU_arch v7.
- Build #473 signature log: APK Signature Scheme v2 = true; certificate SHA-256 `e03d78eb2eaffe01a278f6d755698065bea6030d7f7ca937ec556345de1b3987`.
- Build #285's successful signature-verification log reports the same certificate SHA-256. Build #285 is the device-validated baseline recorded in `final-acceptance-lock.md`; this proves CI signing-certificate continuity to that baseline. It is not an independent extraction from the APK currently installed on Papah's phone.
- No signing material, secrets, package ID, or keystore settings were changed.

**R8 implementation and measurement**
- Conditional atomic run/step/attempt transitions are implemented in commits `4f0139546b7cdd04e4e0424dc69507e61a192e69` and `981d389076d0057cbd959ba73477cbde104a9edd`.
- The four DAO tests passed 4/4 in #469 despite the separate migration-fixture failure. They cover conditional transitions, stale-state rejection, atomic event append/rollback, terminal guards, and attempt outcome handling.
- They do not establish process-death recovery, the complete transition graph, an orchestrator, Agent Runtime integration, or end-to-end side-effect reconciliation.
- The corrected nine-unit R8 measurement is 30.56%: units 6 (persistence/recovery) and 7 (side-effect safety) are 50% each; the other seven units remain 25% each. R1 65% | R2 75% | R3 70% | R4 65% | R5 65% | R6 50% | R7 50% | R8 30.56%. Overall simple mean: 58.82%. No other workstream was recalculated; 0/8 workstreams are DONE/CLOSED.
- The five groups in `final-acceptance-lock.md` remain CLOSED / LOCKED.

**APK and next step**
- Classification: **TIDAK PERLU DIPASANG** for this documentation/state-persistence checkpoint. TIDAK ADA APK YANG PERLU DIPASANG.
- Next R8 work must define recovery/reconciliation evidence and process-death handling before adding resume/retry behavior. The migration fixture correction still needs a successful instrumentation run on a later source commit; do not rerun blindly or infer it from #473.
- No build, compile, dependency installation, or heavy testing was requested from Papah's Samsung Android 8.1/Termux.

 
## 2026-12-13 — R8 DAO transition and recovery-boundary source audit

**Source examined**
- Application source baseline: Build #473 commit `724eca68e9739c0f749f740d990f819002627c79`.
- Recursive Git tree: 2,414 entries, not truncated. Workflow-named application paths are `WorkflowDAO.kt`, `WorkflowEntities.kt`, `WorkflowDAOTest.kt`, and `Migration_38_39.kt`. This filename/path inventory is not a proof that no related logic exists under differently named files.
- Source blob SHAs: `WorkflowDAO.kt` = `83efe9b95a2fc9b39df5e15673af560c0d64474f`; `WorkflowEntities.kt` = `cdcdd408b8864f5c38932be1bec1bb841eb7cbc9`; `WorkflowDAOTest.kt` = `cd27ebaca7c6db12eadee57e8fff566d8dd0a4f8`; `Migration_38_39.kt` = `1733d93ce18d407753bd0efff6a0e4777e05ac2f`.

**Verified implementation**
- The DAO has insert/read operations for definition, run, step, attempt, approval and event records.
- `transitionRunStatus`, `transitionStepStatus`, and `transitionAttemptStatus` use Room `@Transaction`: compare-and-set update first, then append the corresponding event. A stale expected status returns false without an event. A failed event insert rolls back the preceding status update.
- The status policy validates membership in the known status sets, rejects self-transitions, and prevents mutation from terminal source states. It deliberately does **not** define the complete non-terminal edge graph. Consequently, known but semantically premature transitions (for example, a run moving directly from DRAFT to COMPLETED) are not excluded by the current policy. This is a bounded implementation gap, not a claim that such a transition has occurred in product runtime.
- Run terminal guards are COMPLETED/CANCELLED; step terminal guards are SUCCEEDED/SKIPPED/CANCELLED; attempt terminal guards are SUCCEEDED/FAILED/CANCELLED.
- Attempt transition validation requires a finish timestamp exactly for terminal states and permits `outcome_unknown=true` only with FAILED. The attempt test verifies that this state is retained and cannot be moved back to RUNNING through the transition wrapper.
- The DAO also exposes the lower-level `updateRunStatusIfCurrent`, `updateStepStatusIfCurrent`, and `updateAttemptStatusIfCurrent` query methods as public interface methods. They can update status without the event append wrapper if called directly. The presence of possible bypass is a source-level fact; actual external callers have **not been exhaustively established**. Enforce the atomic event invariant at the DAO boundary before expanding runtime callers.
- The migration test at the current source creates the checked-in schema-34 fixture once, applies production migrations 34→39, checks preservation of the legacy conversation row and all six workflow tables, then inserts linked sample records. Build #473 skipped instrumentation, so this current test implementation has not yet been confirmed passing in a later instrumentation run.

**Unclosed recovery and orchestration boundaries**
- No workflow recovery coordinator, startup recovery query, orchestrator, scheduler, UI, or Agent Runtime integration is present in the workflow-named source paths inspected. This path inventory is preliminary, not a repository-wide symbol absence claim.
- There is no atomic API yet for creating a run with its resolved steps, starting an attempt together with its step/run transitions, or completing an attempt together with step/run aggregation.
- Approval records have insert/read access only; no transactional approval decision method currently binds decision state and event history.
- The schema has no dedicated idempotency-key or reconciliation-evidence fields. Arbitrary `input_json`/event payload may carry data, but no canonical format, integrity check, or enforcement is present.
- No query or policy recovers RUNNING attempts after process death. The current `outcome_unknown` marker is useful durable state but does not itself prove whether an external side effect occurred or authorize retry.
- `insertAttempt()` accepts a new attempt row subject to key/foreign-key constraints; it does not check whether the previous attempt is still `outcome_unknown`. Therefore the source currently prevents reopening the same terminal attempt, but does **not** enforce a retry barrier against creating a new attempt while the prior external outcome remains ambiguous. This is a source-level missing guard, not evidence that a runtime retry has occurred.
- Existing tests do not cover process restart, concurrent transition races, full transition-edge rejection, approval decision atomicity, multi-record lifecycle atomicity, or an end-to-end external side-effect reconciliation flow.

**Engineering disposition**
- Keep this within R8; no new workstream or separate backlog was created.
- Before adding an orchestrator, define and test the allowed transition edges and prohibit direct status mutation that bypasses event history.
- Define recovery conservatively: an attempt persisted as RUNNING when the process disappears must be treated as outcome-unknown unless the step contract proves no external side effect could have started. Do not automatically replay it.
- Reconciliation must record durable evidence and distinguish at least confirmed-applied, confirmed-not-applied, and unresolved outcomes. Confirmed-applied must reuse/recover the existing result rather than execute again; confirmed-not-applied may permit a new append-only attempt; unresolved remains blocked/paused. A retry must be a new attempt, not mutation of the prior attempt.
- Where the remote operation supports a documented idempotency key, persist and reuse the key according to that provider's contract. Without idempotency or authoritative reconciliation evidence, do not retry an ambiguous external action.
- Add instrumentation for process-death recovery, concurrent compare-and-set, invalid transition edges, approval/event atomicity, and multi-record rollback before connecting the Orchestrator to AgentLoop/tools. Do not claim exactly-once execution for arbitrary external services.
- No source patch, schema change, test, build, workflow, signing, or APK action was performed during this source audit. R1–R8 percentages remain unchanged from the 2026-12-13 checkpoint: R8 30.56%, overall 58.82%. No CLOSED / LOCKED group was reopened.


## 2026-12-13 — R8 DAO consumer and dependency-injection audit

**Repository state at audit start**
- Branch: `armv7/mainline`.
- HEAD: `522d74be1aa0dc9fac44e3ce4ae5b70555bf06e6`.
- Source baseline examined: Build #473 commit `724eca68e9739c0f749f740d990f819002627c79`.
- No source files or workflow files were changed in this audit.

**Verified dependency wiring**
- `AppDatabase` declares `abstract fun workflowDao(): WorkflowDAO`.
- `DataSourceModule.kt` registers Koin singletons for the existing DAOs (conversation, memory, media, workspace, translation, usage, etc.) but does **not** register `get<AppDatabase>().workflowDao()`.
- `RepositoryModule.kt` contains no WorkflowDAO repository binding; `AppModule.kt` contains no workflow service/coordinator binding.
- Thus there is no Koin-provided production consumer path for WorkflowDAO in the inspected application module wiring. This supports the conclusion that R8 remains a persistence foundation, not an integrated runtime. It does not prove that no direct/manual AppDatabase.workflowDao() call exists elsewhere in every source file.
- GitHub's code-search endpoint returned zero indexed hits for `workflowDao`, `transitionRunStatus`, and the low-level update method names. Because code-search indexing may not cover this non-default branch, zero hits are not treated as exhaustive source absence.

**DAO boundary findings**
- `WorkflowDAO` exposes three low-level conditional mutation query methods: `updateRunStatusIfCurrent`, `updateStepStatusIfCurrent`, and `updateAttemptStatusIfCurrent`.
- The `@Transaction` wrapper methods call those queries and append the corresponding event. If another caller invokes a low-level method directly, it can mutate status without the event append. No production caller has been confirmed; the bypass is an exposed API risk, not a demonstrated runtime defect.
- `insertAttempt()` does not check for a preceding `outcome_unknown` attempt. The current schema's unique (step_execution_id, attempt_number) constraint prevents duplicate attempt numbers but does not by itself prevent a new, higher-numbered attempt while the previous result remains ambiguous.
- `WorkflowApprovalEntity` has insert/read access, but no transactional decision method was found in the DAO.
- No recovery coordinator, startup recovery query, Orchestrator, scheduler, or Koin workflow runtime binding is present in the inspected DI modules.

**Next implementation boundary — do not bypass the evidence gates**
1. Complete a branch-aware source reference scan for direct `workflowDao()` calls and low-level mutator references before changing DAO visibility or shape. Default-branch code-search results are insufficient.
2. Define the allowed run/step/attempt transition edges and invalid-edge tests before wiring runtime callers.
3. Establish a single transaction boundary for starting/finishing attempts and updating step/run aggregates with event append. Avoid exposing standalone mutation queries to runtime consumers.
4. Define a durable reconciliation record/contract before retry policy. An interrupted RUNNING attempt must not be replayed merely because the app process restarted. Unknown external outcome stays blocked until authoritative evidence distinguishes applied, not-applied, or unresolved.
5. Add instrumentation for direct mutation prevention, invalid edges, concurrent compare-and-set, process-death recovery, and ambiguous-outcome retry barrier. The migration fixture correction from commit `7552551e5936462817b521bc5414cc4df46a4efe` also still needs a passing instrumentation run; Build #473 skipped instrumentation.
6. Only after those contracts and tests pass should R8 add the Koin DAO binding and a narrowly scoped repository/coordinator. Do not integrate AgentLoop/tools yet.

**Status and safety**
- This audit is investigation/design evidence only. No source implementation, migration/schema, tests, build, workflow, APK, signing, secrets, or package identity changed.
- R1–R8 remain at the latest measured baseline: R1 65%, R2 75%, R3 70%, R4 65%, R5 65%, R6 50%, R7 50%, R8 30.56%; overall 58.82%. Do not increase progress for this audit alone.
- Five formal acceptance groups remain CLOSED / LOCKED; none reopened.
- APK classification: **TIDAK PERLU DIPASANG**. TIDAK ADA APK YANG PERLU DIPASANG.
- No action was requested from Papah's Samsung device or Termux.


### Follow-up source-reference sample (same audit date)
- Inspected 18 additional candidate application source files covering repositories, database utilities, backup/restore, DI and web modules.
- Five inspected classes accept `AppDatabase` directly: `ConversationRepository`, `KnowledgeLifecycleCoordinatorImpl`, `KnowledgeRepository`, `MediaCreationRepository`, and `BackupManager`. None of these inspected files contains a `workflowDao()` call or a `WorkflowDAO` reference.
- The app source tree contains 509 Kotlin/Java files. An attempted full branch-aware scan exceeded the available GitHub tool-call limit before completion. Therefore a repository-wide exhaustive caller audit remains **BELUM DIKETAHUI**. Do not turn the 18-file sample into a claim of zero production callers.
- The current evidence still supports the narrower fact: no Koin DAO binding exists in `DataSourceModule.kt`; the sampled direct `AppDatabase` consumers do not access WorkflowDAO.


## 2026-12-14 — R8 WorkflowDAO instrumentation accepted (Builds #476–#477)

**Repository and source**
- Official branch: `armv7/mainline`.
- #476 source commit: `ae394c907d3d918ff87cb369e555d5722f850631`.
- #477 marker/source commit: `16b0883548d9fb770f4b842fd03e7ff6fad326e7`; marker commit changes no source files and contains `[r2-instrumentation]`.
- Documentation checkpoint is committed separately after both runs. Local working tree state is **BELUM DIKETAHUI** through GitHub API.

**Build #476 — Release gate**
- Run [#476 / 49185969249](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49185969249) completed **SUCCESS** on exact source `ae394c907d3d918ff87cb369e555d5722f850631`.
- Unit-test task, ARMv7 ELF validator, host Knowledge/SQLite checks, Release APK assembly with separate Room/KSP invocation, optimized APK validation, v2 signature/permanent-certificate verification, artifact upload, and temporary signing cleanup all succeeded.
- Android instrumentation was **SKIPPED** in #476 by design; its success is not claimed here.
- Release artifact ID `16707225050`, name `RikkaHub-3.3.0-ARMv7a-release`, size 15,315,872 bytes, archive SHA-256 `c8fae708f9f2ed149a0746438ba7d55a8f28c27950feb51fb23ad1266e21cda7`, expiry 2026-12-17.
- Diagnostics artifact ID `16706546838`, SHA-256 `5beb653c3e2f1d6acd05291e15302cdd15b19fe6d4b1e946f99ac0167e9c0a65`, expiry 2026-12-21.

**Build #477 — instrumentation confirmation**
- Run [#477 / 49187566115](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49187566115) completed **SUCCESS** on exact source `16b0883548d9fb770f4b842fd03e7ff6fad326e7`; elapsed time reported by CHIEF was 12m 16s.
- The existing marker condition executed `:app:connectedGithubDebugAndroidTest` on Android API 28 x86 with ARMv7 translation. This is not native physical ARMv7/API 27 acceptance.
- Diagnostics artifact ID `16706414867`, name `armv7a-unit-test-diagnostics`, size 804,157 bytes, archive SHA-256 `c9031f62e5f8040395b47a9a49715cdd5c6d6e9e2fdd312f462fdae0b49d2cf1`, expiry 2026-12-21.
- The extracted instrumentation XML `app/build/outputs/androidTest-results/connected/debug/flavors/github/TEST-r2-api28(AVD) - 9.xml` reports **59 tests, 0 failures, 0 errors, 0 skipped**. Its `WorkflowDAOTest` suite reports **8 tests, 0 failures, 0 errors, 0 skipped**:
  1. `approvalDecisionRequiresExactDigestAndIsSingleUse`
  2. `failedStepIsNotTerminalWhileRetryMayStillBePossible`
  3. `runTransitionIsCompareAndSetAndAppendsExactlyOneEvent`
  4. `invalidStatusAndInvalidAttemptCompletionAreRejectedWithoutEvents`
  5. `completionRequiresAllChildStepsToBeTerminal`
  6. `unknownOutcomeBlocksNewAttempt`
  7. `failedEventInsertRollsBackStepStatusUpdate`
  8. `attemptTransitionRecordsUnknownOutcomeAndKeepsTerminalAttemptImmutable`
- The same diagnostics archive confirms `SurrogateUtilsTest` **3/3 passed**, 0 failures/errors/skips.
- Release artifact ID `16706654360`, name `RikkaHub-3.3.0-ARMv7a-release`, size 15,315,983 bytes, archive digest `sha256:a2ac723db48255c8c56a34e51b6ea75e376f8a5aa008e30ca18663257681e574`, expiry 2026-12-17.

**R8 measurement — nine equal-weight acceptance units**
- Goal decomposition: **25%** — design accepted; planner implementation absent.
- Step orchestration: **25%** — orchestration implementation absent.
- Input/output contract: **25%** — step-level validation contract not implemented.
- Condition/evaluation: **25%** — evaluator not implemented.
- Approval and control: **50%** — atomic, digest-bound, single-use approval decision is implemented and instrumentation-tested; pause/resume/cancel and complete authorization integration remain unverified.
- Persistence and recovery: **50%** — Room persistence, atomic conditional state transitions, event append/rollback and DAO behavior are implemented and instrumentation-tested; process-death recovery remains absent/unverified.
- Side-effect safety: **50%** — ambiguous prior attempt blocks creation of another attempt and is instrumentation-tested; end-to-end external side-effect reconciliation and idempotency evidence remain absent.
- Existing-workstream integration: **25%** — product execution integration with R3–R7 is not implemented.
- Result and history: **50%** — append-only event persistence/query and atomic event behavior are implemented and instrumentation-tested; user-facing result/history UX remains absent.
- R8 = (5 × 25% + 4 × 50%) / 9 = **36.11%**. The passing tests raise implementation/test evidence only to 50% for the four affected units; they do not satisfy the full acceptance scope needed for 75%.
- R1 65% | R2 75% | R3 70% | R4 65% | R5 65% | R6 50% | R7 50% | **R8 36.11%**.
- Overall simple mean = (65 + 75 + 70 + 65 + 65 + 50 + 50 + 36.11) / 8 = **59.51%**. Previous baseline was R8 30.56%, overall 58.82%; increase is limited to the four R8 units documented above. R1–R7 are carried forward from the last verified measurement, not re-audited in this checkpoint.
- This is evidence progress, not product readiness. No workstream is DONE/CLOSED; all five formal CLOSED/LOCKED groups remain closed.

**APK and device boundary**
- #477 Release artifact exists and its Release gate succeeded; this checkpoint does not require installation.
- APK classification: **TIDAK PERLU DIPASANG**. TIDAK ADA APK YANG PERLU DIPASANG.
- API 28 x86 + ARMv7 translation does not prove native API 27/physical ARMv7 runtime. No build, compile, or heavy test is requested from Papah's Samsung/Termux.


## 2026-12-14 — R8 process-death recovery and reconciliation accepted (Build #484)

- Branch `armv7/mainline`; source HEAD `ddc0038e9ce06e9adbc020b85292fb30882f9445`; workflow [#484 / 49192898060](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49192898060) **SUCCESS**.
- Job `build-armv7a` succeeded, including unit tests, API 28 + ARMv7-translation instrumentation, Release APK assembly, ARMv7 ELF validation, optimized APK checks, permanent certificate verification, artifact upload, and cleanup.
- Instrumentation diagnostics: artifact `16709253814`; **63/63 passed**, 0 failures/errors/skips; `WorkflowDAOTest` **12/12 passed**. Release artifact `16710315135`, 15,315,838 bytes, archive SHA-256 `de1d543bd113c01fff1cf72bcd2ab87ea68850a34c129165c6a999bc9ad922db`.
- Verified new DAO behavior: interrupted RUNNING attempts are conservatively marked unknown and the run paused with ordered events; reconciliation requires non-empty evidence and atomically resolves the unknown outcome; retries are blocked while outcome is unknown and after a successful attempt; pause/resume edges are constrained.
- R8 nine-unit score: 25,25,25,25,75,75,75,25,50 = **44.44%**. R1–R7 carried forward: 65%,75%,70%,65%,65%,50%,50%. Overall **60.56%**. This does not establish the application startup runner or full production orchestrator; those remain unimplemented/unverified at this checkpoint.
- Emulator API 28 x86 + ARMv7 translation is not native physical ARMv7/API 27 acceptance. APK classification: **TIDAK PERLU DIPASANG**; TIDAK ADA APK YANG PERLU DIPASANG.
- The five CLOSED / LOCKED groups remain unchanged. No workstream is DONE/CLOSED.


## 2026-12-14 — R8 runtime foundation and Run #489 verification

**Source and CI evidence**
- Branch: `armv7/mainline`; validated source HEAD: `bf72ea778a2caacb8c4a60eb9e2f6d59bf956eea`.
- Run [#489 / 49197852579](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49197852579) completed **SUCCESS** (elapsed time reported by CHIEF: 21m 27s). Job `build-armv7a` succeeded.
- Job log confirms `:app:compileGithubDebugUnitTestKotlin` and `:app:connectedGithubDebugAndroidTest` both completed with `BUILD SUCCESSFUL`; Release APK creation, ARMv7 ELF validation, optimized APK verification, v2 signature/permanent certificate verification, artifact upload, and temporary signing cleanup succeeded.
- Diagnostics artifact `16711708733`, 807,983 bytes, digest `sha256:11331db1bea17b00641898eac924dd8a2c387886efc31f32fee7919a22d9588a`. Extracted unit-test XML totals **776 tests, 0 failures, 0 errors, 1 skipped**. `WorkflowContractsTest` is **4/4 passed**: exact JSON branch condition, duplicate step key rejection, non-object input rejection, and required output enforcement.
- Instrumentation XML: **63 tests, 0 failures, 0 errors, 0 skipped**. This is API 28 x86 with ARMv7 translation, not native physical ARMv7/API 27.
- Release artifact `16712018263`, `RikkaHub-3.3.0-ARMv7a-release`, 15,325,028 bytes, archive digest `sha256:16782e506d36916d2ffbcc036e1dbc15cd14bc6750f13766462dcc8f4a1175c0`, expires 2026-12-17.

**R8 nine-unit measurement**
- Goal decomposition: **25%** — plan/step contract exists, but a concrete goal-to-plan planner is absent.
- Step orchestration: **50%** — production orchestration source exists (persisted plan/run/steps, sequential execution, condition handling, attempt transitions and approval pause); end-to-end orchestration tests and concrete tool handlers are absent.
- Input/output contract: **50%** — JSON object validation and required output-key checks are implemented; four contract JVM tests pass, but runtime-level end-to-end contract coverage is absent.
- Condition/evaluation: **50%** — exact JSON condition evaluator is implemented and exercised by a passing JVM test; full branch execution integration test is absent.
- Approval and control: **75%** — digest-bound, single-use DAO decision and orchestration pause gate are implemented/tested at their current boundaries; decision bridge, resume-after-approval and complete cancellation/authorization lifecycle remain absent.
- Persistence and recovery: **75%** — DAO transactional recovery/reconciliation and startup runner source exist; #484 instrumented DAO recovery tests pass, but concrete reconciliation provider and full application/runtime recovery acceptance remain absent.
- Side-effect safety: **75%** — unknown outcome retry barrier and evidence-bound DAO reconciliation are implemented/tested; external tool/provider idempotency and authoritative reconciliation integration remain absent.
- Existing-workstream integration: **25%** — no concrete production registry binding R5 capabilities into workflow execution.
- Result and history: **50%** — persisted event history and query APIs exist; end-user workflow result/history surface remains absent.
- R8 = (25 + 50 + 50 + 50 + 75 + 75 + 75 + 25 + 50) / 9 = **52.78%**.
- R1 65% | R2 75% | R3 70% | R4 65% | R5 65% | R6 50% | R7 50% | **R8 52.78%**.
- Overall simple mean = (65 + 75 + 70 + 65 + 65 + 50 + 50 + 52.78) / 8 = **61.60%**. Prior verified baseline was R8 44.44%, overall 60.56% (#484). R1–R7 are carried forward and not re-audited here.
- Run #489 validates the current runtime source and tests; it does not establish the five requested concrete integrations or complete end-to-end workflow acceptance. No workstream is DONE/CLOSED; five formal CLOSED/LOCKED groups remain unchanged.

**Remaining R8 runtime boundary**
- Concrete `WorkflowGoalPlanner`, concrete R5 `WorkflowStepHandlerRegistry`, `resumeAfterApproval()` decision bridge, authoritative non-noop external reconciliation provider, and end-to-end JVM orchestration/crash-recovery tests remain **NOT IMPLEMENTED / NOT VERIFIED**.
- Do not replay unknown side effects. The current no-op reconciliation provider cannot establish an external outcome. Do not claim exactly-once behavior for arbitrary providers.

**APK and device boundary**
- APK classification: **TIDAK PERLU DIPASANG** for this remote verification/documentation checkpoint. TIDAK ADA APK YANG PERLU DIPASANG.
- No build, compile, dependency installation, or heavy testing is requested from Papah's Samsung Android 8.1/Termux.


## 2026-12-14 — Run #502 accepted; R8 runtime measurement reconciled

- Branch `armv7/mainline`, validated source HEAD `05e654b6f84dce66221eb2aeb4e75387ec03416c`.
- Run [#502 / 49329028082](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49329028082) **SUCCESS**. Diagnostics artifact `16775734745`; Release artifact `16780226295` (15,326,734 bytes; archive SHA-256 `e61c4209f5d83f156da3a632744d1536c6694b385e351b62f33392f722ef3106`).
- Instrumentation XML: **72/72 passed**, 0 failures/errors/skips; `WorkflowEngineE2ETest` 5/5; `WorkflowDAOTest` 16/16. App unit tests: 741 tests, 0 failures/errors, 1 skipped; `WorkflowGoalPlannerTest` 4/4; `WorkflowContractsTest` 11/11.
- Release APK creation, ARMv7 ELF validation, optimized APK validation, permanent signature/certificate verification, artifact upload and cleanup all passed. API 28 x86 + ARMv7 translation is not physical native ARMv7/API 27 acceptance.
- R8 units (equal weight): goal decomposition 75%; step orchestration 75%; input/output 75%; condition/evaluation 75%; approval/control 75%; persistence/recovery 75%; side-effect safety 75%; existing-workstream integration 50%; result/history 50%. R8 **69.44%**.
- R1 65% | R2 75% | R3 70% | R4 65% | R5 65% | R6 50% | R7 50% | R8 69.44%; overall index **63.68%**. Previous baseline R8 55.56%, overall 61.94%. R1–R7 carried forward, not re-audited.
- Result/history UX is the next R8 unit-9 implementation. R5 scoped registry and DI exist, but all real R3–R7 external execution combinations are not proven by deterministic E2E tests; therefore unit 8 remains 50%. No exactly-once claim for arbitrary external services.
- Five CLOSED / LOCKED groups remain untouched. APK classification: **TIDAK PERLU DIPASANG**; TIDAK ADA APK YANG PERLU DIPASANG.

### Permanent engineering rule added
- Added **Zero-Typo & Signature Verification Protocol** to `docs/engineering/skill.md` and `AGENTS.md`: inspect original definitions/callers before coding; explicit Koin `get<T>()` in production/test DI; explicit `: Unit` on JUnit4 `@Test` methods using `runBlocking`; no consecutive partial pushes; inspect diff and verify final HEAD/workflow.
- Documentation-only change; commit message includes `[skip ci]`; no APK build is required.


## 2026-12-15 — Run #507 accepted; R8 Result & History UX reconciled

- Branch `armv7/mainline`, source/test HEAD `456da6074d638d82fc956c7a19b431a30389451c`.
- Run [#507 / 49343904986](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49343904986) **SUCCESS** in 21m30s. Job `151846367554`; all 63 job steps successful.
- Diagnostics artifact `16786487589`, 851,404 bytes, SHA-256 `6c139352caac344d454ae44f1e734d8fb7ffbc2999a3a29a9e6a0eeb9a64f296`. XML audit: 232 unit-test suites, 1,517 tests, 0 failures, 0 errors, 2 skipped across modules; app aggregate 741 tests, 0 failures/errors, 1 skipped.
- Instrumentation XML: **74/74 passed**, 0 failures/errors/skips. `WorkflowHistoryPageTest` 1/1; `WorkflowEngineE2ETest` 5/5; `WorkflowDAOTest` 17/17.
- Release artifact `16788203446`, 15,337,014 bytes, archive SHA-256 `99f1fa73189c75169ce7433e1f3df924c034e54ff116fc6320d793b4a1a0e9aa`. Release creation, ELF ARMv7 validation, optimized APK checks, permanent signature verification, upload and cleanup succeeded. Emulator is API 28 x86 + ARMv7 translation, not physical API 27.
- R8 nine units: **75,75,75,75,75,75,75,50,75**; R8 = **72.22%**. R1 65% | R2 75% | R3 70% | R4 65% | R5 65% | R6 50% | R7 50% | R8 72.22%; overall index **64.03%**. Baseline #502: R8 69.44%, overall 63.68%; R1–R7 carried forward, not re-audited.
- Unit #9 reaches 75% because the DAO-backed Result & History UX and its loading/selection/detail/event/navigation behavior passed the API 28 Compose instrumentation test. It is not 100% because physical API 27/device acceptance remains unverified.
- Five formal CLOSED / LOCKED groups unchanged.
- Physical validation decision: current signed #507 Release is **WAJIB DIPASANG** when proceeding to the physical acceptance gate. First perform non-destructive install-over/startup and Workflow History/Result UI smoke checks; no clear data/uninstall/reset. For backup/restore, verify an export before any restore and never overwrite live data without a separately verified backup and explicit approval.
- Before enabling real external tool execution on device, prioritize R5 permission/approval consistency across ChatToolFactory, Skills, Workspace/local tools and other execution surfaces (R5 unit currently 50%). A limited UI/device smoke test can proceed with external tools disabled. R6 generic fallback and R7 A2A/tool-name collision remain independent unaccepted gaps.
- Documentation-only commit includes `[skip ci]`; no APK rebuild is expected.


## 2026-12-15 — R5 permission/approval consistency accepted (Build #509)

- Branch `armv7/mainline`; validated source/test HEAD `53ef7d01a0d5aac2ec0f9a0da3986f4da25088e8`.
- Run [#509 / 49372799213](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49372799213) completed **SUCCESS**; job `build-armv7a` ID `151949881856`, all 63 steps passed. Duration reported by CHIEF: 14m 28s.
- Downloaded diagnostics artifact `16799459852` (`armv7a-unit-test-diagnostics`, 835,900 bytes; SHA-256 `f70d67e86c3e3eb5bd341c21f2f1b5219f6969a84edb6b4303d6ce200907e969`). Parsed all XML: **1,522 unit tests, 0 failures, 0 errors, 2 skipped**; 233 unit-test XML files. Skips: `DeepSeekImporterTest` 1 and `PdfCorpusTest` 1.
- Focused suites: `AgentLoopTest` 27/27, `ClipboardToolTest` 3/3, `ConversationMessagesTest` 12/12. Instrumentation XML: **74/74 passed**, 0 failures/errors/skips; `WorkflowDAOTest` 17/17, `WorkflowEngineE2ETest` 5/5, `WorkflowHistoryPageTest` 1/1. Instrumentation ran on API 28 x86 + ARMv7 translation, not native API 27/physical ARMv7.
- Release artifact `16802086525`, `RikkaHub-3.3.0-ARMv7a-release`, 15,337,209 bytes, archive SHA-256 `69179c0e1f8c00a4302036bd9d9d6dce39f84ad45ba555f1256d3603b4a522ae`. Release creation, ELF validation, optimized APK validation, permanent signature verification, upload and cleanup steps succeeded.
- R5's five equal-weight units: AgentLoop lifecycle 75%; permission/approval/pause-resume consistency 75%; cancellation/retry 75%; persistence/recovery 75%; full execution-surface integration 50%. R5 = **70%**, up from 65%.
- Updated overall measurement: R1 65% | R2 75% | R3 70% | R4 65% | R5 70% | R6 50% | R7 50% | R8 72.22%; overall **64.65%**, up from 64.03%. Only the R5 permission/approval unit changed; other workstream scores were carried forward.
- Release #509 supersedes #507 as the latest source-matched signed candidate and is **WAJIB DIPASANG** for non-destructive install-over/startup/data-preservation and Workflow History/Result plus approval smoke checks on Samsung Galaxy J7 Prime API 27. No clear data, uninstall, reset, or clean install. No build/compile/heavy test on the phone.
- Next priorities for a later session: R6 generic cross-provider fallback (pre-output safety and correct usage attribution); R7 A2A protocol evidence and collision-safe cross-server tool naming (MCP OAuth remains CLOSED/LOCKED); R4 local conversation search E2E and its distinction from external web search.
- Five formal CLOSED / LOCKED groups remain unchanged; no workstream is DONE/CLOSED. This documentation checkpoint triggers no APK build.


## 2026-12-15 — R6 generic fallback acceptance evidence (Builds #510–#514)

- Branch `armv7/mainline`; source/test HEAD `a4bdcc37b3f713994e9a01b570e537bdc8a7c870`; documentation reconciliation follows this source commit.
- Commit chain: `5b00548b4477c578f77023c5163c0a0955b92257` (fallback model schema/eligibility), `6d5af0713ab0a1d5694dca54b5e29ee812d77e19` (AgentLoop primary-first routing and pre-output gate), `a4bdcc37b3f713994e9a01b570e537bdc8a7c870` (app candidate wiring and usage attribution).
- Run #510 validated the fallback schema/429 classification. Run #513 validated the ai-only AgentLoop implementation; CHIEF confirmed unit tests passed in 2m43s and all compilation variants passed. Run [#514 / 49462837383](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49462837383) completed SUCCESS in 11m57s with two artifacts.
- Diagnostics artifact `16842584576` was downloaded and parsed: 235 XML suites, **1,533 tests, 0 failures, 0 errors, 2 skipped**. Focused suites: ModelFallbackTest 4/4; ProviderHttpExceptionTest 6/6; AgentLoopTest 30/30; ChatFallbackRoutingTest 2/2; UsageRecorderTest 5/5. All five have zero failures/errors/skips.
- Release artifact `16844496047`, 15,338,444 bytes, SHA-256 `7d0d4380c9c92529001619004a5ad74ee636fdfe9ae192dacebfc1b9616c3369`.
- R6's five equal-weight units are each **75%**: provider/model resolution; capability/modality; request-mode/endpoint routing; cross-provider fallback policy; usage attribution. The tests prove the implemented chat fallback path, not a complete repository-wide direct-call graph, every custom endpoint, embedding usage, or native physical API 27 runtime.
- R6 = **75%**. R1 65% | R2 75% | R3 70% | R4 65% | R5 70% | R6 75% | R7 50% | R8 72.22%. Overall simple mean = **67.78%**, from 64.65%; only R6 was remeasured. No workstream is DONE/CLOSED; five formal CLOSED / LOCKED groups are unchanged.
- This records evidence and does not add backlog or reopen any locked scope. Documentation-only; no APK installation required.


## 2026-12-15 — R7 MCP collision-safe naming dan A2A client direkonsiliasi (Build #518)

- Live branch: `armv7/mainline`; source/test HEAD: `565795f0384fe0f48d9e9c4eedb506971b46ce85`.
- Run #515 (ID `49465674929`) SUCCESS: artifact diagnostics `16845445688`, `McpToolNamingTest` 2/2, `AgentLoopTest` 31/31, all zero failures/errors/skips.
- R7 implementation commits: `811c1f1585e7fb5813328e75082ce1b901ec5338` (collision-safe MCP tool naming), `4f5b2ce2cfe726c491299c60f760068b810f10a1` (A2A JSON-RPC client and adapter), `54cd8a48ff2dcf84a05a2696b9eb9b99243e5a92` (intermediate test harness fix), `565795f0384fe0f48d9e9c4eedb506971b46ce85` (final test compile fix; parent exactly the preceding SHA; only two A2A test files changed).
- Run #516 failed with three A2A timeout tests because virtual-time `runTest` conflicted with OkHttp real-thread callbacks. Run #517 failed compilation because remaining `runTest` references were left after removing the import. Final fix declares JUnit4 `@Test` methods `: Unit = runBlocking { ... }`, removes stale `runTest`, and keeps suspend assertions in the existing coroutine context.
- Run #518 (ID `49471988485`) SUCCESS in 9m09s. Diagnostics artifact `16847542727`, 736,653 bytes, SHA-256 `840da57755f98c6820dc936809901175eedd1968db8b775203629171ffdfaef9`: `McpToolNamingTest` 2/2; `AgentLoopTest` 31/31; `A2aClientTest` 6/6; `A2aToolAdapterTest` 1/1; all zero failures/errors/skips. Release artifact `16846594455`, 15,343,150 bytes, SHA-256 `6a6364c0f05abee8116e8aa718046a0033d1186be31719e22b2c6ddcc55f193b`. Instrumentation was skipped; no physical ARMv7/API 27 acceptance is claimed.
- R7 five-unit score: MCP schema/transport/session/endpoint 75%; discovery/schema/trust/approval 75%; non-OAuth authorization/policy 50%; A2A client/protocol 75%; cross-server collision-safe tool naming 75%. R7 = **70%**. A2A SSE streaming/session interoperability and full multi-agent runtime integration remain unverified. MCP OAuth stays CLOSED / LOCKED.
- Updated index: R1 65% | R2 75% | R3 70% | R4 65% | R5 70% | R6 75% | R7 70% | R8 72.22%; overall **70.28%**, from 67.78%. Only R7 remeasured; all other scores carried forward.
- Documentation-only reconciliation; no source/test/workflow changes in this commit. APK classification: **TIDAK PERLU DIPASANG**; TIDAK ADA APK YANG PERLU DIPASANG.
- The next R4 candidate is documented as an evidence-led local conversation/message search and external search-citation/navigation integration check. This handoff note does not create additional roadmap scope.

## 2026-12-15 — R4 direkonsiliasi berdasarkan Run #521

- Branch `armv7/mainline`; source/test HEAD `e31cd1d5712b7ddb56b8f6088323f45a6718ef4f`; Run [#521 / 49478869796](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49478869796) SUCCESS dalam 11m20s, 63/63 langkah job berhasil.
- Diagnostics `16851585322`, 743,460 bytes, SHA-256 `d08c8a945409a8869fe18675ef19aacee569d6c52e6b596d8db692ee4a0d9356`: 239 XML suites, 1,545 tests, 0 failures, 0 errors, 2 skipped. `SearchFlowIntegrationTest` 2/2; `ConversationRepositoryRoomTest` 2/2; `SearchToolsTest` 2/2; `ExternalWebSearchTest` 5/5; `MultiSearchEngineTest` 4/4; provider suites Custom JS 5/5, SearchService HTTP policy 1/1, Doubao 2/2, Exa 9/9.
- Local-search integration test memakai Room in-memory dan recording fake indexer, jadi membuktikan repository/DAO lifecycle, bukan production SQLite FTS. External-search test memakai OkHttp fixture dan menjalankan SearchService → `search_web` → citation resolver; URL HTTPS valid dibuka dan `javascript:` ditolak. Kedua test berjalan pada JVM/Robolectric SDK 27; bukan emulator API 28 atau perangkat fisik. Instrumentation API 28 x86 + ARMv7 translation pada Run #521 berstatus SKIPPED.
- R4 lima unit: **75%, 75%, 75%, 75%, 75%**; R4 **75%** (baseline 65%). Belum 100% karena production FTS, callback Compose aktual, dan provenance provider live belum dibuktikan.
- Indeks: R1 65% | R2 75% | R3 70% | R4 75% | R5 70% | R6 75% | R7 70% | R8 72.22%; overall **71.53%** (baseline 70.28%). Hanya R4 diukur ulang; jalur lain dibawa dari baseline terakhir.
- Release artifact `16851976536`, 15,344,417 bytes, archive SHA-256 `7d0a1a0b6a4a56d75ce978de89018b28663d9a405e4b47b918cd115ce61247d7`; release, ELF, optimized APK, signature/certificate, upload, cleanup sukses. Instrumentation skipped.
- R4 tetap IN PROGRESS; lima kelompok CLOSED / LOCKED tidak berubah. APK: **TIDAK PERLU DIPASANG**; TIDAK ADA APK YANG PERLU DIPASANG.
- Langkah berikut: audit dan tes deterministik lintas execution surfaces R5, tanpa mengubah scope kelompok CLOSED / LOCKED.

## 2026-12-15 — R5 cross-execution-surface integration evidence (Run #525)

- Branch `armv7/mainline`; source/test HEAD `2660cca78777e2c67df767c15ccd1a814cc59459`; Run [#525 / 49483863006](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49483863006). Unit-test gate **SUCCESS**. Run's Release build gates were still executing when this checkpoint was recorded; do not infer full workflow success from the unit-test step alone.
- Diagnostics artifact `16853720575` (`armv7a-unit-test-diagnostics`, 740,675 bytes; SHA-256 `c10aa506d3542e80ad6cca7185b40d78c6c1f697153f1284fd97631281cecf54`) diperiksa dari XML: **240 suite, 1,548 tests, 0 failures, 0 errors, 2 skipped**.
- `ExecutionSurfaceIntegrationTest` **3/3**: Chat AgentLoop fail-closed approval → approved tool execution → ConversationSession persistence; WorkflowEngine approval gate → DAO-authorized tool execution → persisted workflow result; Chat cancellation propagation + partial-session persistence; Workflow cancellation propagation + startup recovery `outcomeUnknown` + blind-retry rejection. Focused suites: `AgentLoopTest` 31/31, `ConversationSessionTest` 26/26, `WorkflowGoalPlannerTest` 4/4, `WorkflowContractsTest` 11/11, `SkillsToolsTest` 2/2, `PhoneUseToolTest` 15/15. All listed suites have zero failures/errors/skips.
- Source audit: Chat requests obtain tools from `ChatToolFactory.createTools` and execute through `ChatService → ChatRequestFactory → AgentLoop`; Workflow planner/registry obtain the same tool definitions from `ChatToolFactory`, then execute through the durable `WorkflowOrchestrator` and attempt-scoped `executeWorkflowToolWithApproval` DAO authorization. Workflow is not literally an AgentLoop invocation; it retains its own durable state machine while enforcing the same tool approval contract. `UsageRecorder` wrapping and assistant/conversation attribution were verified in Chat and Workflow provider paths by source inspection; the new cross-surface tests do not assert persisted usage rows.
- `RouteActivity`/conversation deep links route to Chat; the inspected quick-action activity opens camera, translator, or media-creation flows and does not directly execute an agent. No independent quick-action AgentLoop bypass was found.
- Instrumentation API 28 x86 + ARMv7 translation **SKIPPED**. These new integration tests are JVM/Robolectric, not emulator or native physical-device tests. Phone Use tests use a fake controller; API 30+ accessibility runtime and physical device acceptance remain unverified.
- Five equal-weight R5 units: AgentLoop multi-step/streaming **75%**; permission/tool approval/pause-resume across surfaces **75%**; cancellation/retry/error lifecycle **75%**; state persistence/recovery/resumption **75%**; ChatToolFactory/Skills/Workspace/local tools/Phone Use integration **75%**. R5 = **75%**, up from **70%**. The 75% ceiling reflects passing automated integration evidence without full device/API30+ acceptance or usage-row end-to-end assertions.
- Current index: R1 **65%** | R2 **75%** | R3 **70%** | R4 **75%** | R5 **75%** | R6 **75%** | R7 **70%** | R8 **72.22%**. Overall = (65 + 75 + 70 + 75 + 75 + 75 + 70 + 72.22) / 8 = **72.15%**, from **71.53%**. Only R5 was remeasured; other workstreams are carried forward, not re-audited.
- R5 remains **IN PROGRESS**; no acceptance workstream was closed. Five formal CLOSED / LOCKED groups were not touched.
- APK classification: **TIDAK PERLU DIPASANG**; TIDAK ADA APK YANG PERLU DIPASANG. The R5 changes are tests only; no production runtime code or device configuration changed.


## 2026-12-18 — R1 physical acceptance and R7/R8 regression repair

- Source baseline for physical validation: Run #531, commit `9f9b8aef9d3a66aff76a739290760bcc24e9b248`; Release artifact `17195661239`. Samsung SM-G610F / Android 8.1 / SDK 27 install-over and startup were reported successful; New Chat and Kimi streaming are visible in supplied screenshots. Existing-data preservation and native-extension-specific runtime remain unverified.
- R1 was remeasured at **75%** (five equal units), overall index **73.40%**. See ROADMAP for the unit breakdown and limits.
- Audit of the diff `80767db...9f9b8ae` found the latter removed A2A SSE streaming and JSON-RPC response-ID validation, changed ambiguous MCP alias resolution from `singleOrNull` to `firstOrNull`, removed the R5 workflow registry duplicate-name guard, and deleted associated regression tests.
- Commit `56b0c7b3fa8baac1eab68caf730fc7c1c48b64c8` restores the above guards and tests in one source commit. The R8 registry test was added. CI status for this source commit is **BELUM DIKETAHUI** at handoff creation; do not increase R7/R8 scores until the corresponding workflow and XML evidence are verified.
- `RikkaHubApp.onCreate()` schedules `WorkflowStartupRecoveryRunner.run()` through `AppScope.launch(Dispatchers.IO)`; the recovery entry point is not run synchronously on the main thread. No startup-thread change was required.
- No local build/test or phone/Termux work was performed. No APK installation is required for this source/test repair unless a later device-only acceptance gap is identified.


## 2026-12-18 — Run #532 and Wave 2 evidence checkpoint

- Verified branch `armv7/mainline` source commit `56b0c7b3fa8baac1eab68caf730fc7c1c48b64c8`; workflow #532 / `50235061731` SUCCESS. Diagnostics `17198594996`: 1,627 unit tests, 0 failures/errors, 2 skips; Android API 28 KVM instrumentation 75/75.
- Release artifact `17199488123`, SHA-256 `b05cac324dee48bc5654bf1638a2afb4c69d8d49956aa464f12f5d2bbb3123ea`.
- CHIEF-reported physical J7 Prime API 27 evidence: #532 install-over without uninstall/clear-data, normal startup, and real NVIDIA Nemotron-triggered MCP tool execution with image result rendered in chat. Existing data preservation was not separately compared before/after and remains NOT VERIFIED.
- R1 75%, R7 70%, R8 72.22%; index 73.40%. New evidence confirms existing 75%-level units but does not close their remaining acceptance boundaries.
- Wave 2 review at #532 source found Knowledge chunking/embedding, FTS+semantic RRF, context prompt injection, and Chat AgentLoop fallback already implemented. Focused JVM and instrumentation suites passed. No duplicate source patch and no Run #533 were warranted; remaining gaps are full ingestion→embedding integration evidence for R3 and non-chat/direct-callsite plus embedding-usage coverage for R6.
- No APK installation is needed beyond the physical validation already reported. No local build/test/Termux action was requested.


## 2026-12-18 — Run #535: R7 non-OAuth transport header validation

- Source/test HEAD: `7300c9cd2f20059afbd65704e6ec32acfe9d5919`; workflow [#535 / 50241997697](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/50241997697). Diagnostics artifact `17202024003`, 862,980 bytes, SHA-256 `ea3ab33b8810358b6fc2925bfe5ccb8d164286c33134af2dd3a9a8a43fed2bbc`.
- XML audit: 241 XML files; **1,629 unit tests, 0 failures, 0 errors, 2 skipped**. `McpToolSchemaTest` **10/10** and `McpEndpointSecurityTest` **4/4** passed. The two new tests verify configured non-OAuth headers are applied to the MCP request builder and invalid CRLF header values are rejected.
- API 28 KVM instrumentation XML: **75/75 passed**, 0 failures/errors/skips. This includes WorkflowEngineE2ETest 5/5; the MCP header assertions are JVM unit tests, not API 28 instrumentation tests.
- R7 non-OAuth authorization/policy unit increases from **50% to 75%**: static credential/header resolution is exercised at the same request-builder helper used by transport, including invalid-header rejection. This does not prove live remote-server interoperability, credential rotation, or every authorization policy branch. MCP OAuth remains CLOSED / LOCKED and untouched.
- R7 five equal-weight units: MCP schema/transport/session/endpoint 75%; discovery/schema/trust/approval 75%; non-OAuth authorization/policy **75%**; A2A protocol 75%; cross-server collision-safe naming 75%. R7 = **75%**, previously 70%.
- Carried-forward scores: R1 **75%** | R2 **75%** | R3 **70%** | R4 **75%** | R5 **75%** | R6 **75%** | R7 **75%** | R8 **72.22%**. Overall index = (75 + 75 + 70 + 75 + 75 + 75 + 75 + 72.22) / 8 = **74.03%**, previously 73.40%. Only R7 is remeasured; other scores are carried forward.
- Run #535 had completed unit tests, instrumentation and diagnostics upload at this checkpoint; the workflow overall/Release gate was still **IN PROGRESS**, so no full Release success is claimed here.
- Five formal CLOSED / LOCKED groups remain unchanged. APK classification: **TIDAK PERLU DIPASANG** for this test-only R7 change; **TIDAK ADA APK YANG PERLU DIPASANG**.


## 2026-12-18 — Checkpoint Run #536 / R6

- Source HEAD: `f06ccba60e568a74b20b7f64a610cd415f72e575`; docs checkpoint follows as a separate `[skip ci]` commit.
- Run [#536 / 50244527351](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/50244527351) SUCCESS. Diagnostics artifact `17203928153`: 1,631 unit tests, 0 failure/error, 2 skipped; ChatFallbackRoutingTest 4/4, UsageRecorderTest 5/5, ModelFallbackTest 4/4. API 28 KVM instrumentation 75/75. Release artifact `17204575938`.
- R6 remeasurement: four of five equal-weight units 75%, fallback/transient policy + ConversationMetaGenerator usage attribution unit 100%; R6 **80%**. Remaining boundaries: live provider interoperability, embedding usage attribution, and full direct-callsite coverage.
- Current carried-forward index: **R1 75 | R2 75 | R3 70 | R4 75 | R5 75 | R6 80 | R7 75 | R8 72.22 = 74.65%**.
- APK: **TIDAK PERLU DIPASANG**; TIDAK ADA APK YANG PERLU DIPASANG.


## 2026-12-18 — Run #537: R3 ingestion-to-RAG integration evidence

- Branch `armv7/mainline`; source/test commit `9267aa740d7c71a88d23526465976f9c963fafe0`. Run [#537 / 50305312940](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/50305312940) completed **SUCCESS**; diagnostics artifact `17230532678`.
- Diagnostics XML: **241 XML files, 1,632 tests, 0 failures, 0 errors, 2 skipped**. API 28 KVM instrumentation `KnowledgeGlobalRevisionTest` **10/10**, including `ingestionEmbeddingFtsHybridRrfAndContextProvenanceRunAsOnePipeline`. The entire workflow job completed successfully; Release artifact `17231853430` exists.
- The new integration test exercises extracted document text → chunking → injected fake batch embedder → Room indexed content/FTS → hybrid lexical/semantic RRF retrieval → provenance-aware untrusted context prompt. It proves the production shared indexing helper and database/retrieval path, not physical file parsing by `FilesManager` or live provider embedding.
- R3 five equal-weight units: ingestion/chunk/embedding **75%** (raised from 50% based on the integrated test); scope isolation **75%**; revision/reconciliation/lifecycle **75%**; lexical FTS retrieval **75%**; semantic/hybrid retrieval **75%**. R3 = **75%**, baseline 70%.
- Carried-forward scores: R1 **75%** | R2 **75%** | R3 **75%** | R4 **75%** | R5 **75%** | R6 **80%** | R7 **75%** | R8 **72.22%**. Overall = (75 + 75 + 75 + 75 + 75 + 80 + 75 + 72.22) / 8 = **75.28%**, from **74.65%**. Only R3 was remeasured; other seven scores are carried forward.
- Remaining R3 limits: physical document parser/FilesManager end-to-end, live embedding provider interoperability, and native physical ARMv7/API 27 validation. This does not close R3 or any other workstream.
- Docs-only reconciliation; no source, tests, signing or release configuration changed. APK: **TIDAK PERLU DIPASANG**; TIDAK ADA APK YANG PERLU DIPASANG.

## 2026-12-18 — FINAL HANDOFF: Micro-batch #535–#538 ditutup

**Repository dan source evidence**
- Repository: `mafadzanharitz-max/rikkahub`; branch `armv7/mainline`.
- Source/test HEAD: `46679eeb8412aa01571e220bdbc00459bfaf026d`; workflow [#538 / 50326562395](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/50326562395) selesai **SUCCESS** (14m23s). Branch HEAD sebelum dokumentasi: `46679eeb8412aa01571e220bdbc00459bfaf026d`; working tree lokal tidak tersedia melalui GitHub API (**BELUM DIKETAHUI**).
- Keempat micro-batch CI terakhir terkonfirmasi: #535 R7, #536 R6, #537 R3, dan #538 R8 seluruhnya **SUCCESS**. Skor diperbarui hanya setelah diagnostics yang relevan diperiksa.

**Diagnostics Run #538 — artifact `17239739850`**
- ZIP diagnostics diunduh dan diperiksa: 241 file XML; **1.556 JVM unit tests, 0 failures, 0 errors, 2 skipped**.
- API 28 KVM instrumentation XML: **77/77 tests, 0 failures, 0 errors, 0 skipped**. `WorkflowEngineE2ETest` **6/6**, termasuk `productionProviderPlanningUsageScopedApprovalAndA2aAdapterPersistEndToEnd`.
- Test E2E menghubungkan production `ProviderWorkflowGoalPlanGenerator` + `UsageRecorder.wrap()`, `WorkflowOrchestrator` + `ScopedR5WorkflowStepHandlerRegistry.fromTools(tools, dao)`, production `A2aToolAdapter.createA2aTool()` dengan mock JSON-RPC HTTP server, approval gate, resume, dan persistensi Room. Seluruh instrumentation berjalan pada API 28 x86/KVM dengan ARMv7 translation; ini bukan native ARMv7 fisik/API 27.
- Job Release juga **SUCCESS**: unit tests, API 28 instrumentation, Release APK creation, ARMv7 ELF validation, optimized APK validation, permanent signature/certificate verification, artifact upload, dan temporary signing cleanup seluruhnya berhasil. Release artifact `17241701245`, ukuran arsip 15,344,810 byte, digest `sha256:d08932e092a6bd9f428807e6f0e6a0f21817fd56092956ea4035cd6421deebfd`. Diagnostics digest `sha256:49294f6563e98b5c72c334d01bedfac100cb07532b16c0a671f8fb442fd1ea24`.

**R8 remeasurement — sembilan unit berbobot sama**
- Goal decomposition: **75%**; step orchestration: **75%**; input/output contract: **75%**; condition/evaluation: **75%**; approval and control: **75%**; persistence and recovery: **75%**; side-effect safety: **75%**; existing-workstream integration: **75%**; result and history: **75%**.
- Unit 8 naik dari 50% ke 75% karena test menghubungkan provider planner/usage, registry tool R5 yang scoped, approval/resume, A2A adapter, dan persistensi melalui satu alur instrumentation. Nilai 75% tetap batas automated integration; mock provider dan mock HTTP A2A server bukan live interoperability.
- R8 = `(9 × 75%) / 9` = **75%**, sebelumnya **72.22%**. R8 tetap **IN PROGRESS**, bukan DONE/CLOSED.

**Perbandingan baseline sebelum Micro-batch #535–#538 dengan hasil akhir**
Baseline diambil dari checkpoint #532 (sebelum empat micro-batch ini); skor selain yang diuji ulang adalah carried-forward, bukan audit ulang.

| Workstream | Baseline #532 | Akhir setelah #538 | Perubahan |
|---|---:|---:|---:|
| R1 Android & ARMv7 | 75% | **75%** | 0 pp |
| R2 Database | 75% | **75%** | 0 pp |
| R3 Knowledge & RAG | 70% | **75%** | +5 pp |
| R4 Search | 75% | **75%** | 0 pp |
| R5 Agent Runtime | 75% | **75%** | 0 pp |
| R6 AI Control Plane | 75% | **80%** | +5 pp |
| R7 MCP & A2A | 70% | **75%** | +5 pp |
| R8 Workflow Engine | 72.22% | **75%** | +2.78 pp |
| **Indeks keseluruhan** | **73.40%** | **75.63%** | **+2.23 pp** |

Indeks akhir adalah rata-rata sederhana delapan jalur: `(75 + 75 + 75 + 75 + 75 + 80 + 75 + 75) / 8 = 75.625%`, dibulatkan menjadi **75.63%**. Pengukuran memakai bobot unit sama per workstream dan bobot delapan workstream sama. R1, R2, R4, dan R5 dibawa dari bukti terakhir; bukan klaim audit ulang.

**Batas acceptance yang masih terbuka**
- **R1:** native ARMv7 runtime dan install-over/preservasi data yang eksplisit pada source terbaru; bukti fisik yang ada tidak membuktikan seluruh native extension dan perbandingan data sebelum/sesudah.
- **R2:** cakupan migrasi, integritas, backup/restore dan portabilitas pada variasi database/perangkat yang lebih luas; API 28 translation bukan native API 27.
- **R3:** parser file fisik/FilesManager end-to-end dan embedding provider live; test #537 memakai extracted text dan fake batch embedder.
- **R4:** production FTS pada jalur local search, callback UI Compose aktual dan provenance provider live.
- **R5:** runtime Phone Use pada perangkat/API yang didukung dan pembuktian lebih lengkap untuk seluruh execution surfaces.
- **R6:** live provider interoperability, usage attribution untuk embedding, dan cakupan seluruh direct callsites.
- **R7:** live MCP/A2A interoperability lintas server/provider, SSE/session interoperability dan cabang authorization non-OAuth yang lebih luas. MCP OAuth tetap CLOSED/LOCKED dan tidak dibuka kembali.
- **R8:** integrasi live terhadap layanan/provider R3–R7 dan penerimaan workflow pada perangkat fisik API 27. Run #538 memakai provider fake dan mock A2A HTTP server; hasilnya membuktikan wiring produksi serta kontrak persistence/approval dalam test, bukan akses live.
- Tidak ada jalur yang dinyatakan DONE/CLOSED; lima kelompok formal CLOSED/LOCKED tetap tidak berubah.

**APK dan tindakan perangkat**
- Run #538 menghasilkan Release artifact tervalidasi CI, tetapi checkpoint ini adalah penutupan bukti otomatis dan rekonsiliasi dokumentasi; tidak ada alasan teknis untuk meminta instalasi baru.
- Klasifikasi: **TIDAK PERLU DIPASANG** — **TIDAK ADA APK YANG PERLU DIPASANG**. Tidak ada build/compile/tes berat atau tindakan Termux yang diminta dari HP Papah.

**Status checkpoint**
- Micro-batch 4 / R8 selesai pada tingkat automated integration yang dibuktikan Run #538.
- Delapan workstream tetap IN PROGRESS sampai sisa acceptance di atas dipenuhi. Tidak ada scope baru dan tidak ada CLOSED/LOCKED yang dibuka.
- Dokumentasi final dibuat terpisah dari source/test commit dengan pesan `docs: finalize R1-R8 acceptance checkpoint [skip ci]`.


## 2026-12-19 — Run #542: MCP OAuth (#3) tervalidasi & CLOSED / LOCKED

**Repository dan workflow**
- Repo `mafadzanharitz-max/rikkahub`; branch `armv7/mainline`; source/test HEAD `2a41fbb46cc44819094fc4358238c6ea283fb602`.
- [Run #542 / 50430888138](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/50430888138) berstatus **SUCCESS** (12m25s), satu job berhasil seluruhnya. Perubahan source commit adalah test-only: isolasi Application pada Robolectric untuk test MCP OAuth.

**Diagnostics dan hasil tes**
- Diagnostics artifact `17286377060`, 886,542 bytes; SHA-256 `66c1221f164919b5049e658c0d96ca499674c8cd4e7d3d335e4521272c7d0a29`; 246 XML files.
- Semua JVM XML: **1,572 tests, 0 failures, 0 errors, 2 skipped**.
- `:oauth:testDebugUnitTest`: **19/19 passed**, 0 failure/error/skip.
- `:app:testGithubDebugUnitTest`: **779 tests**, 0 failure/error, 1 skipped.
- Focused OAuth/MCP OAuth suites pada dua task tersebut: **44/44 passed** — AttemptTracker 3/3; DiscoveryClient 6/6; NetworkPolicy 7/7; IssuerValidation 5/5; RefreshCoordinator 3/3; SettingsPersistence 1/1; MCP OAuth HTTP contract 4/4; OAuth HTTP client 12/12; callback contract 2/2; loopback callback server 1/1.
- `:app:connectedGithubDebugAndroidTest`: **77/77 passed**, 0 failure/error/skip pada API 28 KVM x86 dengan ARMv7 translation. Bukti ini tidak sama dengan native ARMv7/API 27 fisik. Pengujian fisik Samsung Android 8.1/API 27 tetap belum dilakukan sebagai bagian Run #542.

**Release dan artefak**
- Release artifact `17287045417`, ukuran 15,344,934 bytes, SHA-256 `182e24fa4c1bd18f3faa1cba7d0a70916b124136686e70f99e811f04af93b64d`.
- Release creation, ARMv7 ELF validation, optimized APK validation, permanent signature/certificate verification, upload, dan cleanup signing sementara seluruhnya sukses.

**Rekonsiliasi governance lima kelompok audit**
| Kelompok | Status setelah Run #542 |
|---|---|
| SIWC authentication dan inference | **CLOSED / LOCKED** — tetap utuh |
| SIWC refresh dan revocation | **CLOSED / LOCKED** — tetap utuh |
| MCP OAuth (#3) | **TERVALIDASI & CLOSED / LOCKED** |
| RootFS recovery | **CLOSED / LOCKED** — tetap utuh |
| Security/integrity audit yang telah diterima | **CLOSED / LOCKED** — tetap utuh |

Kelima kelompok audit formal sekarang tertutup. MCP OAuth ditutup kembali setelah validasi; pembukaan governance sebelumnya telah diselesaikan. Tidak ada perubahan production source, signing, secrets, package identity, atau konfigurasi perangkat.

**Progress dan APK**
- Skor R1 **75%** | R2 **75%** | R3 **75%** | R4 **75%** | R5 **75%** | R6 **80%** | R7 **75%** | R8 **75%**. Indeks keseluruhan tetap **75.63%**. Ini carried-forward dari checkpoint terakhir, bukan pengukuran ulang; test-only MCP OAuth tidak menambah unit acceptance R1–R8.
- APK: **TIDAK PERLU DIPASANG** — **TIDAK ADA APK YANG PERLU DIPASANG**.

**Target berikutnya — acceptance R7 yang masih terbuka (bukan kelompok audit formal)**
1. Audit source/callsite A2A, SSE, session, reconnect, cancellation, dan multi-server tool dispatch pada HEAD terbaru.
2. Petakan kontrak implementasi terhadap acceptance R7; jangan membuka kembali lima kelompok audit terkunci.
3. Buat deterministic loopback/mock-server tests untuk event ordering, response/task correlation, reconnect/cancellation, dan collision-safe multi-server tool naming.
4. Jalankan satu CI batch, periksa seluruh XML/log serta artefak, lalu ukur ulang hanya unit R7 yang benar-benar memenuhi kriteria.
5. Pertahankan batas API 28 KVM vs native physical API 27; tidak meminta build/tes berat di HP Papah.

Rencana ini adalah target berikut yang direkomendasikan; belum ada source change atau workflow baru yang dijalankan untuk R7.


## 2026-12-19 — Run #551: R7 A2A SSE/session & multi-server checkpoint

- Source/test HEAD `fd6a50d2e1b174db234a7e632d702b2844f4577b`; workflow [#551 / 50449944605](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/50449944605) **SUCCESS**, job `build-armv7a` all 33 steps successful.
- Diagnostics `17294736197`, 882,845 bytes, SHA-256 `937edab852fcd282be5a8ecfd04e13567b8530c595a80606131a8e0af0adfb33`; 247 XML files, 1,577 JVM tests, 0 failures/errors, 2 skipped (1,575 passed). `:app:testGithubDebugUnitTest` = 784 tests (783 passed, 1 skipped); `:oauth:testDebugUnitTest` = 19/19. API 28 KVM instrumentation = 77/77, 0 failures/errors/skips; not physical API 27.
- Focused A2A suites: A2aClientTest 8/8; A2aSseSessionInteropTest 4/4; A2aMultiServerInteropTest 1/1; A2aToolAdapterTest 1/1 — 14/14. Tests prove ordered/correlated SSE resubscription, mismatch rejection, cancellation cleanup, and two-server same-skill collision-safe naming/dispatch using local loopback fixtures. Live external A2A interoperability remains unproven.
- Release artifact `17294930937`, 15,344,802 bytes, SHA-256 `0070f342017c2fbb90a6adfe009f8b8e63a7eac35b719eba5a25f80c2768de20`; APK 16,244,655 bytes, SHA-256 `fd819baa6a43b359bcacb80ed08f9dcdc70b6a63ee8d5ba1860b9ed33f781244`. CI validated 13 ARMv7 ELF libraries and APK v2 signature/permanent certificate SHA-256 `e03d78eb2eaffe01a278f6d755698065bea6030d7f7ca937ec556345de1b3987`.
- R7 five equal-weight units: 75%, 75%, 75%, 75%, 100%; R7 = **80%** (from 75%). Other scores carried forward: R1 75%, R2 75%, R3 75%, R4 75%, R5 75%, R6 80%, R8 75%. Overall = **76.25%** (from 75.63%); only R7 was remeasured.
- All five formal audit groups remain **5/5 CLOSED / LOCKED**. APK classification: **TIDAK PERLU DIPASANG** — **TIDAK ADA APK YANG PERLU DIPASANG**. API 27 physical-device validation remains a separate boundary.
- Next R7 acceptance gap is live MCP/A2A interoperability across actual servers/providers; do not treat local loopback fixtures as live-service evidence. Other remaining work remains exactly as listed in ROADMAP.md; this handoff adds no backlog.

## 2026-12-19 — FINAL HANDOFF: Wave 1 R2–R4 / Run #554

- Source/test HEAD: `a3d6a1f6e0c0ba6eab0ac6649b7cd16ffb893989`; branch `armv7/mainline`. Workflow [#554 / 50458186695](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/50458186695) **SUCCESS** (13m42s), all job steps successful.
- Diagnostics artifact `17298105818`: 249 XML files; 1,578 JVM tests (0 failure/error, 2 skipped); API 28 KVM instrumentation 80/80 (0 failure/error/skip). Aggregate 1,658 tests, 0 failure, 0 error, 2 skipped. R2 FTS/backup/migration/DAO tests, R3 Knowledge extraction/revision/reconciliation/loopback ingestion tests, and R4 production FTS/navigation test all passed.
- Release artifact `17297932154`: archive 15,344,502 bytes, SHA-256 `744c0b124eef18bcf06a6bd25fb7fd5a48831038c220c85c2962ecd8fd94b604`. APK `app-github-release.apk`, 16,244,271 bytes, SHA-256 `ec8ba28dc867c1d73eed6cf2bf858c933b2da9c4438a4be04bf4381d20458863`. Release metadata: package `me.rerere.rikkahub`, version 3.3.0 / code 199, minSdk 27, ABI `armeabi-v7a`. 13 native libraries passed ELF32/little-endian/EM_ARM/ARMv7 Tag_CPU_arch=10 validation (12 ET_DYN, proot_loader ET_EXEC). APK v2 signature verified; permanent certificate SHA-256 `e03d78eb2eaffe01a278f6d755698065bea6030d7f7ca937ec556345de1b3987` matches prior accepted release evidence.
- Score reconciliation: R1 75%, R2 75%, R3 75%, R4 75%, R5 75%, R6 80%, R7 80%, R8 75%; overall **76.25%**. R2/R3/R4 remain at 75% because the new passing tests strengthen current-source evidence but do not close every acceptance boundary. Other five scores are carried forward, not re-audited. No workstream is DONE/CLOSED.
- API 28 KVM with ARMv7 translation is not native Samsung ARMv7/API 27. Physical device validation remains pending and must be separately authorized. APK classification: **TIDAK PERLU DIPASANG** — **TIDAK ADA APK YANG PERLU DIPASANG**.
- All five formal audit groups remain **5/5 CLOSED / LOCKED**; `final-acceptance-lock.md` is unchanged.
- Wave 2 order within existing scope: (1) R4 actual Compose search/citation callbacks and provenance; (2) R3 physical file-picker/FilesManager ingestion and live embedding provider; (3) R2 broader migration/backup/restore compatibility and native API 27 evidence after owner authorization. No new backlog/workstream is added.


## 2026-12-19 — Wave 2 integrated R2–R4 / Run #559

- Live branch: `armv7/mainline`; validated source/test HEAD: `c969871e00ad1fa8b27fb5069853b39b417fc4fe`. Run [#559 / 50463749133](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/50463749133) **SUCCESS**.
- Diagnostics: artifact `17299769884`, 908,330 bytes, SHA-256 `06ee62a518865280f329cdc66e52e79bb418a6260ec1444f7382be4299a66605`; 1,578 JVM tests (0 failures/errors, 2 skipped), 84/84 API 28 KVM instrumentation tests, aggregate 1,662 tests (0 failures/errors, 2 skipped).
- R2: migration integrity/foreign-key checks, BackupManager 12/12, DatabaseBackup 3/3, round-trip 2/2, and migration suites passed. Corrupt staged DB rejection preserved the active DB.
- R3: actual ContentResolver `content://` fixture → FilesManager save → extraction/chunking → deterministic fake embedding → hybrid retrieval/provenance passed 1/1. This is not system document-picker/persistable-URI or live provider evidence.
- R4: actual SearchPage Compose production FTS/ViewModel/result-click/navigation test 1/1; Markdown citation callback test 1/1; production FTS integration test 1/1. Only R4 local conversation search unit advances to 100%, so R4 = 80%.
- R2 remains 75%; R3 remains 75%. R1 is remeasured at **90%** from physical Run #559 API 27 install-over/startup evidence; R5 75%, R6 80%, R7 80%, R8 75% are carried forward. Overall index = **78.75%** (76.88% before this physical R1 checkpoint). No workstream is DONE/CLOSED.
- Release artifact `17300790151` (15,344,356 bytes; SHA-256 `bf7b74ef9c2b13e1449ca853f3acb2d5c089ef02506c8a876a9dae68ab512f88`); APK `app-github-release.apk` **16,244,271 bytes** menurut pemeriksaan artefak langsung CHIEF 😎, sama ukuran dengan Run #554. Log teks CI #559 tidak mencetak ukuran byte atau SHA-256 APK, sehingga checksum APK tidak diklaim. Package `me.rerere.rikkahub`, version 3.3.0/code 199, minSdk 27, ABI `armeabi-v7a`; 13 ELF32/ARMv7 native libraries; APK v2 signature and permanent certificate check passed.
- All source/test commits in the batch and corrective fixture commits touched only `app/src/androidTest/**`. Run #555–#558 recorded test-harness failures and their root causes; the final provider streams fixture bytes through the content URI pipe without cross-process static state or shared-storage access. No force-push/rewrite was used.
- Five formal audit groups remain **5/5 CLOSED / LOCKED**; `final-acceptance-lock.md` unchanged. R1 physical API 27 install-over/startup has since been confirmed by CHIEF 😎 on Run #559; explicit before/after user-data comparison and per-library runtime coverage remain unverified. APK classification: **TIDAK PERLU DIPASANG** — **TIDAK ADA APK YANG PERLU DIPASANG**.
- Next gaps stay within existing ROADMAP: R2 full corrupt-archive restore staging and wider version compatibility; R3 system picker/persistable URI and KnowledgeIngestionService orchestration plus live embedding; R4 complete ChatMessage citation UI navigation and live external-provider provenance. No new backlog/workstream is added.


## 2026-12-19 — R1 physical acceptance: Run #559 install-over on Samsung API 27

**Repository and evidence**
- Repository: `mafadzanharitz-max/rikkahub`; branch: `armv7/mainline`.
- Source/test revision installed: `c969871e00ad1fa8b27fb5069853b39b417fc4fe`, Release Run [#559 / 50463749133](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/50463749133).
- Physical device result supplied directly by CHIEF 😎: Samsung Galaxy J7 Prime SM-G610F, Android 8.1 / API 27. The #559 Release APK `app-github-release.apk` (16,244,271 bytes) was installed over the existing app **without uninstall and without clear-data**; installation and app startup completed smoothly.
- CI evidence for the same APK/source: application ID `me.rerere.rikkahub`, version 3.3.0 / code 199, minSdk 27, ABI `armeabi-v7a`; 13 native libraries passed ELF32/little-endian/EM_ARM/ARMv7 Tag_CPU_arch=10 validation; APK v2 signature and permanent Release certificate verification passed. Permanent certificate SHA-256: `e03d78eb2eaffe01a278f6d755698065bea6030d7f7ca937ec556345de1b3987`.
- This is direct physical API 27 install-over and startup evidence for the current #559 source, superseding the prior statement that current-source physical API 27 validation was still pending.

**R1 five equal-weight acceptance units**
| Unit | Score | Evidence and remaining boundary |
|---|---:|---|
| Identity/configuration | **100%** | CI metadata confirms package/minSdk/ABI/version; the installed update was accepted by the existing app. |
| Release/signing | **100%** | Release workflow, APK v2 and permanent certificate verification passed; install-over succeeded, confirming update-signature compatibility with the installed app. |
| ARMv7 ELF validation | **75%** | All 13 packaged native libraries pass static ELF/ARMv7 validation. Runtime invocation of every native library/extension is not evidenced by this startup test. |
| Physical Android 8.1 / API 27 runtime | **100%** | The current #559 Release installed and the app started normally on SM-G610F/API 27. This is startup/runtime evidence, not a complete feature regression matrix. |
| Install-over, startup and data preservation | **75%** | Install-over without uninstall or clear-data and normal startup are confirmed. No before/after comparison of a pre-existing conversation/database record was supplied; explicit data preservation therefore remains unverified. |

R1 = `(100 + 100 + 75 + 100 + 75) / 5 = 90%`. R1 remains **IN PROGRESS**, not DONE/CLOSED: the two 75% units retain their stated acceptance boundaries.

**Updated R1–R8 index**
- R1 **90%** | R2 **75%** | R3 **75%** | R4 **80%** | R5 **75%** | R6 **80%** | R7 **80%** | R8 **75%**.
- Overall = `(90 + 75 + 75 + 80 + 75 + 80 + 80 + 75) / 8 = 78.75%`, up from **76.88%** immediately after Wave 2. Only R1 is remeasured here; R2–R8 are carried forward.
- No workstream is DONE/CLOSED. The five formal audit groups remain **5/5 CLOSED / LOCKED**; `final-acceptance-lock.md` is unchanged.
- APK classification after this physical check and documentation sync: **TIDAK PERLU DIPASANG** — **TIDAK ADA APK YANG PERLU DIPASANG**. No further install is requested.
- Next R1 evidence gap is a safe, explicit before/after check of existing user data and broader runtime coverage of native extensions. No clear-data, uninstall, reset, local build, or heavy phone-side test is authorized or requested.


## 2026-12-19 — R1 final physical reconciliation: Run #559 data preservation and native FTS Search

**Repository and evidence provenance**
- Repository: `mafadzanharitz-max/rikkahub`; branch: `armv7/mainline`; source/test HEAD yang dipasang: `c969871e00ad1fa8b27fb5069853b39b417fc4fe`; Release workflow [#559 / 50463749133](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/50463749133) **SUCCESS**.
- Perangkat: Samsung Galaxy J7 Prime SM-G610F, Android 8.1 / API 27. CHIEF 😎 melaporkan Release APK `app-github-release.apk` (16.244.271 byte) dipasang menimpa versi sebelumnya tanpa uninstall dan tanpa clear-data; instalasi dan startup lancar tanpa force close.
- Bukti visual pascapembaruan yang dilaporkan CHIEF 😎 (19 Desember 2026, 16:34 WIB): Compose **Search Messages**, kata kunci `gak`, filter `Current Assistant`, menampilkan dua hasil dengan highlighted snippet:
  1. 19 Desember 2026 16:29:31 — “Gak apa-apa kok, cuman kebiasaan aja pakai emot 😭”.
  2. 18 Desember 2026 13:04:21 — “Yah gak bisa reverse image ternyata, yaudah aku kasih tahu nih, mau tahu atau tempe? Ehh”.
- Hasil kedua berasal dari percakapan sebelum pemasangan Run #559 dan masih dapat ditemukan setelah install-over tanpa clear-data. Ini bukti pascapembaruan yang eksplisit bahwa record percakapan historis tetap tersedia; pencarian dengan snippet/highlight juga membuktikan jalur Search UI/FTS produksi berfungsi pada perangkat fisik ARMv7/API 27.
- **Batas atribusi native:** hasil pencarian membuktikan perilaku FTS pada perangkat, tetapi bukan trace pemanggilan setiap native library. Validasi statis 13 ELF ARMv7 tetap terpisah; runtime invocation seluruh 13 library/extension belum terbukti. Penggunaan spesifik setiap binary tidak boleh disimpulkan hanya dari satu query.
- Bukti screenshot dijelaskan dan disampaikan oleh pemilik proyek; rekonsiliasi ini tidak mengklaim pemeriksaan metadata file gambar mentah secara independen oleh CIPHER 🔐.

**R1 — lima unit acceptance berbobot sama**
| Unit | Sebelumnya | Revisi | Dasar bukti dan batas |
|---|---:|---:|---|
| Identity/configuration | 100% | **100%** | CI #559 memverifikasi application ID `me.rerere.rikkahub`, version 3.3.0/code 199, minSdk 27, ABI `armeabi-v7a`; install-over diterima aplikasi terpasang. |
| Release/signing | 100% | **100%** | Release #559, APK v2, dan permanent certificate check lulus; install-over berhasil pada instalasi sebelumnya. |
| ARMv7 ELF validation | 75% | **75%** | 13 native libraries lolos pemeriksaan ELF32/little-endian/EM_ARM/Tag_CPU_arch v7. Belum ada bukti runtime invocation seluruh library/extension. |
| Physical Android 8.1/API 27 runtime | 100% | **100%** | APK #559 terpasang dan startup lancar pada SM-G610F/API 27; Search Messages/FTS juga menghasilkan record dan snippet. Ini bukan matriks regresi seluruh fitur. |
| Install-over, startup, and data preservation | 75% | **100%** | Install-over tanpa uninstall/clear-data, startup tanpa force close, dan pesan historis 18 Desember ditemukan kembali setelah pembaruan melalui Search Messages. Ini memenuhi bukti preservasi record percakapan yang sebelumnya belum ada. |

R1 = `(100 + 100 + 75 + 100 + 100) / 5 = 95%`. R1 tetap **IN PROGRESS**, bukan DONE/CLOSED, karena cakupan runtime semua native library/extension dan penerimaan platform yang lebih luas belum terpenuhi.

**R1–R8 index and baseline**
- R1 **95%** | R2 **75%** | R3 **75%** | R4 **80%** | R5 **75%** | R6 **80%** | R7 **80%** | R8 **75%**.
- Indeks = `(95 + 75 + 75 + 80 + 75 + 80 + 80 + 75) / 8 = 79.375%`, ditampilkan **79.38%**.
- Baseline tepat sebelumnya: R1 90%, indeks 78.75%; perubahan checkpoint ini **R1 +5 percentage points** dan indeks **+0.625 percentage points**. Hanya R1 diukur ulang. R2–R8 dibawa dari checkpoint sebelumnya; bukti Search/FTS fisik dicatat sebagai corroboration untuk R2/R4, bukan kenaikan skor R2/R4 tanpa penilaian seluruh unit acceptance masing-masing.
- Semua delapan workstream tetap **IN PROGRESS**; tidak ada yang DONE/CLOSED. Metode tetap rata-rata lima unit setara per workstream dan rata-rata delapan workstream setara.

**Governance, APK, and remaining boundary**
- Lima kelompok formal tetap **5/5 CLOSED / LOCKED**: SIWC authentication/inference; SIWC refresh/revocation; MCP OAuth; RootFS recovery; security/integrity audit. `final-acceptance-lock.md` tidak diubah; blob SHA tetap `cf50ea38bf7c88b983d617812527dd6e22ae7f49`.
- Source aplikasi, workflow, signing, secrets, package ID, dan file lock tidak diubah.
- Klasifikasi APK: **TIDAK PERLU DIPASANG** — **TIDAK ADA APK YANG PERLU DIPASANG**. Tidak ada instalasi lanjutan, build lokal, Termux, clear-data, atau uninstall yang diminta.
- Sisa R1: runtime coverage native libraries/extensions secara menyeluruh dan matriks kompatibilitas/perilaku perangkat di luar bukti install-over + FTS ini. Tidak ada backlog/workstream baru yang dibuat.


---

## Checkpoint 2026-12-19 — Batch1 + SIWC Batch2 / Run #565

**Repository:** `mafadzanharitz-max/rikkahub`  
**Branch:** `armv7/mainline`  
**Source HEAD:** `dc5ae112e5c82c269beb7cc6c5e6f7fd5793fe66`  
**Run #565:** [50506286908](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/50506286908) — **SUCCESS**  
**Working tree:** BELUM DIKETAHUI; checkpoint diambil melalui GitHub API.

### Governance and scope

- Kelompok #1 SIWC authentication/inference tetap **REOPENED secara terbatas** untuk regresi token exchange HTTP 400.
- Kelompok #2 SIWC refresh/revocation, #3 MCP OAuth, #4 RootFS recovery, dan #5 security/integrity tetap **4/4 CLOSED / LOCKED**.
- `final-acceptance-lock.md` tidak diubah pada Batch1/Batch2. Blob SHA pada checkpoint ini: `a104de77371033c2c41293382f66281113eb5119`.
- Source diff Batch2 dari baseline `d4490e56df716dd165b582bca6116d65b22381b5`: enam file saja — ChatGPTAuth, ProviderAccountManager, OAuthHttpClient, dan tiga test files. Tidak ada file governance, signing, secrets, package ID, atau workflow yang diubah.

### Batch2 implementation

- SIWC authorization memakai endpoint `/api/accounts/authorize`; token exchange memakai `/api/accounts/oauth/token`.
- Token exchange menggunakan issued `client_id`, authorization code, PKCE verifier, redirect URI yang sama, dan `resource=https://api.openai.com/v1`. Scope tetap pada authorization request; tidak ditambahkan ke token body.
- Form body tetap `application/x-www-form-urlencoded`; `Accept: application/json`; Content-Type disediakan FormBody; User-Agent diwarisi dari OkHttp client aplikasi.
- Callback loopback tidak memotong/mengubah code; tes round-trip mencakup karakter `+`, `/`, dan `=`.
- Error JSON token exchange menampilkan hanya kode OAuth yang lolos allowlist dan deskripsi yang disanitasi maksimal 100 karakter. URL, email, pola token/verifier/code, Bearer value, dan opaque secret-like strings dibuang dari deskripsi.
- Diagnostik bersifat opt-in pada SIWC. `McpOAuthCoordinator` tetap menggunakan default body-free; kontrak error MCP tidak diubah.
- `invalid_grant` membuang one-time code dan mengulang authorization satu kali dengan state, nonce, PKCE, dan callback baru sambil mempertahankan issued client ID. `invalid_client` tidak otomatis menghapus registrasi atau menggantinya dengan `dynamic_agent_client`; penyebab harus terlihat dahulu sebelum reset yang dapat mengubah ikatan workspace.
- OpenAI SIWC docs: https://developers.openai.com/siwc/token-sharing-open-source/sign-in

### CI history and final evidence

| Run | Commit | Result | Diagnosis |
|---|---|---|---|
| #562 | `0355a8d` | FAILED | Test fixture berupa 140 karakter identik secara benar ditolak sanitizer sebagai opaque secret-like string; ekspektasi fixture diperbaiki. |
| #563 | `c9e8f27` | FAILED | Nullable `Throwable?` di test default-off; diperbaiki dengan checked IOException local. |
| #564 | `af0a13a` | FAILED | `loginChatGPTAttempt` block-body tidak mengembalikan hasil `try/finally`; ditambahkan `return`. |
| #565 | `dc5ae11` | **SUCCESS** | Seluruh 37/37 langkah workflow sukses. |

Run #565:
- JVM unit tests: **1,585 tests; 0 failures; 0 errors; 2 skipped**, dari 13 modul.
- API 28 instrumentation: **84/84 lulus**, termasuk `routeActivityLaunchesAndDrawsFirstFrame`.
- Release APK: `app-github-release.apk`, **16,263,447 bytes** (15.51 MiB).
- ELF: **13 native libraries** lolos ELF32, little-endian, EM_ARM, Tag_CPU_arch=10; ET_DYN kecuali `libproot_loader.so` ET_EXEC.
- Signing: APK Signature Scheme v2 dan permanent certificate cocok. Certificate SHA-256: `e03d78eb2eaffe01a278f6d755698065bea6030d7f7ca937ec556345de1b3987`.
- Release artifact: `RikkaHub-3.3.0-ARMv7a-release`, artifact ID `17317323157`; diagnostics artifact ID `17317597212`.
- APK SHA-256: `e37861a5c5e7878d8dbaef3aa6b4875b46b9dcbe1fc00ed3e8cc44ecfe22ccdd`.

### R1–R8 progress and physical boundary

Baseline remains unchanged pending full acceptance-unit reassessment:
- R1 95%, R2 75%, R3 75%, R4 80%, R5 75%, R6 80%, R7 80%, R8 75%.
- Overall: **79.375% (79.38%)**. No score increase is claimed from compile/test success alone.
- Physical SIWC HTTP 400 reproduction and successful SIWC inference after this fix remain **BELUM DIKETAHUI** until the owner performs one install-over and login test on Samsung Galaxy J7 Prime / Android 8.1 / API 27.
- APK classification: **WAJIB DIPASANG** once for combined Batch1 UI/localization and Batch2 SIWC physical validation. Install-over only; do not clear app data or uninstall.
- No local Termux build/test is required. No additional workstream/backlog is created.


---

## 2026-12-20 — Governance closeout SIWC / Run #571

- Repository `mafadzanharitz-max/rikkahub`, branch `armv7/mainline`; tested source `f836b41fabc25aa02a98d00fd34573347e82e4ff`.
- Release workflow [#571 / 50519378854](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/50519378854) **SUCCESS** on the same source SHA.
- CHIEF 😎 reported physical acceptance on Samsung Galaxy J7 Prime / Android 8.1 / API 27: ChatGPT Free Codex OAuth login succeeds without HTTP 400 or workspace/plan blocking; GPT-5.6-Luna and GPT-6-Luna load; live inference reported at 77.4 tok/s. Indonesian app language, assistant-name distinction, and Indonesian prompt preview were also reported active.
- Kelompok #1 SIWC authentication/inference kembali **CLOSED / LOCKED** berdasarkan workflow dan penerimaan fisik yang dilaporkan pemilik proyek. Kelompok #2–#5 tetap CLOSED / LOCKED. Total **5/5 CLOSED / LOCKED**.
- R1–R8 unchanged: **95 / 75 / 75 / 80 / 75 / 80 / 80 / 75**, overall **79.38%**. Governance closeout is not a workstream-score increase.
- Working tree tidak dapat disimpulkan dari GitHub API: **BELUM DIKETAHUI**.
- APK classification: **TIDAK PERLU DIPASANG** — **TIDAK ADA APK YANG PERLU DIPASANG**.
- This is a documentation-only checkpoint; no production source, OAuth/token contract, workflow, signing, secrets, or package identity was changed.
