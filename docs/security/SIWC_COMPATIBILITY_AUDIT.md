# Sign in with ChatGPT compatibility audit

Status: **SIWC source implementation and deterministic verifier tests are present; live end-to-end acceptance remains unverified.** This is a source and CI evidence review, not OpenAI approval or a live account certification.

Audit basis: repository source at `899a81d213e05a259b2ea850c1db4200a73fd667`, reviewed 2026-11-29. Official protocol references are listed below.

## Current implementation verified in source

### Registration and authentication

- First-time registration uses `client_id=dynamic_agent_client`, `agent_name_hint=RikkaHub ARMv7`, and a persistent UUIDv4 `ext_agent_host_id`.
- The host ID is stored under `noBackupFilesDir`, outside Android Auto Backup and portable app-data backup.
- Returning sign-in reuses the saved issued client ID and may send the retained ID-token hint and email login hint.
- Authorization and token exchange use the documented OpenAI accounts endpoints.
- Each login attempt creates PKCE, state, and nonce values. The loopback callback validates state; the account manager validates callback issuer where supplied and requires the issued client ID for first registration.
- Code exchange uses the issued client ID, exact callback URI, and resource `https://api.openai.com/v1`.
- ID-token verification checks RS256 signature against the JWKS key selected by `kid`, issuer, audience, authorized party for multi-audience tokens, expiry, nonce, and nonblank subject.
- Token-response scopes are authoritative for plan use; `chatgpt.tokens.use.direct` is required before credentials are accepted.
- Credentials retain issued client ID, issuer, verified subject, ID-token hint, and granted scopes. ChatGPT credentials use the app's encrypted settings path.
- Refresh uses form encoding, saved issued client ID, and resource. Per-provider refresh locking serializes refresh-token use.
- Sign-out attempts renewable-session revocation using the discovery document's revocation endpoint before local credentials are cleared. Failure to confirm remote revocation is reported rather than silently treated as success.

### Inference and model discovery

- Model discovery uses `GET https://api.openai.com/v1/models` and exposes only entries with `visibility=list`.
- Inference uses `POST https://api.openai.com/v1/responses` with Bearer authorization.
- SIWC requests use `store=false` and streaming. The provider's `generateText` path also consumes the streaming path.
- The SIWC capability profile suppresses unsupported sampling parameters, custom request bodies, prompt-cache keys, encrypted reasoning payloads, and unsupported image-generation tools.
- Built-in web search is emitted only as the supported `web_search` tool when selected by the model.
- Function/custom tools are grouped under the `rikkahub` namespace.
- Account quota is intentionally unavailable; no undocumented ChatGPT backend quota endpoint is used.

### Credential portability

- Portable settings backup strips ChatGPT OAuth credentials and the saved registration mapping. The user must sign in again after restoring.
- The host identifier is kept in `noBackupFilesDir` and is not part of portable settings.
- Backups created before credential sanitization are not retroactively sanitized and must still be treated as sensitive.

## Verification evidence and remaining gaps

### Deterministic source tests now present

`ChatGPTAuthTest` contains verifier tests for:
- Valid RSA/JWKS signature and claims.
- Tampered signature.
- Unknown signing key ID.
- Wrong issuer.
- Wrong audience.
- Invalid authorized party for multiple audiences.
- Expired token.
- Nonce mismatch.
- Unsupported signing algorithm.

The same test class also covers registration URL parameters, returning-registration hints, refresh request shape, required plan-use scope, subject binding, and preservation of registration metadata after local sign-out.

**Correction to the previous audit:** deterministic cryptographic verifier tests are no longer missing. The tests are source/unit tests, not live OpenAI authentication tests. Several rejection tests use broad `Exception` expectations; exact failure-type assertions and explicit JWKS key-rotation coverage remain worthwhile test-quality improvements.

`ProviderAccountManagerTest` also contains controlled mock-HTTP lifecycle coverage for refresh completion after caller cancellation, persistence of the rotated refresh token, sign-out serialization against refresh, revocation-before-local-clear, retry/reporting when remote revocation returns 5xx, and stale-account protection. These tests demonstrate the local lifecycle logic against a deterministic fake endpoint; they do **not** demonstrate that OpenAI's live endpoints accept the flow or that production revocation semantics are identical.

### P1 — external acceptance gaps, not confirmed source defects

1. Perform one controlled live SIWC registration and inference acceptance test with an eligible account. CI cannot prove that the live service accepts registration or that inference reaches `response.completed`.
2. Live refresh-token rotation and remote revocation acceptance remain unverified against OpenAI. The local lifecycle is already covered by deterministic mock-HTTP tests in `ProviderAccountManagerTest` (including rotation persistence, cancellation, sign-out ordering, and remote-revocation failure reporting). Do not duplicate those tests without a specific missing case.
3. A separate live MCP OAuth authorization and token-exchange acceptance test is also not evidenced by the current unit tests. DNS, issuer, and endpoint policy tests do not substitute for a live provider handshake.

Until these are completed, describe SIWC and MCP OAuth as **implemented with source/unit-test coverage, but not live end-to-end verified**.

## P2 — maintenance findings rechecked against current source

The following earlier findings have materially changed since the previous audit:

- **File imports:** managed content-provider imports now copy through a bounded stream with a 50 MiB ceiling in `FilesManager`. Confirm any other import entry points separately before claiming every ingestion path shares this limit.
- **PDF/document parsing:** PDF input is capped at 16 MiB and extracted text at 2,000,000 characters. PDF parsing still reads the bounded input into memory. Archive-based document limits define 64 MiB input, 16 MiB expanded content, 2,000 archive entries, 500 presentation slides, and a shared 2,000,000-character text budget; parser-specific enforcement should remain covered by tests.
- **Remote image export:** current `FilesManager` code uses HTTPS-only URLs and redirects, public-address DNS policy, a maximum of five redirects, 15-second connect and 20-second read timeouts, a 60-second call timeout, and a 20 MiB response limit.
- **External conversation routing:** `RouteActivity` now parses the external conversation ID as a UUID and ignores invalid values rather than passing them into chat navigation.

Items still requiring a focused review:
- Live generation notifications can expose up to 200 characters of reasoning text or 100 characters of tool input while the app is backgrounded. The feature is user-toggleable; lock-screen exposure depends on device notification privacy settings.
- The current ARMv7 workflow invokes `pnpm install --lockfile=false` even though `web-ui/pnpm-lock.yaml` exists. The lockfile declares format `9.0`, and the workflow pins pnpm `9.15.9`; pnpm's published lockfile specification identifies `9.0` as the v9 format. Therefore, the format number alone does not explain the bypass. The workflow comment does not include the original pnpm error, and the actual mismatch remains **unknown**. Capture the exact pnpm error in an isolated remote diagnostic before changing the install command; do not switch blindly to `--frozen-lockfile` or regenerate the dependency graph.
- The previous broad-CORS and agent-tool stack-trace observations were not re-audited in this pass. Do not treat them as confirmed fixed or confirmed vulnerabilities without a fresh source review.

These P2 items are not confirmed crashes, data loss, or exploitable vulnerabilities. Do not expand the current Release gate with arbitrary limits or behavior changes without a documented product decision and regression tests.

## Release and compatibility boundaries

- Preserve application ID, permanent signing certificate, Android API 27 compatibility, and `armeabi-v7a` native ABI.
- Do not migrate users by deleting existing ChatGPT provider data. Existing credential and registration records must remain readable.
- SIWC tokens must remain local and user-controlled. Do not expose a general-purpose API for unrelated third-party use, share another user's plan, or enable account rotation/usage-limit evasion.
- The app must obtain express user authorization before any background use of the connected plan.
- A successful CI build is not a substitute for live SIWC/MCP acceptance or device validation.

## Official references

- Registration and sign-in: https://developers.openai.com/siwc/token-sharing-open-source/sign-in
- Accounts and sessions: https://developers.openai.com/siwc/token-sharing-open-source/profiles-and-sessions
- Models and inference: https://developers.openai.com/siwc/token-sharing-open-source/models-and-inference
- Preview limitations: https://developers.openai.com/siwc/token-sharing-open-source/preview-limitations
- SIWC Terms: https://openai.com/policies/sign-in-with-chatgpt-terms/revisions/2026-11-04/
- pnpm lockfile v9.0 specification: https://github.com/pnpm/spec/blob/master/lockfile/9.0.md
- pnpm install/frozen-lockfile behavior: https://pnpm.io/cli/install

## Identity decision

The project owner approved `RikkaHub ARMv7` as the SIWC `agent_name_hint` on 2026-11-26. Keep this exact identity consistent for first-time registration.

## Targeted source recheck — 2026-11-29

A focused source review was performed at repository HEAD `54c9eb1c75458899095ec2ff5123ef3244645375` for the remaining SIWC, MCP OAuth, RootFS recovery, and notification privacy observations.

- **SIWC:** source still enforces RS256/JWKS signature, issuer, audience/authorized-party, expiry, nonce, subject, and required direct-use scope. Existing deterministic verifier and account-lifecycle tests remain present. No new source defect was established by this review. Live registration, inference, refresh rotation, and revocation remain external acceptance gaps.
- **MCP OAuth:** source validates HTTPS issuer and metadata endpoints, uses a no-redirect public-DNS discovery client, checks metadata issuer equality, preflights the external authorization endpoint host, and validates authorization response issuer when supported. Existing issuer and DNS policy tests remain present. No live authorization/token exchange was performed; this review does not establish live provider interoperability.
- **RootFS:** installation is executed under the per-workspace maintenance gate, waits for active RootFS leases, and attempts backup recovery before downloading/extracting/activating a replacement. Existing tests simulate the interrupted rename window using temporary directories. A real process-kill/power-loss test on production app storage remains unverified. No RootFS source change is justified by this source-only pass.
- **Notifications:** both `enableNotificationOnMessageGeneration` and `enableLiveUpdateNotification` default to `false`. When explicitly enabled, the live-update preview can include up to 200 characters of reasoning or writing text, or 100 characters of tool input. The notification builder defaults to `VISIBILITY_PRIVATE`; actual display remains subject to Android notification-channel and device privacy settings. Treat this as a user-controlled privacy tradeoff, not as default-on exposure. No behavior change was made.
- **Backup privacy:** existing deterministic tests assert portable backup removes ChatGPT OAuth credentials and registration metadata without mutating live settings. This does not retroactively sanitize older backups.

The older broad-CORS and agent-tool stack-trace observations are still not conclusively re-audited. Repository code-search returned no usable matches in this pass, so their status remains **unknown**; absence of search results is not evidence that the issues are absent.

**Decision:** no application-source patch and no Release workflow run are warranted by this targeted review. Keep live acceptance and production interruption tests as explicitly open validation items. Do not describe the entire security phase as fully certified.
