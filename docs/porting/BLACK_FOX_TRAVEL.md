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
interior transport or regular respawns. No listener, command, or client
shortcut opens the challenge.

The isolated SlashBlade server fixture checks rejection of a forged far-away
return point before capture; exact stored position and owner isolation; and
retention across a normal reboot before refund and another after receipt.
It also checks that recovery does not move a player already outside the
arena. The abrupt-exit fixture checks that the address is absent before an
intent is committed and stays with the correct owner after commit and refund.
Neither fixture exercises real player cross-dimensional travel, death,
disconnect or hard-stop while moving.

Before player access: wire shrine sleep and authorized boss spawn, explicitly
settle companions before travel, persist arena allocation so a crash cannot
reassign a cell with a recorded return, and integrate loss/leave/death/login
and victory settlement with the return route. Verify a blocked shrine's safe
recovery and exact-once reward separately. Client/B1–B7 parity remains open.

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
