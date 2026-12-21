# Multi-Search Engine — Device Acceptance

**Status:** ACCEPTED  
**Build:** #287  
**Validated on:** 2026-12-02  
**Target device:** Samsung Android 8.1 / ARMv7 (user-reported)

## Owner device validation

The project owner installed Build #287 and reported all checks as **Bisa**:

1. Application opens normally.
2. Chat history and configuration remain intact.
3. Multi-Search Engine can be enabled.
4. Results from multiple providers are displayed.
5. Duplicate results are handled correctly.
6. Search continues when a provider fails.
7. Legacy single-provider search continues to work.
8. Application remains normal after close and reopen.

No additional issue was reported.

## CI and artifact evidence

- Branch: `hardening/rootfs-transactional-install`
- Commit: `514a78987ed01f9ce89f99193ce2b2f2d7b85fb5`
- Workflow run: [Build #287](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/46845411003)
- Workflow conclusion: success
- Release artifact ID: `15586897159`
- Release artifact SHA-256: `ab9f0bb651a177216aee9175ce1c6000487bfa1995f006554031e5a2e378dfd6`
- ELF validation: 13 native libraries verified as ARMv7
- Release signing: permanent certificate verified; SHA-256 `e03d78eb2eaffe01a278f6d755698065bea6030d7f7ca937ec556345de1b3987`

## Acceptance boundary

This record captures owner-reported device validation plus the referenced CI evidence. It is not an independent instrumentation report or a claim of exhaustive provider-specific coverage. Reopen this feature only for a reproducible regression, a material new security/compatibility finding, or an explicit project-owner decision.
