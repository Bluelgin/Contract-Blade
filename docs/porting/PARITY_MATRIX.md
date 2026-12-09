# 1.20.1 → 1.21.1 功能验收矩阵

> 历史记录。按当前源码核对的黑狐、万华、内部空间及存档边界请见[新旧版本全项目对照](VERSION_COMPARISON_1_20_1_1_21_1.md)。

核对日期：2026-11-28（Asia/Shanghai）。重新核对正式源 `master=d1429a46492783c4e773d6ccb17b606ca48f5113`；审计起点 PR #38 `2955432290cb6475e8dfceb960e9a0c388be085f`；本轮开发起点 #38 `4689398b0bb6e57091c3059172269873e1a9f0f5`、PR #39 `c31d2bf2e3a3918e03eb1a2c17ed65662b930118`，均仍 OPEN/DRAFT。正式分支未改动。

本轮新增[完整玩家链路审计](audit-2026-11-28/FEATURE_FLOW_AUDIT.md)、[美术分发与许可审计](audit-2026-11-28/ART_AUDIT.md)、[逐文件及模型包内部清单](audit-2026-11-28/ASSET_INVENTORY.csv)、[真实双版本客户端隔离实验](audit-2026-11-28/EXPERIMENTS.md)和[后续玩家流程任务](audit-2026-11-28/NEXT_TASKS.md)。模型/动态图标/Shader隔离显示和重载成功，不提升生产移植状态；审计时的 Neo JAR 尚不含原版美术；此前开发已将当前分发美术及原双狐包接入原生开发 JAR；作者后续决定 1.21.1 首发延期赤月，独立赤月图标现从资源输入排除并增加 JAR 检查（新 HEAD 待构建），实际运行范围见[本轮交付记录](NATIVE_GAMEPLAY_DELIVERY.md)，打包不等于执行器或渲染完整接通。旧BGM、旧重复包、独立赤月外观当前不分发，不自动恢复。此前CI已修复，共享/原生服务端通过的具体边界见审计，不再以历史失败标记作为当前阻塞。

状态：**完整**＝正式入口、执行、资源及必要验证均完成；**核心未验证**＝执行路径存在但缺本轮原生验收；**部分**＝仅部分行为或开发入口；**未移植**＝没有接入新平台；**外部阻塞**＝已确认具体缺失的外部条件；**退役**须明确批准。**主动延期（Deferred）**＝经作者批准，本次 1.21.1 首发不要求该功能；不是退役，也不是已完成。赤月、赤月专属魂核/限伤追偿与 Blade Tetra 联动延期；Forge 保留完整行为。其余功能仍按原验收门槛。

Forge 列表示正式源码的实际实现，不代表本轮已经重新验证所有旧玩法。保留在 NeoForge 工作树的 `src/main` 不进入新版本编译或打包，因此不算已移植。以下路径以对应平台源码目录为根；同一行不能用配置存在代替执行器存在。

| 功能 | Forge 1.20.1 实现证据 | NeoForge 1.21.1 状态与验收缺口 |
|---|---|---|
| 契约缔结台及 GUI | `init/ModBlocks`, `ModMenus`, 配方序列化器与 shrine 模块 | **部分**；正式 `maid_weapon:maid_injector` block/menu/recipe 与原四槽 GUI 已接入；真实客户端已缔结，原生服务端覆盖迁居/重绑；剑灵特殊注入仍缺 |
| 普通女仆捕获/显现/归刃 | `system/contract/ContractLifecycleService` | **部分**；正式武器配方→TLM 原生魂符捕获→契约台→基础交互早期已实机；当前恢复原 `]` 显现/32 格内归刃，右键交给 TLM GUI；原生夹具覆盖身份、物品与余额；完整异常恢复仍缺 |
| UUID、主人与账本权威 | `ContractCarrierData`, `ContractRecoveryJournal` | **部分**；`storage/NativeContractStore`、组件/附件/日志已通过原生生命周期、旧票拒绝与正常重启夹具；完整异常退出/多世界/正式入口验收未完 |
| 多契约通道 | `ContractChannelStorage`, `IntrinsicSpiritOriginData` | **部分**；`NativeChannelService` 支持封存选择和开发物品循环；显现中拒绝切换，正式契约剑已接入可改键 `[` 的分页选择界面、当前/目标票据绑定和服务端全封存校验；新增负向夹具待当前 HEAD CI，尚无真实客户端截图 |
| 内置剑灵来源 | `IntrinsicSpiritOriginData`、白狐/黑狐祭坛获得路径 | **部分**；确定性 grant 账本与开发预设；神社白狐已接入真实供奉 grant（待新 CI）；水晶不是正式获得方式 |
| 解绑/重新绑定/魂符迁居 | `ContractInteractionService`, transfer 服务 | **部分**；普通契约由正式契约台导出原生魂符、旋转票据、重绑、正常释放/再次原生捕获已执行服务端负向夹具；内置剑灵迁居仍缺 |
| 紧急恢复/遗失武器/女仆重生 | `ContractAnomalyRecoveryService`, `ContractCarrierLossService`, rebirth 服务 | **部分**；诊断、检查点、已加载实体协调；未确认状态保持隔离，尚无完整恢复玩法 |
| 正常停服/重启 | Forge 原生恢复夹具 | **部分**；原生双次启动持久化夹具通过；普通正式玩家存档/客户端停止后重进已实机；迁居提取/重绑保留 UUID/binding 及原外观；显现中重启通过已有唯一实体+附件+账本+精确 live ticket+原 MANIFEST 日志作本会话实证授权，不生成实体；无证据、未知 Schema 和未完成事务保持隔离 |
| 掉线/死亡/跨维度 | deployment、companion 与 oath 事件 | **部分**；NeoForge oath/白狐清理存在；完整生命周期与多人验收缺失 |
| 装备投影和恢复 | `system/deployment/ContractProjectionMode`、投影服务 | **部分**；三种正式投影饰品及原配方、实际 TLM 手/护甲槽、首投影/首终极独立判定、原件返还与保护已实现；原生和真实 GUI 证据见 NATIVE_PROJECTION_DELIVERY.md；可选武器/魔法适配未完成 |
| 随行/战斗协同/工作与任务路由 | `ContractCompanionService`, `ContractCombatTaskRouter`, `MaidCareTaskSystem` | **部分**；原 `]`/`O` 按键、手动随行、32 格召回、原特效/问候、TLM 驻留/名额、自存载体救回和非驻留退出回收已接入；保留原任务/作息，不启用现行正式版已关闭的自动工作策略；Attack 手动选择跨归刃保留、真实女仆近战及自存载体救回已有实机；遗失和全任务交接未完 |
| 安全喂食/护主/安全回收 | companion、`ContractGuardPolicy`、TLM 饰品权限 | **部分**；正式护主结/配方、真实伤害 Pre/Post 与下一 Tick 扣血确认、用户配置/饰品权限、冷却和安全定时归刃已有原生实际执行回归；TLM 真实进食继续，归刃恢复借用副手；全部护主/工作/可选联动仍待验收 |
| 独立共鸣池/重复支付防护 | `system/resonance/ResonanceService`, `ResonancePoolSavedData` | **部分**；`NativeResonanceService`、独立 SavedData 与 attempt 收据已有原生支付/恢复与重启夹具；全部正式技能与自定义配置未完 |
| 共鸣恢复/战斗状态/击杀协同 | `ResonanceRecoveryEvents`, activity tracker | **部分**；原生恢复、显现/归刃击杀及原生拔刀剑弹射物的发射证据；多数其他远程/第三方归因仍需专用入口 |
| 初醒/流转/无尽灵脉 | `ResonanceProgressService`, 升级物品 | **部分**；正式原 ID、原动态图标/配方已接入，使用用户配置倍率；仍需完整三阶段实机成长验收 |
| 无尽契约饰品与槽权限 | `ContractBaubleEffects`、TLM 原生槽注册 | **部分**；正式 `endless_contract`/`oath_ring` 已绑定真实 TLM 权限；原生配置和槽判定已有夹具；三种投影前置已接入；全部祭坛合成及可选投影适配仍缺，不能宣称正常获得闭环 |
| 配置数值兼容 | `MaidWeaponConfig`, `ContractRulesConfig`、各专用 config | **部分**；三份原版声明配置已适配 NeoForge；共鸣上限/单位/恢复、击杀奖励/成长定制、oath 燃烧/反噬与快照限制使用加载值，原生自定义配置夹具通过；其余配置及调用方仍缺 |
| 成长等级/技能数据重载 | `ContractMasteryData`, ability registry/reload | **部分**；保留 1.20.1 等级、怪物 Tier、Boss 计数及自定义升级规则；补显现态归因、升阶提示、`/maidweapon mastery` 与操作员 `/maidweapon level`。白狐和黑狐路线说明来自服务端成长定义；不自动转换 1.20.1 世界，也未接入赤月执行器。 |
| 同契之证/护主结/并契之环 | mastery/support baubles 与 `OathService` | **部分**；同契之证用归刃女仆真实饰品栏与等级/好感计算，无共鸣费用；接入有凭据的普通兼容武器和原版弓弩箭矢，保持同目标结算窗口。联动弹射物及 Boss 各自的数值、阶段保护需按实际可选模组继续验证。 |
| O 键完全显现/燃烧/休整/反噬 | `system/oath` 与客户端按键/同步 | **部分**；`NativeOathService`, `NativeOathData`, O 键 payload 存在；默认 O 激活/燃烧/再次 O 结束、期间 ] 不召回已真实客户端执行；完整演出、剑灵联动、多女仆与耗尽反噬实机仍缺 |
| 白狐获得/觉醒/驻留/黑狐协同 | `system/fox` 与神社、原居、黑狐胜利凭据 | 蛋糕与所需击杀数用于领刀，净化 SE 不需要通关；原居的成长祝福只在原主击败黑狐后觉醒。Lv7 下黑主白副的有效攻击可触发共鸣，用白狐共鸣池结算。受伤害上限保护的未知联动仍不附加刃伤。 |
| 白狐守护/净化/治疗/护盾/机动 | `WhiteFoxBlessingService` 与成长数据 | **部分**；`fox/NativeWhiteFoxService` 有真实执行；仍缺完整演出、原生验收与阶段区别核对 |
| 白狐誓约/免死/冷却 | `WhiteFoxBlessingCooldownData`、blessing service | Lv10 免死先按血量与旧吸收结算，共鸣仅支付额外净化、盾与保护，不是保命门槛。新的白狐盾在同次伤害扣完旧盾后安装，即使玩家原本只有 1 点生命。终端/客户端演出另验。 |
| 黑狐召唤/维持/模式/SA | black fox、sealed sword core 服务 | **未移植**执行器；`BlackFoxSwordCoreGrowth` 仅描述能力 |
| 黑狐挑战/Boss/场景 | black fox boss/arena/challenge 与对应资源 | **专服夹具已验证**；独立竞技场、Boss 与封印、终局核心和 DEFEATED 已接线。正式神社梦境入口、胜负结算和玩家客户端待验收。 |
| 赤月觉醒/绯月之庭/血月暴走/残月·不归 | `system/akatsuki/AkatsukiDomainService` 等 | **主动延期（Deferred）**；当前未移植执行器；`AkatsukiDomainGrowth` 仅成长资料 |
| 空间斩/魂核/普通暴击/幻影剑 | `system/akatsuki/soul` | **主动延期（Deferred）**；当前未移植原生实体与伤害链 |
| 伤害观察/凭证/债务/限伤追偿 | `akatsuki/provenance`, `SoulDamageDebtService`, `SoulDamageEngine` 与 Mixin | **主动延期（Deferred）**；当前未移植；不能直接复用 Forge 事件顺序，未知 Boss 不应追偿 |
| 断月蚀轨/成长/完全显现演出 | soul eclipse 服务与客户端资源 | **主动延期（Deferred）**；当前未移植 |
| 万华御札轮盘/输入/符式 | `system/danmaku`, 客户端轮盘与网络 | **未移植** |
| 幻灵剑/波次/追踪/命中间隔 | `compat/tlm/danmaku`, `DanmakuWaveSessions`, hit budget | **未移植**原生执行器；通用 verification 技能是测试用空效果，不是万华御札 |
| 万华防御/拦截/支付/无尽联动 | `DanmakuGuardService`, combat/payment 服务 | **未移植** |
| 契约内部空间/入口/安全离开 | interior 服务、dimension/worldgen/structures | **未移植**；旧维度 JSON 未加入新构建 |
| 居民/活动/家具/装饰/权限/区块 | interior/home life 服务与持久化 | **未移植**；尚无 NeoForge 实例和加载策略 |
| 共鸣 HUD/契约显示 | Forge network/HUD | **部分**；真实客户端正式剑显现/归刃分别显示 Manifested/Stored 与 1000/1000；完整成长/技能 UI 未完成 |
| 网络安全及专用服务端隔离 | Forge `SimpleChannel` 与客户端隔离 | **部分**；原生 bounded payload、服务端费用与权限；完整消息集未迁移 |
| Items/Blocks/BlockEntities/Menus/Recipes | `init/ModItems`, `ModBlocks`, `ModMenus`, `ModRecipeSerializers` | **部分**；正式 mod ID 恢复为 `maid_weapon`；三把契约剑、契约台、灵脉/水晶、五投影/终极饰品、护主结及同契之证已有原生注册，十四条原配方已有旧轮验证，同契之证为第十五条转换配方（新构建待验证），祭坛实际合成仍待验收；未实现物品不注册空壳；旧 probe 只作隔离夹具 |
| Entities/Effects/Sounds/Particles/Tabs | `ModSoulEntities` 与其他实际注册点 | **未移植**正式完整集合 |
| Data Components/Attachments | Forge NBT/Capabilities | **部分**；原生 typed components/attachment 已接入开发流程；不是 ForgeCaps 的自动转换 |
| 模型/贴图/动画/GUI/声音/粒子/Shader | `assets/maid_weapon/*`、TLM ZIP 内部和 Java 程序化视觉；见逐文件清单 | **部分**；当前分发 assets/许可/双狐 ZIP 纳入开发 JAR，普通女仆原双狐模型、正式剑与原粉色 GUI 已实机显示；技能程序化视觉/实体动画控制、Shader 生产接线与音频试听仍缺；撤下内容不恢复 |
| 中英文文本/手册/配方/战利品/进度 | `assets/maid_weapon/lang`, Patchouli, `data/maid_weapon` | **部分**；全量现行中英语言及手册素材打包；核心新增交互双语、原版八条配方确定性转1.21格式；手册运行加载/内容可达、其余配方/loot/进度仍缺 |
| Touhou Little Maid | 原生 TLM 1.5.3 Forge 适配与夹具 | **部分**；固定 `1.5.3-neoforge+mc1.21.1`，直接 API；仍需全任务/装备验证 |
| SlashBlade | 原生 compat 与 Mixin/版本门控 | **部分**；2.2.1 compileOnly/可选运行，原生持久 blade state、命名刀注册与刀架保护已接入；2.2.2 运行、通用拔刀剑契约、SE 与材料防损仍待验收 |
| Blade Tetra | Forge compat 与 Mixin/版本门控 | **主动延期（Deferred）**；未确认 Tetra/Blade Tetra 可用的 1.21.1 正式版本；不注册占位入口 |
| Epic Fight / TaCZ | Forge 任务、投影、伤害联动 | **未移植**；Forge TACZ 历史 CI 成功不代表 NeoForge 兼容 |
| Goety / Iron's / 其他可选联动 | `forge/compat` 与 mixin 配置实际清单 | **未移植**；仍需逐个核实发布版本和真实 API |
| 旧武器/快照/共鸣/成长导入 | 旧 SavedData、物品 NBT、ForgeCaps | **未移植**正式导入；legacy snapshot codec 是探索性夹具，不是完整世界升级工具 |
| 多通道/嵌套物品/内部空间旧数据 | 对应旧存储与空间文件 | **未移植**；没有真实旧样本完整迁移验收，不应操作正式存档 |
| Java 17 公共业务规则 | PR #39 平台 adapter 委托纯 Java 源码 | **部分**；共鸣/成长/oath/技能费用等已共享；平台事件、注册与渲染保持隔离 |
| 共享成长资源 | 原 sealed core/white blessing/akatsuki 三份 JSON | **部分**；移入 `src/shared/resources`，JAR与master原JSON字节一致，共享/原生加载检查已有证据；不表示黑狐/赤月执行器完成 |
| 双版本同步 | `tools/porting/shared_patch.py`, `check_shared.py` | **部分**；明确共享树、确定性补丁、漂移诊断；不覆盖平台实现 |

## 当前安全与发布边界

普通物品不保存完整女仆快照；共鸣、成长独立存储，但当前 NativeContractStore 仍把身份/阶段与完整快照放在同一 SavedData，不能宣称已经完全按写入频率拆分。未知 schema 必须保留并拒绝写入。已加载实体缺席不能证明未加载实体不存在。事务证据不足应隔离，不能因玩家需要取回而重建实体。

本轮检查到的旧 CI：#38 编译重载歧义；#39 共鸣夹具完成 OATH_NATIVE_PASS 后在辅助饰品 `disabled overrides accessory` 失败，伴随 NightConfig 文件监听重载。费用/恢复断言已走过不等于完整夹具通过。最终结果应以交付报告和新 HEAD 的运行记录为准。

**当前不满足正式游玩验收条件。** 正式 ID 已用于有真实执行的基础内容，必须继续补齐首发范围内的白狐、黑狐及万华执行器、完整装备/随行与联动、内部空间、完整客户端与资源；禁止将开发构建标记为完整产品。无实机截图、未执行和跳过的测试均不得写成通过。

### Native Manka increment

Manka talisman, original altar recipe, native TLM bauble authorization, four original formations, collision hit budgets, staggered shots, guard interception, hold/tap wheel and one-byte intent are wired. No client visual packet/extra renderer parity or SlashBlade projectile provenance yet. CI and actual client acceptance pending; do not mark full.

### Native interior, Purifying Edge and Black Fox preparation

- Interior: real dimension, five original terrain themes and monotonic ring generation, persistent binding/owner/maid plots, native resident manifest/capture and return coordinates, basic boundary/bed/drop protection. Home furniture/activity and complete client/abnormal recovery remain partial.
- White Fox: original non-copyable native SE and direct-melee strength/health supplement, test fixture. Indirect SlashBlade damage provenance is not yet supported.
- Black Fox: original arena generator/dimension, persistent shrine anchor, isolated arena allocator, original combat timing/skill selection/parry policies and escrow adapter. **No playable challenge entry, boss, reward or sword core has been enabled.** Runtime controller, native combo/guard/provenance, entities, renderers, SA and verified rewards remain blocking. No replacement boss or automatic grant.
- Manka: additional server acceptance fixture for all four fees, native TLM slot, collision callback, projectile publication and cancellation. Client and multiplayer stress not yet verified.

- Black Fox optional combat bridge: typed registered B1–B7 state driver, native target-selector isolation and exact native Just Guard observation, per-scope projectile cleanup; optional server fixture runs real registered B1 callback. Boss actor/controller, full B chain real timing, other skills and final rewards are not enabled yet.

- Black Fox server execution: original controller, phase-one and final-stand skill executors, real registered transient Boss, seal/final-core/minor-cut entities, typed native phantom/drive/visual and guard adapters. Native damage isolation, projectile origin, config difficulty and session cleanup. Disposable real-boss fixture added; no public challenge entry/rewards or full client rendering enabled. Presentation currently uses native particles and vanilla boss bar; original custom effects/render/SA remain pending.

### 黑狐 1.21.1 编译修复与正式入口审计

- 锁定 Java 21、NeoForge 21.1.228、TLM 1.5.3 NeoForge、SlashBlade Resharped 2.2.1（Modrinth `IEvIPjvJ`）。Boss 使用 NeoForge 的 `onAddedToLevel` 在入场后关闭 SlashBlade 通用眩晕目标，幻影剑发射从 `TRIDENT_THROW` 的 Holder 取得原音效。
- [CI 47457644667](https://github.com/Bluelgin/Contract-Blade/actions/runs/47457644667) 对 `c29473a1f4ab6d4c9508af063349be1af68f3416` 通过构建、单测、TLM 专服及实际重启、SlashBlade 专服。原生夹具覆盖外人伤害拒绝、Boss 对挑战者攻击的受击回调、幻影剑阵清理、四枚真实封印核心、致命伤转入终局、真实终局核心破坏及 DEFEATED。B1 注册回调及 Just Guard 已通过，B2–B7 和完整 B1–B7 时序仍待验证。
- 正式神社睡眠入场、回程和胜负授予尚未接线。战斗会话只保留瞬时 DEFEATED，正式获取黑狐、专属 SA/剑核及客户端模型/动作、特效、音效和专属演出均待验收。当前粒子和原版 BossBar 只作为开发表现。
- 旧版原刀托管的 SavedData 写入为异步，原刀移除前没有落盘确认。此记录描述上一个已验收基线，后续托管实现见下节。

### 黑狐原刀托管与崩溃恢复

- 复用事务日志的临时文件同步、原子替换和目录同步。事务记录保留玩家、原刀架 UUID、维度、锚点、完整 ItemStack 和前一次凭据。先核对原刀架实体区块中实际存在的原刀，再提交托管意图；清空时把事务标记与刀架物品状态写入同一实体记录。
- 返还前区分仍在原刀架的原刀、空刀架上的精确托管标记，以及已写入但尚未确认的原刀。有原刀时仅确认，只有空刀架与托管标记一致时才放回一把。释放前强制同步实体区块并读回原 UUID、锚点、标记和原刀组件，随后提交持久收据。收据阻止重复恢复，即使原刀已从刀架取走。
- 原刀架缺失、被替换、标记未知、新旧证据冲突或旧版仍有托管票据时保持锁定。原记录留在磁盘，自动恢复需要能够核对的证据。正式神社入口继续关闭。正式回程、胜负授予及玩家取刀进背包的交接仍待接线与验证。
