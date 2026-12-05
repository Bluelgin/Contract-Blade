# 本地开发验收（非正式游玩版）

本轮构建使用正式 `maid_weapon` ID，但仍不是完整移植包；测试物品隔离在 `maid_weapon_port_probe`。不要放入正式旧存档，也不要与 Forge 1.20.1 JAR 混装。

## NeoForge

建立全新实例：Minecraft 1.21.1、Java 21、NeoForge 21.1.228、Touhou Little Maid `1.5.3-neoforge+mc1.21.1`，将 `contract-blade-1.21.1-DEV-INCOMPLETE-0.0.0-port-dev.jar` 放入 mods。普通契约有缔结台与 GUI；万华、内部空间和黑狐都有可执行版本。黑狐仍需实验开关，赤月和部分联动未移植，不等于可发布。实时验收状态以 [1.21.1 发布门槛](RELEASE_GATE_1_21_1.md) 为准。

源码验证：

```
python tools/porting/check_shared.py
python tools/porting/test_shared_patch.py
./gradlew --no-daemon build
python tools/porting/smoke_server.py
./gradlew --no-daemon runClient
```

smoke 脚本只创建 `run/native-gameplay-ci-server` 的一次性世界，通过本地 RCON 执行真实 TLM 生命周期与重启夹具，不读取正式玩家存档。不要手工在该目录存放有价值的世界。完整测试列表与断言见脚本及 `NativeTlmRoundTripCommand`；普通夹具指令仅在烟雾脚本开启测试开关后注册，不是正式玩法入口，切勿在正常世界中开启。

客户端验收先检查主菜单的 Mods 中是否加载 NeoForge、TLM 和 Contract Blade。

普通入口：按原配方用木剑和 TLM 空魂符合成契约之刃；用 TLM 魂符捕获自己的女仆，在契约台放入武器与魂符并点击缔结。取出武器，主手持有按 `]` 显现/32 格内归刃；`O` 为完全显现。正式多通道选择 UI 尚未完成，不把开发物品的潜行右键当成正式入口。普通契约迁居：在台上放入已归刃的武器和空魂符，提取后可重绑到空契约剑；直接使用迁居魂符则安全释放女仆。不要复制物品作为“备份恢复”，旧票会被拒绝。

以下仅为夹具：开发载体支持对自有女仆捕获、对方块显现、显现后右键空气归刃、潜行右键循环封存通道；O 键为开发完全显现入口。开发水晶不能代表正式白狐觉醒。任何未亲自执行的行为都不能标为实机通过。

## Forge

Java 17，固定原生依赖见 Core CI：TLM 1.5.3 Forge、TaCZ 1.1.8 仅用于相关编译/投影夹具。

```
./gradlew --no-daemon build -Pci=true
python tools/run_stage_three_tests.py --gradle ./gradlew --fixture resonance --compat vanilla
```

resonance 夹具必须同时有共鸣、完全显现、辅助饰品三项 PASS，并执行第二次服务端启动验证持久化。保留完整日志；任何缺标记、异常、跳过或取消均不等于通过。

## 已知边界

没有已验证的 1.20.1 → 1.21.1 正式世界导入工具。旧 ForgeCaps、嵌套第三方物品及内部空间不能自动升级。完整未完成项见 `PARITY_MATRIX.md`；第三方已发布版本与实际联动分开记录于 `COMPATIBILITY_1_21_1.md`。本轮不得发布 Release 或替换正式分支。

普通载体首次显现时会经服务端账本校验升级为通道载体；显现期间保留引用，HUD 可显示 live 余额。归刃只回收当前选中、已加载且属于该主人的女仆，不强制加载区块；跨维度实体仍由生命周期校验拒绝。新增 `PORT_NATIVE_PLAYER_CARRIER_PASS` 必须通过真实物品入口验证这条路径与旧副本拒绝。

普通交互客户端与手动 runServer 使用 `run/native-gameplay-server`；自动烟雾验证另用 `run/native-gameplay-ci-server`，避免手动实验的待重启记录混入验收。原件返还沿用旧版：先背包，满包余量掉落女仆脚边；不要删除她的投影恢复记录。详见 NATIVE_PROJECTION_DELIVERY.md。

双端开发调试先完整执行 `./gradlew build` 并确认通过，再启动服务端并等待 Done，最后启动客户端。同一检出避免并行增量编译；本轮在已验证构建之后，两端启动使用 `-x compileJava -x processResources -x generateNativeResources` 复用已完成输出。修改源码后必须先重新完成构建。此启动方式不代替构建、业务测试或原生验收；普通本地玩家优先按上文将测试 JAR 放入独立 NeoForge 实例。

## 黑狐专服验收

使用 Java 21 及分支锁定的 NeoForge 21.1.228、TLM 1.5.3 NeoForge 和 SlashBlade Resharped 2.2.1。隔离 checkout 首次运行会创建一次性世界。

```sh
./gradlew --no-daemon build --stacktrace
python3 tools/porting/smoke_server.py
CONTRACT_PORT_SLASHBLADE=1 python3 tools/porting/smoke_server.py
```

第三条命令通过 RCON 调用开发夹具。检查 `NATIVE_BLACK_ARENA_PASS`、`NATIVE_BLACK_COMBO_PASS`、`NATIVE_BLACK_BOSS_PASS` 和干净停服。Boss 夹具用真实注册实体与伤害回调验证阶段及退场，战斗时钟在夹具中推进。原刀夹具检查异主、重复请求、占用刀架、原组件保留和托管后重启，随后再启动一次验证已清除的票据。对应标记为 `NATIVE_BLACK_ESCROW_PREPARED`、`NATIVE_BLACK_ESCROW_RESTART_PASS` 和 `NATIVE_BLACK_ESCROW_SETTLED_PASS`。

正式游玩验收仍需真实玩家从神社睡眠进入，获胜或失败后安全回程，并验证原刀只结算一次、崩溃恢复、正式黑狐获取、完整 B1–B7 和客户端表现。

### 原刀托管的非正常退出

在独立 checkout 中运行完整矩阵，每个故障点使用自己的全新专服世界。

```sh
CONTRACT_PORT_ESCROW_CRASH=1 python3 tools/porting/smoke_server.py
```

可用 `CONTRACT_PORT_ESCROW_STAGES` 指定逗号分隔的故障点。完整矩阵覆盖原始刀架落盘、托管日志替换前/后/同步完成、清空刀架前后持久化边界、返还实体落盘前后、收据替换前/后/同步完成、托管和收据写入失败、未知标记及旧刀架标记覆盖。每例先用真实 JVM `halt(86)` 非正常退出，再启动同一世界验证原刀和异主拒绝，第三次启动验证持久收据和防重放。证据不匹配时夹具先验证拒绝自动返还和日志逐字节保留，再补回夹具独立记录的证据以检查可恢复性。

通过标记为 `PORT_NATIVE_ESCROW_ABRUPT_EXIT`、`NATIVE_BLACK_ESCROW_CRASH_RECOVERY_PASS`、`NATIVE_BLACK_ESCROW_CRASH_REPLAY_PASS` 和最终 `PORT_NATIVE_ESCROW_CRASH_MATRIX_PASS`。进程退出覆盖真实 JVM 中断和新进程重载。物理断电、跨时间点混合恢复备份、玩家正式获取和背包持久化交接属于独立验收。
