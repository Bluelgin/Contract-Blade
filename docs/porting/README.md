# Contract Blade — NeoForge 1.21.1 port

> **IN PROGRESS / NOT FOR PLAY.** The current branch builds an incomplete native gameplay adapter, **not** a replacement for the 1.20.1 Forge mod.

## Branch and toolchain contract

- 1.20.1 Forge source of truth: master, Java 17, ForgeGradle, unmodified.
- Long-lived NeoForge target: 1.21.1-neoforge, Java 21, NeoForge 21.1.x.
- Integration PR head: port/1.21.1-neoforge; PR base: 1.21.1-neoforge.
- Base commit: d1429a46492783c4e773d6ccb17b606ca48f5113.
- Upstream requirement: TLM 1.5.3 NeoForge for 1.21.1.
- Do not merge any NeoForge migration directly into master.

## Current development slice

The source of the existing mod remains untouched under src/main/java
and src/main/resources. The NEW Gradle build selects only src/port/java and
src/port/resources. This deliberately preserves the old code for comparison
while compiling a small modern NeoForge + TLM API probe.

The mod now uses maid_weapon for implemented formal content. Test-only items remain in maid_weapon_port_probe.
It must NEVER be distributed as a gameplay mod or used to upgrade a world.
The normal contract-table flow is now implemented; full feature parity is not claimed. See [current delivery and evidence](NATIVE_GAMEPLAY_DELIVERY.md).

Current native architecture: see [NATIVE_ARCHITECTURE.md](NATIVE_ARCHITECTURE.md). The current lifecycle uses native component references and world snapshots; the following older experiments are retained as migration fixtures.

Implemented exploration:
- A version-specific Data Components CUSTOM_DATA reader/writer skeleton.
- An explicit whitelist of known contract root keys, foreign-key preservation.
- A bounded, CRC-checked legacy GZIP envelope verifier (not entity deserialization).
- A compile-time probe for TLM ILittleMaid/LittleMaidExtension/BaubleManager.
- Java 21 build, CI definition, unit tests and legacy blocker inventory.

## Commands

    python3 tools/porting/check_probe.py
    python3 tools/porting/audit_legacy.py
    ./gradlew --no-daemon build
    ./gradlew --no-daemon runServer

Full TLM + resource runtime testing is a separate mandatory gate.

## Build migration phases

M0: establish toolchain and TLM API, integrity of legacy envelope.
M1: full registry parity, all stored contract keys, true old NBT codec,
    world SavedData, datafixes and failure semantics.
M2: TLM capture/manifest/recall/soul-talisman, identity ledger and equipment.
M3: Resonance, oath, black/white fox, Manka, interiors and client.
    Akatsuki, its exclusive soul/debt chain and Blade Tetra integration are
    deferred from the 1.21.1 launch scope; Forge and shared growth stay intact.
    See COMPATIBILITY_1_21_1.md for the dependency decision.
M4: Optional integrations, dedicated server, client, multiplayer, golden worlds.
M5: Finish in-scope formal registry parity and data safety gates;
    publish beta with explicit save migration status.

See SAVE_COMPATIBILITY.md, ACCEPTANCE.md and MAINTENANCE.md.

## Developer-only native lifecycle trial (NOT for production worlds)

The temporary \`maid_weapon_port_probe:contract_carrier\` item is for a
**disposable NeoForge 1.21.1 test world only**. Right-click an owned TLM maid to
run a guarded world-stored full-snapshot capture, then use on an empty block-adjacent
position to manifest. The server owns the UUID, owner and binding checks.
A global probe-only SavedData journal and per-capture ticket reject duplicate or stale carriers and leave
crash-interrupted handoffs blocked pending reconciliation.

The CI command \`contractportverify\` first tests an in-memory native round
trip, then spawns a synthetic maid in its disposable test world and verifies
capture/manifest, inventory quantity, UUID and duplicate-item rejection.
**Even if the native test passes, this is NOT proof of crash safety or
1.20.1 save upgrade compatibility.** The probe test uses its own item namespace
and world ledger; do not put it in a survival world.
