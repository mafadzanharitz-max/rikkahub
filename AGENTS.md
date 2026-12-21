# Repository Guidelines

## Project Overview

RikkaHub is a native Android LLM chat client that supports switching between different AI providers
for conversations.
Built with Jetpack Compose, Kotlin, and follows Material 3 Expressive (MD3 Expressive) design language.

## Design Language

The UI follows Material 3 Expressive. New and reworked screens should match it rather than the older baseline
Material 3 look (cards with dividers, plain forms).

- The app theme is `MaterialExpressiveTheme` (app/src/main/java/me/rerere/rikkahub/ui/theme/Theme.kt); prefer the
  expressive variants of components, shapes (`MaterialShapes`), emphasized typography (e.g. `titleSmallEmphasized`)
  and motion from `androidx.compose.material3` over hand-rolled equivalents.
- Settings-style and form pages use segmented groups via `CardGroup` (
  app/src/main/java/me/rerere/rikkahub/ui/components/ui/CardGroup.kt) instead of a card with dividers.
- Favor larger corner radii, filled/tonal containers, and whole-row click targets.

## Build, Test, and Development Commands

> These commands document available Gradle tasks; they are not authorization to run them. Follow `docs/engineering/skill.md` for build approval, CI cost controls, and validation policy. Never ask the project owner to run builds, install dependencies, or perform heavy tests on the target Android phone/Termux. Use a remote environment when execution is necessary.

```bash
./gradlew assembleGithubDebug    # 构建 GitHub 渠道的 Debug APK
./gradlew assembleGithubRelease  # 构建 GitHub Release / 每日构建用的 APK
./gradlew bundlePlayRelease      # 构建上架 Google Play 的 AAB
./gradlew test                   # 运行所有模块的 JVM 单元测试
./gradlew lint                   # 运行 Android Lint
./gradlew spotlessApply          # 用 ktlint 格式化相对 origin/master 改动过的 Kotlin 文件
./gradlew spotlessCheck          # 只检查格式不改文件
```

App 有一个 `distribution` 维度的 product flavor：`github`（默认）和 `play`，共用同一个 applicationId。
渠道差异用 `BuildConfig.IS_PLAY_STORE` 判断（如 Play 版不检查更新、不显示更新提醒）。

## Module Structure

- **app**: Main application module with UI, ViewModels, and core logic
- **ai**: AI SDK abstraction layer for different providers (OpenAI, Google, Anthropic)
- **common**: Common utilities and extensions
- **document**: Document parsing module for handling PDF, DOCX, PPTX, and EPUB files
- **material3**: Material color utility extensions used by the app UI
- **ui**: Reusable Compose UI components that do not depend on app logic
- **search**: Search functionality SDK for multiple providers (Exa, Tavily, Zhipu, Bing, Brave, SearXNG, and others)
- **speech**: Speech module for TTS and ASR implementations
- **web**: Embedded web server module that provides Ktor server startup function and hosts static frontend build files (
  built from web-ui/ React project)
- **workspace**: Sandboxed per-workspace file system and shell execution environment exposed to the AI as tools.
- **terminal**: Terminal emulator core taken from termux-app's `terminal-emulator` (package `com.termux.terminal`, kept
  binary compatible with the `terminal-view` aar). `TerminalSession` runs over a `TerminalTransport`: local PRoot
  terminals use `LocalPtyTransport`, SSH workspaces use the app's `SshTerminalTransport`. Origin and local changes are
  listed in terminal/README.md.

## Concepts

- **Assistant**: An assistant configuration with system prompts, model parameters, and conversation isolation. Each
  assistant maintains its own settings including temperature, context size, custom headers, tools, memory options, regex
  transformations, and prompt injections (mode/lorebook). Assistants provide isolated chat environments with specific
  behaviors and capabilities. (app/src/main/java/me/rerere/rikkahub/data/model/Assistant.kt)

- **Conversation**: A persistent conversation thread between the user and an assistant. Each conversation maintains a
  list of MessageNodes in a tree structure to support message branching, along with metadata like title, creation time,
  update time, pin status, chat suggestions, optional conversation-level system prompt, and prompt injection bindings.
  Once a conversation is persisted it also holds a `ConversationConfig` snapshot (chat model, reasoning level, search,
  MCP servers, workspace, skills) taken from the assistant; from then on chat-page changes to those settings stay on
  the conversation, and code should read them through `Settings.getAssistantOf(conversation)` /
  `Settings.getChatModelOf(conversation)` instead of the assistant directly. Once loaded, the in-memory
  `ConversationSession` is the single source of truth: change a conversation through `ChatService` (which applies
  `session.update { latest -> ... }` and then `flush()`), never by saving a whole `Conversation` snapshot or one read
  back from the database; deleting also goes through `ChatService` so a running generation cannot re-insert it. (
  app/src/main/java/me/rerere/rikkahub/data/model/Conversation.kt,
  app/src/main/java/me/rerere/rikkahub/data/model/ConversationConfig.kt,
  app/src/main/java/me/rerere/rikkahub/service/ConversationSession.kt)

- **UIMessage**: A platform-agnostic message abstraction that encapsulates chat messages with different types of content
  parts (text, images, documents, reasoning, tool calls/results, etc.). Each message has a role (USER, ASSISTANT,
  SYSTEM, TOOL), creation timestamp, model ID, token usage information, and optional annotations. UIMessages support
  streaming updates through chunk merging. (ai/src/main/java/me/rerere/ai/ui/Message.kt)

- **MessageNode**: A container holding one or more UIMessages to implement message branching functionality. Each node
  maintains a list of alternative messages and tracks which message is currently selected (selectIndex). This enables
  users to regenerate responses and switch between different conversation branches, creating a tree-like conversation
  structure. (app/src/main/java/me/rerere/rikkahub/data/model/Conversation.kt)

- **Message Transformer**: A pipeline mechanism for transforming messages before sending to AI providers (
  InputMessageTransformer) or after receiving responses (OutputMessageTransformer). Transformers can modify message
  content, add metadata, apply templates, handle special tags, convert formats, and perform OCR. Common transformers
  include:
  - TemplateTransformer: Apply Pebble templates to user messages with variables like time/date
  - ThinkTagTransformer: Extract `<think>` tags and convert to reasoning parts
  - RegexOutputTransformer: Apply regex replacements to assistant responses
  - DocumentAsPromptTransformer: Convert document attachments to text prompts
  - Base64ImageToLocalFileTransformer: Convert base64 images to local file references
  - OcrTransformer: Perform OCR on images to extract text

  Output transformers support `visualTransform()` for UI display during streaming and `onGenerationFinish()` for final
  processing after generation completes.
  (app/src/main/java/me/rerere/rikkahub/data/ai/transformers/Transformer.kt)

## Internationalization

- String resources are usually located in `app/src/main/res/values*/strings.xml`; feature modules such as `search`
  may also maintain their own `values*/strings.xml`
- Use `stringResource(R.string.key_name)` in Compose
- Page-specific strings should use page prefix (e.g., `setting_page_`)
- If the user does not explicitly request localization, prioritize implementing functionality without considering
  localization. (e.g `Text("Hello world")`)
- Add, translate, or clean up Indonesian strings with `scripts/translate_indonesian.py`.
- Keep `app/src/main/res/values/strings.xml`, `values-in/strings.xml`, and `values-id/strings.xml` key sets and translated entries synchronized; update `EXPECTED_TOTAL_KEYS` in the script when the resource key count changes.
- Do not require the `tools/i18n` CLI, Bun, or `OPENAI_API_KEY` for this workflow.

## RikkaHub ARMv7 engineering authority

CHIEF 😎 is the project owner and highest decision authority for RikkaHub ARMv7. Every direct instruction from CHIEF 😎 authorizes the requested project work and may be executed against production code without revalidating it against `ROADMAP.md`, reopening closed roadmap decisions, or substituting a passive audit/checkpoint for the requested implementation.

Repository documents remain useful technical context, not veto gates against a direct owner instruction:
- `docs/engineering/ROADMAP.md`: project scope and planning reference; follow explicit, newer owner decisions when they differ.
- `docs/engineering/skill.md`: engineering practices and operational guidance where applicable.
- `docs/engineering/final-acceptance-lock.md`: 5/5 CLOSED / LOCKED; do not modify or reopen unless CHIEF 😎 explicitly instructs it.
- `docs/engineering/roadmap-handoff.md`: historical evidence and recovery context only.

Preserve the production target: Android API 27 minimum and ARMv7 / `armeabi-v7a`. Never ask CHIEF 😎 to run builds, compiles, install heavy dependencies, or perform heavy tests on the Samsung phone/Termux. Use GitHub Actions or another remote environment for build and test verification.

When CHIEF 😎 explicitly requests a code or repository change, implement the requested scope directly. Do not turn implementation requests into audit-only reports or require roadmap reconciliation first.

## Zero-Typo & Signature Verification Protocol

Use focused source inspection to make changes accurately, not as a reason to delay an explicitly requested implementation. Read the target file and the directly relevant definitions or call sites needed to preserve signatures, imports, types, and behavior. Do not claim unverified facts or invent APIs.

- Koin DI: use explicit generic resolution such as `get<WorkflowDAO>()`; in `DataSourceModule.kt` and test modules, do not use ambiguous untyped `get()` calls.
- JUnit 4: every `@Test` method using `runBlocking` must declare its return type explicitly as `: Unit`.
- GitHub API execution: when terminal access is unavailable and CHIEF 😎 requests implementation, do not stop at an audit/checkpoint. In the same work turn, create the required blob(s), tree, commit, and update the target branch ref using the supplied expected HEAD. Keep the change scoped and coherent; do not require inspection of every repository caller before committing a bounded change.
- CI verification: `armv7a-ci.yml` / GitHub Actions is the remote verifier for compilation and tests. A commit may be pushed before CI completes; report the actual workflow status afterward and correct failures based on their logs. Never claim CI passed before completion.
- Commit discipline: prefer one coherent commit for the requested scope. Split only when technically necessary or explicitly requested; do not fragment small related changes into repeated audit and commit cycles.
- Before pushing, verify the edited content and expected branch HEAD. After pushing, report the actual commit SHA and verify the resulting branch head. If the expected HEAD has moved, inspect the new head and reconcile rather than force-overwriting unrelated work.
- If a required API detail cannot be established from the focused source inspection, state precisely what remains unknown and avoid fabricating that detail; continue with independent, safe portions of the requested change where possible.
