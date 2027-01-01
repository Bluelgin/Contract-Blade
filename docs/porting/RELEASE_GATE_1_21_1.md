# Contract Blade 1.21.1 release gate

Scope: original NeoForge port on Minecraft 1.21.1, Java 21, NeoForge 21.1.228,
TLM 1.5.3 and optional SlashBlade Resharpened 2.2.1. Akatsuki and Blade Tetra
remain explicitly deferred. This is not authorization to publish or merge.

## Launch scope decision — 2027-01-01

The author has temporarily deferred only the exclusive White/Black Fox SlashBlade routes in 1.21.1. Ordinary SlashBlade contracts remain in scope, alongside ordinary TLM capture, recall, mastery, interiors and other non-exclusive content. Forge 1.20.1 remains unchanged. No new shrine offering generation/claim, Black Fox challenge admission, or exclusive SA/SE/growth is admitted by default; a developer-only JVM opt-in or existing isolated shrine fixture keeps development possible. Existing identities, registered resources, return, transfer, withdrawal and transaction recovery are preserved. Old developer save support is not a promise of Forge-to-NeoForge migration.

The below fox-specific checks remain an archived reopening checklist, not release gates for the deferred routes. Existing receipt and safe return integrity still matter.

## Player-preview build boundary (candidate only)

The ordinary build remains `DEV-INCOMPLETE` and keeps the existing disposable fixtures. The explicit `-PnativePlayerPreview=true` build uses `build/player-preview`, version `1.2.2-beta.1`, compile-time disabled developer admission and no fixture item registrations, fixture commands or fixture-only class/assets in its JAR. Its artifact verifier rejects missing internal class dependencies, external mod JARs, incorrect metadata and developer-enabled bytecode. Formal contract data components and ordinary recovery commands remain intact. The production classes historically named `PortContractLifecycleTrial`, `ProbeSpiritVeinItem` and `BlackFoxTrialClientRenderers` are real runtime gameplay/renderer implementations, not fixture-only and must not be stripped by name. Developer fixture-only item worlds are unsupported; this preview is for new NeoForge worlds. A successful preview package is **not** clearance to publish. Real in-scope acceptance and exact dependency/profile documentation remain necessary.


Use a clean server, clean client, and copies of any real worlds for acceptance.
A disposable RCON fixture is not a connected player's playthrough. A working
optional SlashBlade server is not a substitute for a boot without SlashBlade.
The older parity table is a historical audit; weigh newer proof by exact SHA.

| Release check | Current state |
| --- | --- |
| Ordinary contract and migration within NeoForge | Existing native server and earlier client evidence. Re-run paired client/server smoke on the exact final JAR; include a bound maid, accessories and a reconnect. |
| White Fox and Manka | Shrine acquisition, native TLM status, White Fox migration/SE and Manka's four forms have native fixtures. Recheck client play, all activation paths, audiovisual feedback and persistence. |
| Interior | Real native dimension, plot generation and resident save/restore exist. Verify real player travel, capacity/invalid carriers and safe exit after death or disconnect. |
| Black Fox trial and settlement | Real seal/terminal core; victory, unchanged losses, arena ownership, original stand and durable unique binding tested through restarts on 3c9dae7. Root remains gated. |
| Black Fox Sword Core | Native charge/deploy, basic phantom barrage and original B1–B7 Combo B are implemented behind the experimental gate. The Forge priority and growth profiles now drive scoped mastery reactions; native Drive, vertical Drive and WaveEdge emitted and damaged a real hostile in dedicated fixtures. The original Sword Core shell/orbits were seen in the integrated client. Still verify all mastery reactions and variants in player-driven combat, not just fixtures. |
| Black Fox handoff | Trial-only stand-to-inventory handoff uses the same journal on dedicated servers and the integrated world host. Integrated recovery requires both login save sources. LAN guests and default access remain gated; the scripted fight does not satisfy manual playthrough acceptance. |
| Black Fox visuals and end-to-end | Original SlashBlade OBJ seal/final core and minor cuts replace the temporary block markers. Seal and final core were observed in a connected software-rendered client. Original Boss model, motion/Combo B/iaido animation set and blade/sheath locators replace the temporary humanoid. The original player Sword Core shape and orbits also display on a software-rendered client. Remaining custom skill effects are still open. A connected integrated client exercised sleep/entry/return/claim on both dependency profiles below. On the pinned profile, physical use/release and post-victory save/rejoin also passed using a packaged development JAR. The fight is still accelerated by a fixture; manual combat on the final JAR remains open. |
| Version and migration packaging | Keep DEV-INCOMPLETE until the in-scope gates pass. Publish supported dependency versions and limits. Never advertise automatic Forge 1.20.1 world conversion without verified, backed-up migration on a real old save. |

## Void ritual increment
The 1.21.1 experimental entry is now the [Void Ritual](BLACK_FOX_VOID_RITUAL.md),
not regular sleep: offer a player-supplied Black Fox, prime it with a Ghast Tear
and approach after opting in. This creates only a reversible world-view matte
until the party walks through a fixed, depth-tested slit in the original shrine.
At its edge a local shader displaces the actual scene. No movement, charge or
match admission is performed merely by approaching the blade. The owner is the only blade recipient; guests get
a return route and the witness advancement. Earlier sleep sessions below are
historical evidence, not instructions to start the new ritual.

## Sword Core increment

The first executable build attaches `maid_weapon:sealed_sword_core` to
native SlashBlade charge selection plus its accepted combo click. The demo
activation and original stand pickup are both trial-only; nothing unlocks by default. The release is
bound to the held original blade, owner and server tick. It uses the original
20 Proud Soul and 5% resonance summon prices; attacks share Forge's half-open
20-tick upkeep window at 1% rather than charging each sword or target. A
disallowed target cannot consume the allowed target's damage; stale or
unrecognized shots are rejected, including after a restart. The original
duration and deployment delay come from the Forge timeline. Native projectiles
are used for the base barrage. At mastery five, a later accepted native charge
switches to Combo B (30 Proud Souls, no extra resonance, shared 1% upkeep).
The isolated sword actor shares the boss's native B1–B7 driver, but only
executes against its selected hostile. Native damage, bystander isolation,
same-tick fee protection and actor/projectile cleanup are checked by the
`NATIVE_BLACK_PLAYER_COMBO_PASS` fixture. It is not a client playthrough.

Integrated world host saves require separate proof: the vanilla login path
prioritizes `level.dat / Data / Player` over the UUID player file. Confirming
only the latter must not authorize an integrated host claim. The adapter verifies both files before the claim receipt. See the integrated-host test in [Black Fox travel](BLACK_FOX_TRAVEL.md).


## Connected integrated acceptance profiles

The packaged development JAR passed the disposable shrine-to-SA fixture
on NeoForge 21.1.228 with the pinned TLM 1.5.3 / Resharped 2.2.1 and, in a
separately installed profile, [TLM 1.5.4](https://modrinth.com/mod/touhou-little-maid/version/OWz8ZVwo) /
[Resharped 2.2.2](https://modrinth.com/mod/slashblade-resharped/version/2.2.2-1.21.1).
The build dependencies stay pinned; this is compatibility evidence only for
the tested flow, not a guarantee for every feature or arbitrary modpack.
The no-SlashBlade dedicated smoke also passed its native TLM save/restart.

### Key-driven charge and world reload (pinned profile)

The connected survival host entered the shrine trial through real bed sleep;
the fixture accelerated the boss and final core damage. After the normal
return and original stand handoff, the fixture stopped before SA execution.
The client selected the claimed blade and held/released its ordinary use
button. `NATIVE_BLACK_HOST_RITUAL_INPUT_PASS` verifies the real release created
a formation and spent exactly 20 Proud Souls. After **Save and Quit** and
reopening the same world, `NATIVE_BLACK_HOST_RITUAL_RELOAD_PASS` verified one
matching blade, the same native SA and the paid balance, with no live
formation carried across saves. The verification commands only exist under
the isolated host fixture flag; they do not enable ordinary world access.

### Sword Core mastery regression

The NeoForge adapter builds the original Forge growth profile and priority logic
from source instead of maintaining a second table. The server tracks expiring
marks, bounded chains and retaliatory targeting inside one formation. Dead or
ineligible targets, a removed original blade and stale projectiles cannot
continue the formation. Drive, vertical Drive and WaveEdge use the actual
SlashBlade callbacks; WaveEdge spends two projectile slots and shares the
existing upkeep window. The growth verification marker
`NATIVE_BLACK_SWORD_GROWTH_PASS` requires all three variants, both drives from
the WaveEdge call, a real Drive hit on the selected hostile and cleanup. It
runs after the victory-receipt restart and Lv5 Combo B check; it does not
claim a manual high-mastery playthrough.

### Held stat growth and fixture isolation

White Fox's original-home health and attack-speed multipliers and Black Fox's
original-blade attack multiplier use the same values as Forge. The modifiers
are transient and keyed, not written into the item. Dedicated fixtures reject
a foreign current-looking copy, verify clearing on unequip, and show no
stacking on repeated refresh. Ordinary gameplay and restart verification
commands are registered only when the corresponding disposable-server flag
is enabled by the smoke harness.

### Clean production-loader smoke

The packaged build from `822511f` (SHA-256
`abd192231d3eee67ab763d93eefdbb45b3d308c01e919942140e9219612d82f1`)
was used unchanged in standalone production NeoForge 21.1.228 with TLM 1.5.3
and Resharped 2.2.1, without any Contract Blade test or trial flags.
The client used a fresh Normal survival world with commands disabled, moved,
saved and rejoined at the saved position. A separate dedicated server
registered both custom dimensions, rejected the fixture commands and
cleanly saved and rebooted the same world. The JAR also passed the
dedicated round trip with no optional SlashBlade installed (with explicit
fixture mode). A custom-dimension world can still show vanilla's
experimental-world acknowledgement; this is not the Black Fox trial flag.

These are launch/restart and fixture results, not release clearance.
The Black Fox trial remains opt-in. A survival fight without scripted
damage, multiplayer assessment, and the final client gameplay pass for
White Fox, Manka and Interior are still required.

### Additional source reuse and unaccelerated entry/retreat

NeoForge no longer maintains 23 extra copies of the Black Fox encounter
classes. Twenty-two compile to identical class bytes after sourcing them
from Forge. The fight state machine uses the original timing constants, and
its executable instructions and both enums match the previous native build.
The Forge source tree is unchanged.

A disposable Normal survival client entered by physically right-clicking the
bed. Setup supplied the recognized shrine offerings and normal enchanted
equipment; it did not advance the fight or set the boss's health. Native
player attacks reduced the boss from 400 to 371.93 HP. The ordinary
`/foxchallenge leave` route returned the player to the overworld, and the
original blade was observed back on its matching stand with count one and
its original SA. This verifies live entry, combat and retreat, not a win or
the multiplayer release gate.

### Interior re-entry and Manka overlay regression

A production dedicated test caught a second-visit failure: NeoForge accepted the
resident maid in its entity manager, but the player's destination chunk was not
yet tracked by the UUID lookup. The old code treated that temporary invisibility
as a failed add. The backed-up test world contained both the already-published
maid and a pending manifest journal for that same UUID. Publication now relies
on the actual add result and the candidate's NeoForge addition state, with
identity and binding rechecked. The dedicated fixture asserts that a genuinely
accepted, not-yet-visible maid commits its live lease. Existing ambiguous or
pending records are not automatically promoted, discarded, or respawned.

The shared Manka wheel already paints its own translucent background and has
no vanilla widgets. It no longer calls the vanilla screen renderer after
drawing the wheel; on 1.21.1 that call applied the menu blur over the completed
overlay. The geometry, bindings, selection and ability costs are unchanged.

### Interior death-drop recovery

Default death rules still drop the real items. After a successful interior
recall, the server records the affected plot, the current stored contract
reference and the UUID/coordinates of the one matching vanilla item entity.
It does not cancel the death drop, keep the weapon in the respawn inventory,
or store a second item snapshot. Missing, canceled and ambiguous drops do not
authorize a replacement.

The owner can use the clickable respawn hint or `/contractinterior recover`
from the overworld without a spare key. The recovery visit does not manifest
a maid, generate terrain, or permit building, attacking entities, or opening
interior containers. Pick up the original using normal pickup and use
`/contractinterior exit` to return. An exact match to the recovered carrier
clears that plot's receipt upon exit; other plots are unaffected. If entity
tracking never shows the original, the visitor returns safely without a
replacement. Normal despawn, destruction, rules added by other mods and
abrupt interruption do not guarantee recovery. The optional receipt list
does not grant access to old deaths for which no drop was recorded.

### Contract intake parity

The dedicated Maid Blade family accepts an unbound main-hand right-click
as the shortcut around the altar. A rejected capture does not fall through
to the TLM inventory, and a bound blade leaves the ordinary interaction alone.
Ordinary SlashBlades and native weapons use the altar's soul-slab path, not the
shortcut. The native fixture exercises slot admission, infusion, preservation of
SlashBlade state and maid identity/inventory, manifest/recall, extraction, and
rejection of a stale copy. This is not support for every external combat mod.

A paid White Fox offering is independent of model-pack availability. When its
cosmetic model is not registered, the native TLM model is used but the same
White Fox grant and original-home checks apply. The native fixture separately
exercises the normal fox model, missing art, a foreign payer, and duplicate
claims. It does not reconstruct an already ambiguous persisted claim.

Optional ordinary weapon and battle-provider scope: [NeoForge weapon providers](NATIVE_WEAPON_PROVIDERS.md).
