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

## 胜利与原刀认主

开发神社挑战把当前 Boss UUID、挑战者、已保管的原刀架事务和实际终局核心绑定。收到授权的核心致命一击后，先持久化胜利凭据，再进入退场。退出或失败没有胜利凭据时仍完整返还原刀。相同凭据可以重试，已认主的原刀架及玩家不能再次签发身份。

返还流程从原刀副本追加原刀架来源和 TLM 原生契约通道。以原刀架生成固定原生女仆身份，以托管事务生成稳定绑定和票据。先提交原生捕获日志，再写契约账本、同步并读取实际账本确认，最后使用现有刀架校验返还和写入收据。重启用已有意图或收据恢复；身份、原刀架、组件冲突时保留证据并拒绝发刀。原组件包含 SlashBlade 已有 SA 键；1.21.1 的黑狐专属 SA 执行器尚未注册，认主阶段不写 SA 解锁。玩家取刀进背包及正式入口保持关闭。

在全新开发 checkout 运行以下专服矩阵。每个用例包含真实终局核心伤害、独立 JVM 强停、同一世界恢复及再启防重放。夹具复用真实白狐资格和黑刀架，直接准备竞技场中的服务端玩家对象；真实客户端睡眠至领取不在本矩阵内。

```sh
CONTRACT_PORT_ESCROW_CRASH=1 CONTRACT_PORT_ESCROW_STAGES=victory-replace,victory-intent-durable,victory-capture-intent,victory-ledger-durable,victory-contract-durable,victory-stand-durable,victory-receipt-durable python3 tools/porting/smoke_server.py
```

`victory-replace` 预期返还未认主原刀，且无黑狐契约。其余阶段预期通过同一份胜利凭据恢复原刀认主，并在下一次重启验证相同身份、原组件、异主拒绝、日志收据及禁止复领奖。使用 `NATIVE_BLACK_VICTORY_CORE_PASS`、`NATIVE_BLACK_VICTORY_OWNER_PASS` 和 `PORT_NATIVE_ESCROW_CRASH_MATRIX_PASS` 核查日志。

本地 Java 21 构建与 64 项单测已通过。胜利矩阵通过了 7 次真实服务器退出（退出码 86）、7 次恢复和 7 次再启动。独立读取每个世界的实体区块、托管票据和原生契约账本，确认只有一把原组件完整的原刀。胜利提交前中断没有认主记录，其余六例均只有同一玩家的一份 STORED 黑狐契约，实体快照与转移日志一致。

## Original blade player claim (trial only)

Eligible victory stands remain protected from vanilla pickup. An empty inventory
slot and the original owner are required to start the handoff on a dedicated server or as the integrated world host.
The existing custody journal writes a claim intent with the selected slot.
The server confirms the exact stand is empty in the entity region before
publishing the unlocked original to inventory, calls the native player save,
then forces and reads back the player file before committing delivery. The
existing contract receipt and native channel ledger continue to own ability
permission. A pending claim cannot authorize SA or companion functions.

A reconnect or owner interaction can resume the same journal with the existing
stand and exact player inventory. If a file changed unexpectedly, a slot is
occupied, or evidence suggests both files contain the original, stop rather
than overwrite or supply another blade. Full inventory rejects before any
source mutation. Neighboring items remain untouched. A completed receipt
cannot be replayed; stale original stand images remain protected. New claims
require the experimental setting. An integrated LAN guest cannot start the trial or claim; the integrated host uses both player save sources.

The fault fixture exercises the native player data file with FakePlayer, real
process halts and subsequent boots. It does not substitute for connected
client interaction, GUI synchronization, interrupted login/timeouts with real
players, modded inventory adapters, or a physical-power-loss guarantee.
## Player Sword Core: Combo B

The player form reuses the same registered B1–B7 driver as the boss, using an
invisible bounded actor rather than changing the player's native combo. At Lv5,
an accepted charge switches barrage / combo after the original 12-tick deployment;
each switch costs 30 Proud Souls, with no extra resonance and the same upkeep
payment window. The actor can only hit its currently assigned hostile, never
an allied player or a neighboring unselected hostile. The switch back, blade
loss, logout and dimension changes tear down the corresponding temporary attacks.

`NATIVE_BLACK_PLAYER_COMBO_PASS` runs on a disposable dedicated world after
victory recovery. The runtime marker covers real native callbacks, target damage,
one hunter at Lv5 and teardown, not a real player's connected client.
Lv7 multi-hunter, Lv8 target lock and Lv10 overlap are wired but need their
own higher-mastery acceptance; original art, other attack/retaliation features
and integrated-server release gates remain open.

## Integrated-host save boundary

An integrated host can load inventory from `level.dat / Data / Player`,
not from the UUID file a dedicated server uses. The checkpoint adapter calls
the normal player save, then the vanilla level metadata writer for a host.
It forces and reads both files and compares the UUID and full inventory
against the live server player. It never loads unrelated player records or
forces a world-wide chunk save for the extra metadata step.

A connected client can rehearse just this boundary by launching the pinned
dependencies and development JAR with `-Dcontractblade.hostCheckpointVerify=true`.
Create a fresh throwaway single-player world named `CB Host Checkpoint Fixture`
with commands enabled, then run `/contractportverifyhostcheckpoint`. The
fixture places 17 named amethyst shards in a vacant slot only in that world.
Look for `NATIVE_BLACK_INTEGRATED_CHECKPOINT_PASS`, then reopen and verify the
same slot. This checks the real client/host save path, not escrow crash recovery,
and does not itself exercise single-player blade pickup.


## Integrated-host crash/reopen acceptance

Use an empty disposable survival world named `CBHostClaimFixture` with commands,
the pinned dependencies and the packaged development JAR. Launch with
`-Dcontractblade.experimentalBlackFoxTravel=true` and
`-Dcontractblade.hostClaimVerify=true`. The command and fault injection are
only available to the connected integrated owner in this exact fixture world.

1. Run `/contractportverifyhostclaim prepare`. It places two native stands,
   completes White Fox's offering and drives the existing victory fixture
   through the real last core. Save and quit, then make two separate copies of
   the same prepared world. Do not use this on a gameplay world.
2. In one copy, run `/contractportverifyhostclaim stand`; in the other run
   `/contractportverifyhostclaim player`. Each launches the ordinary protected
   stand handoff and abruptly halts the JVM with exit 86. The former stops
   after the stand is durably empty but before inventory mutation; the latter
   stops after both native player save sources are durable but before issuing
   the final receipt.
3. Reopen each copy with the same actual player and run
   `/contractportverifyhostclaim recover`. The log must show
   `NATIVE_BLACK_HOST_CLAIM_PASS`. Reopen again and rerun that command.
   Check that the same original occupies slot 0 with the native SA unlocked,
   slot 1 retains the unrelated original stack, and neither the stand nor
   receipt can grant a second blade.

This covers process interruption on the integrated host. The fixture drives
the Boss rather than supplying a real player's combat input. It does not
substitute for a connected end-to-end shrine playthrough or physical power-loss
testing, and the default gameplay entry remains disabled.


## Native objective presentation

The original Forge seal, final-core shell and miniature cut draw through the
pinned SlashBlade judgement-cut OBJ/material APIs. They no longer use vanilla
placeholder blocks. In the disposable integrated fixture, the optional preview
`/contractportverifycorevisual` (requires both `contractblade.shrineVerify` and
`contractblade.hostClaimVerify`) places native objectives in an actual local
client. A software-rendered 1.21.1 session displayed the purple shells and seal
beam; this is not a native-GPU performance run. The Boss also uses the Forge-authored character model, body tint and animation tracks, with native blade/sheath meshes on its original locators. Both dependency profiles booted and displayed the connected arena fixture. Not all custom skill shaders or effects have been ported.


## Connected shrine-to-SA fixture

Use a fresh fixture world with the same integrated flags above.
`/contractportverifyhostritual setup` installs the two authored shrine stand
positions, uses the native White Fox offering and prepares a survival bed.
After the daytime state has updated run `/contractportverifyhostritual sleep`.
The original sleep timer, owned allocation, escrow and world transport run
normally. After the real client enters the arena, the `victory` subcommand
accelerates the fight using damage from that same player and the real final
core. Use `/foxchallenge leave`, then the `collect` subcommand exercises the
ordinary protected stand and native charge/fee callback. Look for
`NATIVE_BLACK_HOST_RITUAL_PASS`. This is a real client/server integration
test, not evidence that a person beat the full fight or used the normal SA
keys. Both pinned and newer profiles listed in the release gate passed it.


The player's Sword Core uses the original Forge shell/rotation/orbital-cut
presentation via the same native OBJ renderer, with formation age and modes
synchronized from a non-persistent visual entity. It does not own hits,
targeting, or upkeep. The integrated shrine-to-SA fixture displayed the
summoned shell and all four orbits; match-quality testing under hardware
rendering and heavy multiplayer load remains open.
