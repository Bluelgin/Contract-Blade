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
   not charge the tear yet. Step back outside the inner ring if you were
   already standing inside it when you primed the ritual.
3. Optional: use `/foxchallenge invite <player>` on a nearby teammate. Invited
   teammates accept by right-clicking the offered stand. The party is one to
   four players; bystanders cannot join automatically. `/foxchallenge unready`
   withdraws an accepted invite or cancels the host's countdown. At most one
   party may use a stand at a time.
4. Gather close to the blade; approximate radii are six blocks for the first
   edge effect and 2.75 blocks for admission. The party sees the matte cover
   the existing first-person view, then a fine fissure in full darkness.
   There is no portal object to cross. Stepping out before transfer cancels
   without spending the tear. The tear is charged once on successful entry.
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

Distance and party membership are server decisions. The overlay receives a
two-byte, server-to-client-only visual state. It does not rotate the view,
change world blocks, or authorize teleportation; nothing resembling a door is
created in the scene. Guest return coordinates are written durably before
any guest crosses dimensions, separately from the host's escrow ledger. No
item contents are stored in guest journals.

The actual fight carries the existing Black Fox boss model, move telegraphs
and Sword Core. The first visual pass is the screen matte, the slit, the
ritual particles and short audio cues. They do not constitute a new suite of
boss models, animation tracks, or effects for every skill.

## Isolated developer check

The `/contractportverifyvoid` command is registered only with the explicit
`contractblade.voidRitualVerify` flag and runs solely as server admin on a
dedicated test world named `CBVoidFixture`. It uses connected clients and
accelerated damage to exercise the same event handlers, original-item
settlement and guest routing; it is not a manual difficulty playthrough.
