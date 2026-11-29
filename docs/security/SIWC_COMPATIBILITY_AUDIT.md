# Sign in with ChatGPT compatibility audit

Status: **SIWC protocol and public Responses transport are implemented in the current source; live end-to-end acceptance is not yet verified.** This replaces the obsolete P0/legacy-Codex status from the earlier audit.

Audit basis: source at `acaf7c3208cea783d04395dbace6452bd8b9dd84`, reviewed 2026-11-29, plus the current official OpenAI SIWC open-source documentation and Terms. This is a source-level compatibility review, not an OpenAI approval or a live account test.

## Current implementation verified in source

### Registration and authentication

- First-time registration uses `client_id=dynamic_agent_client`, `agent_name_hint=RikkaHub ARMv7`, and a persistent UUIDv4 `ext_agent_host_id`.
- The host ID is stored under `noBackupFilesDir`, outside Android Auto Backup and portable app-data backup.
- Returning sign-in reuses the saved issued client ID and may send the retained ID-token hint and email login hint.
- Authorization uses `https://auth.openai.com/api/accounts/authorize`; token exchange uses `https://auth.openai.com/api/accounts/oauth/token`.
- Each login attempt creates PKCE, state, and nonce values. The loopback callback session validates state; the account manager validates an optional callback issuer and requires the issued client ID for first registration.
- Code exchange uses the issued client ID, the exact callback URI, and resource `https://api.openai.com/v1`.
- ID-token verification checks RS256 signature against the OpenAI JWKS key selected by `kid`, issuer, audience, authorized party for multi-audience tokens, expiry, nonce, and nonblank subject.
- Token-response scopes are authoritative for plan use; `chatgpt.tokens.use.direct` is required before credentials are accepted.
- Credentials retain the issued client ID, issuer, verified subject, ID-token hint, and granted scopes. ChatGPT credentials are stored through the app's encrypted settings path.
- Refresh uses form encoding, the saved issued client ID and resource. Per-provider refresh locking serializes refresh-token rotation.
- Sign-out attempts renewable-session revocation using the discovery document's revocation endpoint before local credentials are cleared. Failure to confirm remote revocation is reported rather than silently treated as success.

### Inference and model discovery

- Model discovery uses `GET https://api.openai.com/v1/models` and exposes only entries with `visibility=list`.
- Inference uses `POST https://api.openai.com/v1/responses` with the account access token as Bearer authorization.
- SIWC requests use `store=false` and streaming. The provider's `generateText` path also consumes the streaming path.
- The SIWC capability profile suppresses sampling parameters, custom request bodies, prompt-cache keys, encrypted reasoning payloads, and unsupported image-generation tools.
- Built-in web search is emitted only as the supported `web_search` tool when selected by the model.
- Function/custom tools are grouped under the `rikkahub` namespace to follow the SIWC preview contract. The stream decoder uses the returned function name to map calls back to local tools.
- Account quota is intentionally unavailable; no undocumented ChatGPT backend quota endpoint is used.

### Credential portability

- Portable settings backup strips both ChatGPT OAuth credentials and the saved ChatGPT registration mapping. The user must sign in again after restoring.
- The host identifier is kept in `noBackupFilesDir` and is not part of portable settings.
- Backups created before the credential-sanitization change are not retroactively sanitized and must still be treated as sensitive.

## Verification evidence and remaining gaps

### Existing source tests

- `ChatGPTAuthTest` covers first-registration URL parameters, returning-registration client ID and login hints, refresh request shape, required plan-use scope, subject binding, and registration preservation after local sign-out.
- `ChatGPTProviderTest` covers public Responses request shape, streaming and no-storage flags, unsupported parameter suppression, public model visibility filtering, and account-registration persistence.
- The ARMv7 Release workflow runs app and module unit-test tasks; Build #232 succeeded before the namespace correction.

### P1 — verification gaps, not confirmed source defects

1. Add deterministic cryptographic tests for valid/invalid JWKS signatures, key rotation, issuer, audience/authorized-party, expiry, nonce, and subject mismatch. Current source performs these checks, but the current test suite does not exercise the complete cryptographic verifier.
2. Perform one controlled live SIWC registration and inference acceptance test with an eligible account. CI cannot prove that OpenAI's live service accepts the flow or that a response reaches `response.completed`.
3. Exercise refresh-token rotation and remote revocation against controlled test responses, including transient failures and account switching.

Until these are completed, describe SIWC as **implemented in source with CI contract coverage**, not as independently certified or fully end-to-end verified.

## P2 — bounded maintenance backlog

These findings are resource/privacy hardening candidates from source inspection. They are not confirmed crashes, data loss, or exploitable vulnerabilities:

- File imports copy arbitrary content-provider streams without an explicit byte ceiling.
- PDF parsing reads the complete file into memory; DOCX/PPTX/EPUB ZIP/XML parsing has no consistent compressed-size, expanded-size, entry-count, or extracted-text ceiling.
- Remote image export in `FilesManager.saveMessageImage` has no explicit connect/read timeout or response-byte limit in the inspected method.
- Web API CORS currently allows any origin. With JWT enabled, the default configuration still requires a configured password and valid JWT; with JWT disabled in localhost-only mode, cross-origin browser access deserves a dedicated threat-model and regression test.
- Exported `RouteActivity` accepts an external conversation ID without visible format validation at the intent boundary.
- Live generation notifications can include a short reasoning excerpt; privacy depends on the user's notification/lock-screen settings.
- Agent tool exception output can include a stack trace in the tool error returned to the model; review whether internal paths and exception details should be sanitized.
- The ARMv7 workflow's web dependency install should be checked for frozen-lockfile reproducibility.

Do not introduce arbitrary file-size limits or alter user-visible import behavior without first choosing documented product limits and testing supported formats. Keep these items out of the current release gate unless evidence raises their severity.

## Release and compatibility boundaries

- Preserve application ID, permanent signing certificate, Android API 27 compatibility, and `armeabi-v7a` native ABI.
- Do not migrate users by deleting existing ChatGPT provider data. Existing credential and registration records must remain readable.
- SIWC tokens must remain local and user-controlled. Do not expose a general-purpose API for unrelated third-party use, share another user's plan, or enable account rotation/usage-limit evasion.
- The app must obtain express user authorization before any background use of the connected plan.
- A successful CI build is not a substitute for a live SIWC acceptance test or device validation.

## Official references

- Registration and sign-in: https://developers.openai.com/siwc/token-sharing-open-source/sign-in
- Accounts and sessions: https://developers.openai.com/siwc/token-sharing-open-source/profiles-and-sessions
- Models and inference: https://developers.openai.com/siwc/token-sharing-open-source/models-and-inference
- Preview limitations: https://developers.openai.com/siwc/token-sharing-open-source/preview-limitations
- SIWC Terms: https://openai.com/policies/sign-in-with-chatgpt-terms/revisions/2026-11-04/

## Identity decision

The project owner approved `RikkaHub ARMv7` as the SIWC `agent_name_hint` on 2026-11-26. Keep this exact identity consistent for first-time registration.
