# Black Fox shrine transport (NeoForge, draft)

The 1.20.1 source captures the standing position before the shrine sleep, waits
20 ticks in the same bed and enters the player's arena. The NeoForge transport
now accepts that pre-sleep point, checks current sleep and shrine custody
eligibility, loads the owned staging area, and publishes the return position
and the original blade in **one write-ahead record before teleporting**.
The record includes its owner, source dimension/coordinates/rotation and
allocated arena. A refund receipt keeps that position: a stale player save
must not lose the return address merely because the stand was already refunded.
Old records without an address still recover the blade but do not move a player.

Return is restricted to the recorded owner's specific arena and refuses to
move a player with a live encounter or to a missing/blocked destination. It
never grants loot and delegates the original blade to the existing stand
settlement; failed stand writes keep custody pending. It does not affect beds,
interior transport or regular respawns. No listener, command, or client shortcut opens the challenge by default.

The isolated SlashBlade server fixture checks rejection of a forged far-away
return point before capture; exact stored position and owner isolation; and
retention across a normal reboot before refund and another after receipt.
It also checks that recovery does not move a player already outside the
arena. The abrupt-exit fixture checks that the address is absent before an
intent is committed and stays with the correct owner after commit and refund.
Neither fixture exercises real player cross-dimensional travel, death,
disconnect or hard-stop while moving.

Before default player access: verify the gated shrine lifecycle and companion
recall with real players, including a blocked shrine and a restart in the arena.
Victory settlement and client/B1–B7 parity remain open.

## Forge reuse and platform boundaries

NeoForge compiles the original 1.20.1 arena, arena design, scenery, stance
balance and five timelines directly from the maintained Forge sources. The
build allowlist changes only their Java package declaration. No whole Forge
source tree is added to the NeoForge classpath, and no second copies of these
nine files are maintained. The 1.20.1 build and source paths are unchanged.

The next shrine work follows Forge's `FoxChallengeEntry` (pre-sleep position,
20 ticks, same bed and owner), `FoxChallengeService` (recall before travel,
return without restoring an inventory snapshot), and `FoxChallengeDrops`
(eligibility and ownership for actual drops). Adapt loader events, 1.21 item
components and teleport calls to NeoForge; do not copy the old return marker
as a second authority. Keep the durable escrow receipt for handoff and use
the existing native TLM lifecycle for companion recall. The existing victory
collapse clock is already reused; the award/delivery transition remains to
be implemented and verified against the Forge behavior.

## Opt-in lifecycle

`-Dcontractblade.experimentalBlackFoxTravel=true` on the game server stages
the Forge flow: a valid shrine bed with a single eligible black blade stand,
an owner-bound white fox, twenty ticks of sleep, and the recorded standing
return point. It does not relax vanilla sleep admission. Arena ownership is
persisted before blade capture and teleport, then the registered boss is
created. The lantern and `/foxchallenge leave` use the same owner-scoped path:
recall loaded companions with the existing native service, stop the encounter,
teleport, and retry stand refund after the entity chunk loads. The challenge
dimension has the original arena protections against placement, breaking,
beds, buckets, and explosion block changes. An authorized lethal hit queues the
original nonlethal loss behavior; teleport happens on a later player tick.
This is not enabled by default or a playable release.

The native server fixtures reload arena allocation on normal and abrupt
restarts and reject a second owner claiming the same cell. They still do not
prove a connected client can take the full route, nor cover unavailable shrine
destinations, all external death/teleport mods or offline companion recovery.

### Remaining release gate

Forge victory does not hand out an unrelated prize: it binds the rescued
Black Fox and unlocks its SA on the **original black blade** before stand
return. NeoForge does not yet implement that provenance, one-time award, or
the complete native Black Fox carrier/SA/Sword Core behavior. The opt-in
route currently only returns the unchanged original; a boss death is not
a completed rescue. Keep default player access closed until the real victory
transaction, repeat-denial, crash recovery and client flow are verified.

The experimental client renderers are vanilla placeholders for the registered
Boss, seal/core, and minor cut entities to make visual debugging possible.
They are not Black Fox art parity. The original model/poses use Forge/TLM
renderer integration and must be ported separately; dedicated servers do not
load the client subscriber.
