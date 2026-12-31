# Destroyed weapon recovery (1.21.1 development port)

## Behavior

The existing native recovery photo is a one-use reference to the authoritative
stored maid; it does not carry a second complete snapshot. A confirmed final
durability shrink or a confirmed terminal fire/explosion ItemEntity removal
creates one owner-specific receipt per stored channel. Ordinary external, White
Fox and Black Fox use the same receipt state machine; the origin and grant
remain immutable. A LIVE selected channel instead loses its exact weapon lease.
Its living maid stays where she is; no new living entity/receipt is generated.
An unloaded LIVE maid is not treated as missing or stored.

The /maidweapon recoverphoto command lists up to eight available receipts and
the remainder count. Each receipt is a clickable UUID command. The owner is
reminded after every login until delivery is confirmed. An occupied inventory
keeps the receipt pending, never drops the item; the owner can make room and
use the same command again. One successful delivery commits the reserved player
slot and the ledger's DELIVERED state, so an old weapon/photo or repeated claim
cannot spawn a second maid. After placement the photo is consumed, and the
released maid still has its original UUID, owner, equipment, binding identity
metadata and intrinsic grant (where applicable).

White Fox may be rebound to a fresh dedicated Contract Sword after releasing
the native photo; the existing allowed transferable origin is preserved and
the ticket rotates. Black Fox retains the previously implemented original-home
escrow restriction: this change returns the real Black Fox maid but does not
grant another original Black Fox sword or permit an ordinary rebind. Replacing a
destroyed original home is a separate gameplay decision, not implied by recovery.

## Evidence and conservative boundaries

- Never treat a generic item-break/destroy event, SlashBlade's broken-state,
  sheathing, blade-stand placement, inventory transfers, dropped-item pickup,
  normal despawn, unloaded chunks or generic discard as proven destruction.
- Vanilla durability uses the exact hand stack and actual final shrink, then
  checks after the on-broken callback for a surviving matching carrier in the
  owner's inventory. SlashBlade uses the actual terminal shrink in damageItem;
  its non-destructible BreakEvent and stand shrink are not evidence.
- Native hurtAndConvertOnBreak is deliberately excluded because it can move the
  same components into a replacement weapon; a general changed-item inference
  is not safe.
- Dropped destruction uses the lethal discard call inside native ItemEntity.hurt,
  after the native onDestroyed callback, for only fire/explosion tagged damage
  and actual loaded/observed source entities. Other mods that entirely replace
  this native entry point require independent proof.
- Before destroying stored authority, force a native world/entity/player
  checkpoint, wait for SavedData IO, then verify exact on-disk receipt.
  An interrupted PREPARED operation cannot be made AVAILABLE by absence. On
  login a surviving matching weapon can cancel preparation; otherwise the
  record is held, with a diagnostic notice. This does not claim transactional
  guarantees under arbitrary filesystem or power failure.
- A prior persisted DELIVERING receipt retries only its reserved slot and exact
  photo identity. A partial player-save failure disconnects the client instead
  of allowing gameplay between incomplete persistence steps.
- All authority checks use server-thread ledger identities, not display names
  or client-supplied entity snapshots. Physically copied references are not a
  second authority. Recovery never scans all unloaded worlds or containers to
  infer destruction; opaque external replacement systems cannot be promised.
- No migration changes the world schema number. Old ordinary recovery receipts
  and old native transfer journal records retain their representation; no
  historical loss is inferred or arbitrarily promoted.

## Reproduction

Use a fresh disposable world only (the port remains DEV-INCOMPLETE):
run Gradle test and jar, then python3 tools/porting/smoke_server.py.
Repeat with CONTRACT_PORT_SLASHBLADE=1 for the optional native BladeStandEntity,
non-destructible BreakEvent, actual destructible SlashBlade and Black Fox path.
The harness waits for the exact persisted fixture entity chunks before running
restart assertions; it does not accept absence as evidence.

The nativeTaczApiJar Gradle property optionally points to the pinned compile-only
TaCZ API jar when its Modrinth Maven repository is unavailable. This is not
required at runtime for these tests.

## Local acceptance (2027-01-01)

Base: 1846a50, Java 21, Minecraft 1.21.1, NeoForge 21.1.228,
Touhou Little Maid 1.5.3. The optional fixture used SlashBlade 2.2.1-1.21.1.

- Ordinary dedicated-server markers: NATIVE_BREAK_PHOTO_PASS,
  NATIVE_EXTENDED_BREAK_PHOTO_PASS, NATIVE_BREAK_PHOTO_RESTART_PASS,
  NATIVE_BREAK_PHOTO_PARTIAL_RESTART_PASS, PORT_NATIVE_RESTART_PASS,
  PORT_NATIVE_ROUNDTRIP_READY. Extended checks use actual fire/explosion
  damage, nonlethal and generic discard negatives, surviving callback
  replacement and native conversion, LIVE ordinary plus stored White channel,
  same identity/stats/gear after placement, and White origin-preserving rebind.
  Login checks dispatch the actual NeoForge login event and inspect the captured
  chat component's exact clickable command, not a visual client recording.
- Optional shrine markers: NATIVE_SLASH_BREAK_EVENT_AND_STAND_NEGATIVE_PASS,
  NATIVE_BREAK_PHOTO_PASS (slashblade), NATIVE_BLACK_FOX_BREAK_PHOTO_PASS,
  NATIVE_BLACK_ESCROW_RESTART_PASS and NATIVE_BLACK_ESCROW_SETTLED_PASS.
  Black Fox uses the real final-form defeat, original-home recognition,
  native escrow collection, terminal durability destruction in the
  explicitly destructible fixture, and the real photo placement path.
- The partial delivery restart fixture intentionally persists the exact
  DELIVERING boundary and UUID player file before a clean stop; on reboot
  the same photo, slot and adjacent inventory survive. It does not simulate
  arbitrary abrupt process interruption or hardware failure.
- The first ordinary run passed first-boot recovery tests but its existing
  slab restart fixture raced asynchronous entity-chunk publication (both
  exact expected entity identities were present in native MCA files).
  The revised harness gates all restart mutations on loaded fixture chunks;
  the unchanged slab identity assertions then passed on a fresh run.

This is development-only acceptance; no full complex-modpack, old production
world migration, real-client visual chat, every third-party weapon, or arbitrary
IO-failure injection claim. No default release status change.
