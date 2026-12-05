# Black Fox: Void Ritual (NeoForge 1.21.1)

This experimental route replaces ordinary sleep admission. It does not change
beds, spawn points, Forge, or existing Black Fox claim records. For an isolated
development server with SlashBlade Resharpened and Touhou Little Maid, retain
`-Dcontractblade.experimentalBlackFoxTravel=true`. Ordinary play does **not**
register any QA command. Historic sleep fixtures can explicitly enable their
own compatibility flags; sleeping is not the player entry point.

## Player flow

1. Craft a plain Black Fox using SlashBlade's own recipe, `slashblade:fox_black`.
   No awakened Black Fox or White Fox is needed to start this ritual. At a
   generated fox shrine, crouch-right-click its empty Black Fox stand while
   holding the plain blade. The stand now displays and protects that original.
   Crouch-right-click with an empty main hand as the offerer to take it back.
2. Right-click your offering with a Ghast Tear. It primes the stand but does
   not charge the tear yet. The server places one upright rift plane in an
   open, supported spot beside this stand, within the original dimension.
3. Optional: use `/foxchallenge invite <player>` on a nearby teammate. Invited
   teammates accept by right-clicking the offered stand. The party is one to
   four players; bystanders cannot join automatically. `/foxchallenge unready`
   withdraws an accepted invite or cancels the host's countdown. At most one
   party may use a stand at a time.
4. Approach within about 7.5 blocks: the original scene and collision stay in
   place. Ink covers the first-person world view and the fixed rift becomes
   readable. Walk, turn or retreat freely; stepping away fades back to the
   same shrine. Approaching never spends a tear or moves the party. Each
   participant must walk forward through the visible aperture. The first
   person waits on the far side in the shrine until the others cross.
   Retreating past the plane withdraws readiness. When all are across and
   safely standing, a short black cover hides the dimension transfer, which
   then consumes one tear from the host.
5. Fight the same boss and objectives. Guests can damage the boss and final
   core, but the guest's hit commits victory for the original offerer's
   journal, not for the guest. Nearby third parties cannot take part.
   `/foxchallenge leave` remains available. The return route uses the original
   safe position (or a nearby safe position if obstructed).
6. Only the offerer claims the same original blade after victory; participating
   guests earn the one-time Witness to the Rift advancement, not a copy.
   The established single-awakening rule per owner and shrine stand remains.
   If the host disconnects, the live fight ends. Guests return independently,
   including after reconnect. A guest who disconnects forfeits that attempt
   and gets a return, not a copy or automatic victory.

## Authority and visual boundaries

The swept crossing test, party authorization and all transfers are server
decisions. The renderer receives bounded, server-to-client state (two bytes
normally, eleven for an active world anchor). The visible seam is not a
block or an entity, and does not rotate the camera or modify terrain. The
depth-tested client shader ray-tests the real rift plane, copies the current
world color/depth on the GPU, then displaces the actual scene samples next to
the slit. It has a simple anchored fallback if the shader cannot load.
Guest return coordinates are written durably before
any guest crosses dimensions, separately from the host's escrow ledger. No
item contents are stored in guest journals.

The actual fight carries the existing Black Fox boss model, move telegraphs
and Sword Core. The first visual pass is the screen matte, the slit, the
ritual particles and short audio cues. They do not constitute a new suite of
boss models, animation tracks, or effects for every skill.

## Isolated developer check

The `/contractportverifyvoid` command is registered only with the explicit
`contractblade.voidRitualVerify` flag and runs solely as server admin on a
dedicated test world named `CBVoidFixture`. It uses connected clients, measured movements across the gate plane and
accelerated damage to exercise the same event handlers, original-item
settlement and guest routing; it is not a manual difficulty playthrough.

## Impact and aperture rendering

The slit begins as a 65 ms hairline, holds until the 205 ms mark, then switches
straight to the full tear. No intermediate aperture widths are rendered. A
roughly 120 ms local smear affects the outer lip and opaque texture, then emissive tendrils and
the opaque interior continue to drift at lower intensity. At full shadow the
normal view fades out entirely. The world-scene sampler is only used outside
the opened lips. The interior uses the bundled original RGB void-weave texture
(`tools/porting/bake_black_fox_rift.py`), not the scene or a view into the arena.
All of this is client presentation; it does not alter movement, crossing
authority, tear payment, original sword custody or battle timing.
