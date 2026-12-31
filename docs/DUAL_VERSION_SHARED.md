# Shared domain import (Forge 1.20.1)

> Historical branch-era document. Its branch/sync instructions are superseded by the [one-branch dual-target build guide](development/DUAL_TARGET_BUILD.md). Preserve the evidence and technical context below.

Source baseline: NeoForge port 3ee387b3b99fee7058719fc31e6b62d678e416cc. Identical shared blobs imported without platform code. ForgeGradle compiles shared Java 17 and runs shared tests; the existing Forge payment and legacy pool conversion methods delegate to shared policy, preserving signatures and behavior. Other Forge behavior is deliberately untouched (including accumulator cap-reduction semantics, config, and actual ability implementations). No new registries, save changes or network changes. Separate draft PR and native build required. Future shared-only patches use tools/porting/shared_patch.py.

## Second shared import
Baseline NeoForge 51b6d7460bcab3419553b8961d8822d2fa2e6fc1. Added identical mastery/tier, oath fixed point, soul recovery, spirit cost and tests. The original three growth JSON files move to shared resources (verified identical blob IDs), preserving exact packaged data paths. Forge's default mastery (not custom rules), tier registry, cost scaling, valid oath burn and soul recovery delegate to shared policies; old public APIs/config/save formats remain. Native Forge CI required. Shared patch utility now includes explicitly shared resources, not recipes or platform assets.
