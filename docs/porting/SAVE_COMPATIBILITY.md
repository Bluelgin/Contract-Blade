# Save compatibility and migration boundary

The [current version comparison](VERSION_COMPARISON_1_20_1_1_21_1.md)
distinguishes in-place NeoForge save/rejoin from **Forge-to-NeoForge migration,
which is not supported**. Review the [release gate](RELEASE_GATE_1_21_1.md)
for exact client/server evidence.

- Forge stores legacy contract fields and either a raw maid snapshot or a v1
  gzip payload on the carrier, alongside separate recovery/world ledgers.
- NeoForge stores a bounded typed reference on the item and native TLM identity,
  state and sealed snapshots in server-owned SavedData. Transactions additionally
  verify the actual affected entities/players and journal evidence. An item alone
  cannot authorize recovery. Unknown or mixed data is rejected without deleting
  other mods' data or manufacturing a new maid.
- The legacy v1 fixture checks bounded gzip, CRC over the **compressed bytes**,
  and the decoded tag's serialized NBT size, which is not the inflated stream byte
  count. A successful decode is not a translation of Forge capabilities, items,
  equipment or a world ledger. These fixtures are not a production import path.

A future import must be explicit, operate on a backed-up copy, preserve identity
and third-party data, and fail read-only for unknown schemas or ambiguous evidence.
Verify ordinary and fox carriers, dormant channels, optional SlashBlade
components, TLM equipment and models, old SavedData, cancelled spawn, repeated
import/restart, corruption and unloaded dimensions. Until that has been tested
on real Forge saves, do not open a world you want to keep with this port.

## Windows native transaction boundary

Directory-channel force is not a portable Java operation. Contract Blade now
forces the temporary journal file, then uses Win32 Unicode `MoveFileExW` with
`REPLACE_EXISTING | WRITE_THROUGH` on the Windows default filesystem, without
the copy/delete fallback. Other platforms still require NIO atomic rename and
directory force. Real failures still reject the transaction; there is no
generic `AccessDeniedException` catch-and-continue.

For existing vanilla region/player/SavedData checkpoints, Windows keeps the
real file force and exact NBT read-back, and validates the directory path
instead of a POSIX directory-channel force. This is process-exit recovery,
not a claim that multiple files or newly created directories survive arbitrary
power loss atomically. The Windows implementation uses Minecraft's existing
JNA dependency; no DLL or dependency is bundled by Contract Blade.

First-time direct capture and native slab import now write the intent before
publishing a ledger entry or consuming the source. A failed first direct
capture also removes the unpublished attachment it staged. An ambiguous,
already-written record stays guarded; this fix does not automatically repair
or replace anything in an affected save. Use a fresh world for initial QA.

Win32 API reference: [MoveFileExW](https://learn.microsoft.com/en-us/windows/win32/api/winbase/nf-winbase-movefileexw).
