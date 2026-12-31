# Optional contract weapons on NeoForge 1.21.1

The altar check is independent of a combat task. Only Contract Blade's three
dedicated weapons can capture a maid by right-click. An ordinary winner of the
weapon predicate still needs a real native TLM soul slab, owner authorization
and the normal contract ledger. White/Black shrine originals keep their own
residencies. No third-party mod or art is bundled.

| Provider | Intake | Battle route |
| --- | --- | --- |
| Vanilla / generic | Bow, crossbow, trident, plus each stack's effective NeoForge main-hand attack-damage modifiers | Existing native TLM modes. A modifier added to one stack is no longer ignored. |
| SlashBlade 2.2.x | Original native item class, including derivatives | The user chooses the installed maid task. A projection inherits the authored blade but not the owner's combo state. Checked persistent deltas (kills, souls, refine, wear, broken) merge onto the physically present, authoritative blade. |
| TaCZ | Native `IGun` API | Projection is bound to the audited official 1.2.0-hotfix; other versions can bind but never fall back to a generic loaded-gun copy. Native TLM gun work uses the real TaCZ checks/debits. Physical supply is owner inventory then maid inventory; boxes pay from the real slot. Virtual ammo is debited from the real gun's reserve, never converted to physical ammunition. |
| Goety | Staff, wand, `_focus` | With Maid Spell installed, rebuild its actual loadout on projected hand changes. The maid may bring her real focus bag, or project a matching equipped Curios accessory; projected stacks do not duplicate Goety bag identity links. |
| Iron's Spells 'n Spellbooks | Staff, wand, spellbook or native spell container in the provider's namespace | With Maid Spell installed, use its native loadout and work rather than a fake damage spell. |
| Touhou Little Maid: Spell | Books/crystals matching the Forge item rule | Admission does not require every magic provider. Actual spells require the corresponding provider and a valid loadout. |
| EpicFight: TouhouLittleMaid | Not ported; upstream maid addon publishes 1.20.1 Forge only | Newer Epic Fight itself does not replace the maid addon; attack-attribute weapons may still qualify under the generic check, without custom maid animations. |

TaCZ refunds only unused rounds debited by the current live, authoritative
session, once. Creative/infinite supply is never converted into refundable
ammunition; fuel follows native discard semantics. A projection is not a
persistent reserve: after an interrupted server or absent original weapon it
does not re-create temporary rounds. Exact reload scripts, real player combat
and multi-maid contention still warrant separate acceptance. A stale script
must not spend from ordinary inventories or unload a projected weapon.

Upstream Native POWER continued lists a custom 1.5.3 TLM snapshot instead of
the supported TLM release; it is not a release-certified combination. The port
leaves optional work selection to the provider, without enabling a task by name
or substituting effects when the provider is missing.

## Reproducible dedicated smoke (disposable world)

1. Put authentic provider and dependency JARs **only** in a temporary directory;
   the launcher copies them into a fresh world and never accesses a player save.
   The tested physical/virtual ammunition and magic group is TaCZ
   `1.2.0-hotfix`, Goety `3.1.4`, Iron's `1.21.1-3.16.4`, Maid Spell
   `1.9.1-neoforge`, Curios `9.5.1+1.21.1`, GeckoLib `4.9.6`,
   Iron's Lib `1.21.1-2.4.0`, Player Animator `2.0.4+1.21.1-forge`.
2. Run from the repository root. Change the short profile name for each run:

   ```sh
   CONTRACT_PORT_WEAPON_PROFILE=providers \
   CONTRACT_PORT_WEAPON_MODS=/path/to/provider-jars \
   CONTRACT_PORT_WEAPON_EXPECTED=tacz:modern_kinetic_gun,irons_spellbooks:blood_staff,goety:dark_wand,goety:blazing_focus,touhou_little_maid_spell:rock_crystal \
   CONTRACT_PORT_TACZ_AMMO=1 python3 tools/porting/smoke_server.py
   ```

3. For the independent SlashBlade group, use expected ID
   `slashblade:slashblade` and `CONTRACT_PORT_TRUE_POWER=1` when the True POWER
   work provider and its real dependencies are installed.

The optional runner insists on named item markers, not just a green boot;
the fixture captures a native TLM slab, binds, manifests the same maid,
recalls, extracts, and checks unmodified item components. It also exercises
live native TaCZ ammo APIs and real Maid Spell loadout APIs if installed.
This is not a claim that every individual spell, gun pack, or combat task has
been playtested. The default no-provider smoke also runs the modified-stack
weapon regression.
