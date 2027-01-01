# Contract Blade / 车万女仆：契约之刃

## 仓库范围 / Repository scope

默认分支维护 **Core（契约之刃）Forge 1.20.1 正式版和 NeoForge 1.21.1 Beta**。源码版本不代表已经上传发布，请以作者发布页的实际附件为准。旧版 Part（剧情、七宗罪、世界生成等）暂不更新，也不会随 Core 的发布包提供。旧源码见 [`codex/part-core-archive`](https://github.com/Bluelgin/Contract-Blade/tree/codex/part-core-archive)，仅供历史参考。

The default branch contains the maintained Forge 1.20.1 release and the NeoForge 1.21.1 beta. The legacy Part campaign is paused and retained on the archive branch for reference, not shipped in Core releases.

### 当前版本与下载 / Current versions and downloads

| 平台 / Platform | 版本 / Version | 下载 / Download |
| --- | --- | --- |
| Minecraft 1.20.1 Forge · Java 17 | [1.2.2](docs/releases/1.2.2.md) | [Modrinth](https://modrinth.com/mod/contract-blade/version/1.2.2) · [CurseForge](https://www.curseforge.com/minecraft/mc-mods/contract-blade/files/10790384) |
| Minecraft 1.21.1 NeoForge · Java 21 | [1.2.2-beta.1](docs/releases/1.2.2-beta.1.md) | [Modrinth](https://modrinth.com/mod/contract-blade/version/1.2.2-beta.1) · [CurseForge files / 查阅审核与文件状态](https://www.curseforge.com/minecraft/mc-mods/contract-blade/files) |

NeoForge Beta 仅用于新存档，暂不开放黑白狐专属拔刀剑联动（普通拔刀剑契约保留）；不支持直接迁移 Forge 契约存档。NeoForge beta is scoped to new worlds; the exclusive White/Black Fox SlashBlade routes are deferred, ordinary SlashBlade contracts remain supported, and direct Forge-world conversion is not supported.


## 构建入口 / Build targets

同一默认分支维护两个原生运行目标，**不再使用长期平台分支同步共有代码**。
两个入口分别使用自己的 Gradle、Java、构建目录和运行存档。

| 目标 | JDK / Gradle | 构建入口 | 产物 |
| --- | --- | --- | --- |
| Minecraft 1.20.1 Forge | 17 / 8.7 | 仓库根目录：`./gradlew build -Pci=true` | `build/libs/` |
| Minecraft 1.21.1 NeoForge（开发验证） | 21 / 8.14.3 | `cd platforms/neoforge-1.21.1 && ./gradlew build` | `platforms/neoforge-1.21.1/build/libs/` |
| Minecraft 1.21.1 NeoForge（玩家 Beta） | 21 / 8.14.3 | `cd platforms/neoforge-1.21.1 && ./gradlew build -PnativePlayerPreview=true` | `platforms/neoforge-1.21.1/build/player-preview/libs/` |

Windows 使用各自目录的 `gradlew.bat`。构建前按 [维护说明](docs/development/DUAL_TARGET_BUILD.md) 安装 JDK 和依赖。
NeoForge 默认开发 JAR 仍标记 DEV-INCOMPLETE，不是玩家发布包；独立玩家 Beta 构建排除开发夹具。Beta 不代表两平台功能完全等价或旧存档可升级。

- [双平台构建与目录职责](docs/development/DUAL_TARGET_BUILD.md)
- [NeoForge 移植状态、功能边界与验证记录](docs/porting/README.md)

## 文档入口 / Start here

- 更新内容 / Release notes: [中文](docs/changelog/CHANGELOG.md) · [English](docs/changelog/CHANGELOG.en.md)
- 玩家与服主 / Players and server owners: [文档导航](docs/README.md) · [配置](docs/player/CONTRACT_CONFIGURATION.md)
- 黑白狐玩家外观 / YSM player models: [安装说明](docs/player/YSM_MODELS.md). 独立于女仆模型；不含赤月外观。
- 开发与发布 / Development: [仓库目录与归档约定](docs/development/REPOSITORY_GUIDE.md) · [构建与验收](docs/development/STABLE_RELEASE.md)
- 美术来源 / Asset sources: [署名及许可](ASSET_SOURCES.md) · [素材导航](art/README.md)

The Forge 1.2.0 baseline introduced the Black Fox challenge, spirit growth, Akatsuki's domain,
Manka Talisman, and Resonance progression. Akatsuki's unfinished appearance is
not shipped. The 1.2.2 release adds shared interiors and recovery improvements; see the scoped NeoForge beta release notes for ported features and limits.

Architecture and extension boundaries are documented in [docs/development/ARCHITECTURE.md](docs/development/ARCHITECTURE.md). Legacy seven-sins NBT from older worlds is preserved as archival metadata, but it no longer affects Core combat, resonance, deployment, or progression.

Contract Blade is a Touhou Little Maid addon that lets maids form persistent contracts with supported weapons. Call companions manually or enable protective manifestation after enemy damage, build Contract Resonance, and strengthen their weapon through shared battles. Switching weapons does not dismiss a manually called companion. Versioned compressed storage preserves maid inventories, appearances, capabilities, and progression while reducing contract NBT size.

契约配置说明见 [docs/player/CONTRACT_CONFIGURATION.md](docs/player/CONTRACT_CONFIGURATION.md)：跟随人数上限、受伤显现开关、共鸣上限，以及每级的击杀条件与攻击力加成。饰品不再自动选择工作，战斗、喂食和作息由玩家手动设置。新规则使用存档的 `serverconfig/maid_weapon-server.toml`，服务器自动同步客户端。将 `Manifestation.maxFollowingMaids` 设为 2 即可双召唤，默认仍为 1。升级与发布验收见 [1.2.0 清单](docs/validation/RELEASE_1_2_0_CHECKLIST.md)。

## Features

The feature list below describes the Forge Core baseline; see the [NeoForge beta scope](docs/releases/1.2.2-beta.1.md) rather than assuming parity.

- Bind a tamed maid to the dedicated Contract Blade or another supported weapon.
- Press the configurable call key (default `]`) while holding a contract weapon to call or recall your maid.
- Optional protective manifestation after enemy damage (disabled by default), with restrained greeting and post-combat dialogue.
- Native TLM home/stay choices keep a companion resident; recall requires the same dimension and at most 32 blocks, without force-loading her chunk.
- Contract Resonance as a renewable combat resource, separate from TLM favorability.
- Weapon growth, ownership protection, transfer safeguards, and multiplayer-safe contracts.
- Single-authority contract storage, automatic legacy migration, compressed maid data, and anti-recursion protection.
- Optional integrations for Goety, Iron's Spells 'n Spellbooks, Touhou Little Maid: Spell, SlashBlade, TLM: True POWER, TLM: Native POWER, and True POWER of Maid.
- Optional TACZ contract-gun support using TLM's native gun task and owner-inventory ammunition links.
- Optional Epic Fight: Touhou Little Maid combat-task selection for supported melee contract weapons.
- Optional Patchouli handbook support.
- Cat and Hound Blades store and release your own tamed cat or wolf, preserving its identity and vanilla data.

With Patchouli installed, making your first Contract Blade item (including native
altar baubles) awards the tutorial handbook once per player. Login and merely
obtaining items do not award it. A full inventory defers delivery until space is
available. The receipt survives respawn and reconnecting. Lost books can still
be crafted from a book and an amethyst shard.
The Cat Blade uses an iron sword, cod, and an amethyst shard; the Hound Blade
uses an iron sword, bone, and an amethyst shard. Right-click your own tamed pet
to store it, then use the blade in the air to release it.

## Calling a companion / 呼唤与陪伴

Holding a contract no longer summons its maid automatically. Use `]` (changeable
in Controls) to call her manually; switching items does not dismiss her. A maid
still stored in your held weapon can come to your aid after actual enemy damage,
remain for at least 20 seconds and return after danger subsides. Environmental,
cancelled, fully absorbed and lethal damage do not trigger protective manifestation.

Use TLM's native home mode or sitting/stay command to leave her in your house.
Residents keep their own gear/work, survive logout and normal world saves, and
are not pulled away when you are hurt. Recall is same-dimension and within 32
blocks; unreachable residents stay where they are and cannot be duplicated.
Contract Interiors continue to manage their own residents separately.

## Maid baubles / 女仆饰品

Place these items in the maid's native Touhou Little Maid bauble slots; Curios is not required.

- **共鸣剑穗 / Resonance Sword Tassel** projects the contract weapon; work is selected manually.
- **守护缎带 / Guardian Ribbon** projects the owner's armor without changing the maid's work.
- **同心结 / Heartbound Knot** combines weapon and armor projection in one slot, without changing work.
- **无尽契约 / Endless Contract** retains combined projection and waives resonance costs, not native weapon costs, cooldowns or unlock requirements.
- Select the maid's work manually with any bauble. Projection effects are exclusive: the first projection bauble in slot order takes priority. Projections are inactive inside the contract home.

All three baubles use the native TLM altar, not a crafting table (one ingredient
per pedestal). Tassel: 3 string, gold nugget, amethyst shard, red dye (0.15 P).
Ribbon: 3 string, 2 leather, amethyst shard (0.15 P). Knot: tassel, ribbon,
diamond, gold ingot, amethyst shard, ender pearl (0.3 P).

Projection does not additionally copy the player's base attack or armor attributes. Removing a bauble restores the original equipment; if a player replaced it manually, the saved original is returned to the maid's backpack (or dropped nearby if full).

## Shrine fox spirits / 神社狐灵

With SlashBlade installed, Shinkitsu Shrines can appear in newly generated
snowy plains, even without BladeTetra. Taking the
shrine's White Fox blade establishes her own spirit contract on TLM 1.5.3 or
newer. Hold it and press `]` to call or recall her; holding it alone does not
summon her.

Use an empty soul talisman at the Contract Table to move White Fox out, then
move her into another supported weapon without an existing contract. Her
equipment, appearance and contract-home binding are retained. Keep her original
blade: her special story only continues while she lives in that exact blade.
Ordinary crafting cannot consume her occupied weapon or soul talisman.

The supplied White/Black Fox models use TLM's native loader.
Akatsuki's unfinished appearance is not included; her awakening and combat abilities remain available.
The secondary shrine's ritual and dream entrance work with or without BladeTetra;
the older narrative route is dormant. Black Fox guards a private Sealed Rift arena.
Use SlashBlade's native Shift guard to clash with telegraphed skills; qualifying
skill clashes build her counter window. Failure returns the player safely; victory
starts the arena-collapse return countdown and strengthens the shrine Black Fox
blade with its sword-core art. This fight requires TLM 1.5.3+ and SlashBlade.

## Requirements

- Minecraft 1.20.1
- Forge 47.x
- Java 17
- Touhou Little Maid 1.1.7 or newer

All compatibility integrations are optional and are detected at runtime.

With Epic Fight and EpicFight: Touhou Little Maid installed (including the latter's
required Avalon dependency), select `ef_tlm:fight_mode_task` manually for supported
equipped melee weapons with actual maid attack motions. Projection baubles no longer
select or replace work tasks. Select the corresponding provider task manually for
SlashBlade, spell and gun integrations; contract-home living and work choices remain intact.
Animations and learned skills stay owned by the provider; no Epic Fight assets
are bundled. The development profile is `-PcompatTest=epicfight`, with an opt-in
isolated server fixture enabled by `-PepicFightTest=true` (never use this fixture
flag in a player world; it shuts down the test server when checks finish).

TACZ contract guns require TACZ 1.1.8 or newer and a TLM version that provides
the `touhou_little_maid:gun_attack` task. The current TLM release is recommended.

## Server workload safeguards

Contract lookup shares a short-lived binding index instead of repeatedly scanning
inventory for each lost carrier. Recovery checks at most 32 queued contracts per
player pass, with at most 2 restoration attempts per player and 8 per server tick.
Failed jobs retry after 200 ticks; queued snapshots persist with the world across
logout and orderly restart. These budgets do not limit weapon collection.

`ContractNbtSafety.maxStoredContractBytes` limits the complete stored item tag
(default 2 MiB), including dormant spirit archives. Oversized writes are rejected
without deleting the existing weapon or live maid. The existing decompressed-data
and depth limits still apply. Companion call packets are rate-limited before
server-thread work is queued. These safeguards are not a general Minecraft NBT firewall.

## Build

```powershell
.\gradlew.bat clean build
```

The distributable JAR is generated in `build/libs/`.

## Contributors / 贡献者

[查看贡献者与署名 / Contributors](CONTRIBUTORS.md)

<img src="docs/contributors/dona-chan-p9.jpg" width="64" alt="dona chan"> **dona chan** · 一只很神秘的Dona · AI-assisted development & testing

## License

Code and original assets in this repository are available under the MIT License. See [LICENSE](LICENSE) and [ASSET_SOURCES.md](ASSET_SOURCES.md).
The bundled derivative White/Black Fox model pack retains its separate
CC BY-NC-SA 4.0 license and original attribution, included inside its archive.