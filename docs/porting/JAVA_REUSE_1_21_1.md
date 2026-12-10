# 1.21.1 Java source reuse

Count the Java compilation inputs for NeoForge's main source set. Count each
file and nonblank line once (comments are included). Exclude test source
sets, artwork, data packs, generated assets, external libraries, and the
unused parts of the retained Forge source tree. Classes compiled into the
development JAR, including its opt-in fixtures, stay in the denominator.

| Category | Before, PR #38 at `b83050c` | With the reuse manifest |
| --- | ---: | ---: |
| Generated from canonical Forge Java | 36 files / 1,217 lines | 78 files / 3,639 lines |
| Source shared with the Forge domain branch | 9 / 356 | 9 / 356 |
| Versioned in NeoForge's source directory | 225 / 16,820 | 183 / 14,398 |
| Total | 270 / 18,393 | 270 / 18,393 |
| One maintained source | 45/270 files (16.67%); 1,573/18,393 lines (8.55%) | 87/270 files (32.22%); 3,995/18,393 lines (21.72%) |

The 42 moved files (2,422 lines) already matched Forge apart from package and
import declarations. They count as old-code copies **before** the refactor
and single-source reuse **after** it, never both. This does not imply the
remaining 183 files were written from scratch: many are actual loader and
game-version adaptations. No similarity estimate is charged as exact reuse.

| Generated subsystem | Files | Nonblank lines |
| --- | ---: | ---: |
| Black Fox arena, combat, timing and presentation | 43 | 1,693 |
| Manka/Danmaku patterns, targeting, budgets and input/UI | 16 | 657 |
| Ability definition/registration and White/Black Fox growth profiles | 8 | 357 |
| Interior terrain, themes, arrival and offline activity | 7 | 789 |
| Companion dialogue and deployment effects | 2 | 62 |
| White Fox guard runtime | 1 | 65 |
| Resonance payment window | 1 | 16 |

The nine shared-domain files comprise the ability engine and soul recovery
policy, mastery progression and monster tiers, oath rules, and four
resonance/vein classes. This exact shared domain is configured in the
[Forge Java 17 integration branch](https://github.com/Bluelgin/Contract-Blade/tree/c9ee4ff785b29205490a4d174aa2dc287b9c4b0d).
Every one of the 78 legacy source files also matches that Forge revision
byte for byte. The NeoForge generator applies no method or field edits;
platform persistence, networking, registration bridges, and native TLM
integration stay on their own side.

The [manifest](../../tools/porting/forge_reuse_manifest.json) lists every source
and destination. After building, verify the generated Java and print the
current totals:

```sh
python3 tools/porting/audit_reuse.py --verify-generated
python3 tools/porting/audit_reuse.py --verify-generated --json
```

The optional `--verify-forge-ref` additionally checks against a locally
available Forge commit. Comparing the built JAR before and after this exact
copy consolidation found all 574 non-directory entries identical. This is
maintenance and parity evidence, not new gameplay functionality or release
clearance.
