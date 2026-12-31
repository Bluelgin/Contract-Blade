# Creative mastery and tooltip parity (1.21.1 native port)

## Compared with maintained Forge 1.20.1 master

Forge baseline: d1429a46492783c4e773d6ccb17b606ca48f5113.

- ContractCombatCreditResolver.valid accepts a living, nonspectating player
  with a real owned and authorized contract. Creative is not a disqualifier.
  ContractCombatCredits records a positive authentic hit and settles each
  matching death once. ContractMasteryCreativeGuard only prevents a creative
  inventory packet from importing fabricated **legacy progression NBT**.
- ContractMasteryService.tryAdvance advances the server-owned player counter
  and calls ContractMasteryNetwork.send immediately. ContractMasteryEvents
  also sends on login, respawn, dimension transfer, and refreshes changed
  data at the existing 40-tick cadence. ContractTooltipComposer shows the
  current shared player mastery rather than a stored weapon-local level.
- The native 1.21.1 combat resolver already has no creative exclusion.
  Its current physical carrier, exact owner/binding/ticket, launch proof,
  stale-copy rejection, and once-only death guard are intentional and
  remain unchanged. Native SlashBlade 2.2.1's KillCounter separately
  increments the physical blade from the actual death event; it is not
  Contract Blade's shared player mastery. The pinned upstream
  ItemSlashBlade.appendHoverText invokes appendKillCount, creating its own
  slashblade.tooltip.killcount component from ISlashBladeState.getKillCount().
  The dedicated Contract Sword has no independent per-item kill field in
  either implementation, and this change does not invent one.

## Reproduced baseline

Base dfe505e0 (destroyed carrier recovery). On a real dedicated
Minecraft 1.21.1 / NeoForge 21.1.228 / TLM 1.5.3 server:

| Mode | Weapon | Shared mastery after 3 kills | Native blade kills |
| --- | --- | --- | --- |
| Survival | Dedicated contract sword | Level 3, 3 kills | N/A |
| Creative | Dedicated contract sword | Level 3, 3 kills | N/A |
| Survival | SlashBlade 2.2.1 | Level 3, 3 kills | 2 |
| Creative | SlashBlade 2.2.1 | Level 3, 3 kills | 2 |

Each path uses actual direct weapon attack, an attack with the maid
manifested, and her actual damage source while her owner's sword is in
inventory. The first zombie qualifies for Lv2, the next tier-2 pillager
qualifies for Lv3, and the final zombie adds a shared kill without another
level. The SlashBlade tests use its actual native slash arc; generic
Player.attack was correctly canceled by upstream SlashBlade and was not an
appropriate native combat fixture. Its native blade counter counts the two
physical blade kills, not the distinct maid's non-Blade attack.

Thus no creative-mode counting restriction was reproduced. The concrete
display-path difference is Forge's immediate owner snapshot versus the port's
old per-ticket 1.5-second freshness / 3-second expiry on-demand hover cache.
This change fixes that synchronization difference; it does not assert that
a specific graphical-client symptom was directly reproduced.

## Change

- Add an owner-bound, bounded **server-to-client only** mastery update, sent
  after each genuine committed credit, operator correction, login, respawn,
  dimension change, or changed 40-tick refresh. Rendering cannot cancel or
  alter earned progression.
- Keep the existing per-ticket server-authorized name/maid state/resonance/
  route view. Use the latest owner snapshot for level, shared kills, tier,
  boss counters and next goal once that ticket's real detail view exists.
  A broadcast never makes a forged or absent ticket valid. An outdated
  detail cache triggers normal rate-limited refresh; an older in-flight
  detail response cannot overwrite the owner push.
- Use the Chinese label “契约累计击杀” and English “Contract kills (shared)”.
  SlashBlade's own native per-blade count remains its existing separate
  presentation and is never incremented by this change.
- Both endpoints must use this matched development build (tooltip protocol
  revision 3); world data schema remains unchanged.

## Acceptance and limits

The opt-in server command contractportverifycreative runs with actual
survival and creative game modes, including native SlashBlade when loaded.
A real server creative slot packet with a fabricated random ticket cannot
create shared combat credit or an authoritative detail view. A normalized
stack containing the exact current ticket does resolve the actual inventory
slot and can earn legitimate direct combat progression.

Run with CONTRACT_PORT_CREATIVE_ONLY=1 and CONTRACT_PORT_SLASHBLADE=1
(or omit the optional SlashBlade flag) using tools/porting/smoke_server.py.
The fixture captures real owner S2C packets on a disposable ServerPlayer
recording listener (no socket), validates the real packet codec, and tests
the same bounded display cache in JUnit. This is not a visual-client capture
or a full arbitrary-third-party mod compatibility guarantee. Existing Black
Fox ritual eligibility and original-home escrow restrictions are outside
the shared mastery/tooltip issue and are deliberately not changed.
