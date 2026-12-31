# 双平台构建与维护 / Dual-target builds

同一默认分支（master）包含 Forge 1.20.1 与 NeoForge 1.21.1；每项变更在两套原生工具链独立验证。历史分支及其许可、提交和测试证据保持原样。旧 Part 仍不属于当前 Core 发布。

## 目录与边界

| 目录 | 职责 |
| --- | --- |
| `/` | ForgeGradle 8.7 wrapper/project/settings/properties; Java 17, base build output `build/` |
| `platforms/neoforge-1.21.1/` | ModDevGradle 2.0.95, Gradle 8.14.3 wrapper, Java 21; own `build/`, `.gradle/`, `run/` |
| `src/main/{java,resources}` | Forge 原生实现及有许可的公共运行素材 |
| `src/test/java` | Forge 原生单元测试 |
| `src/port/{java,resources}`, `src/portTest/java` | NeoForge 原生实现、资源覆盖及测试 |
| `src/shared/{java,resources}`, `src/sharedTest/java` | Java 17 兼容、无 MC/loader/TLM 依赖的共用规则、资源和测试 |
| `tools/porting/forge_reuse_manifest.json` | 审核过的 Forge Java 源复用名单；仅转换包名/导入声明 |
| `docs/porting/` | 移植状态、旧测试证据、发布与存档边界 |
| `art/`, `ASSET_SOURCES.md` | 美术原稿与许可；非整个目录直接入包 |

不通过互相覆盖源码完成构建。NeoForge 只直接编译 port 和 shared Java，
按显式 manifest 生成选定的 Forge 源到自己的 build/generated/nativePortSources；
Forge 启用 shared、但不编译 port。本地调试存档不得跨平台共用。
Gradle 项目缓存与输出分离；默认全局依赖下载缓存由 Gradle 管理，
若需完全隔离，可分别设置 GRADLE_USER_HOME 后执行。

## 构建与验证

JDK 17 shell，在仓库根目录：
```sh
./gradlew --no-daemon build -Pci=true
```
参照 [.github/workflows/core-ci.yml](../../.github/workflows/core-ci.yml) 所列可选 API 与运行依赖；
本地开发依赖存放在原 `libs/` 或 `tmp/compat-test/`，不提交。

JDK 21 shell，在仓库根目录：
```sh
python3 tools/porting/check_probe.py
python3 tools/porting/check_shared.py
(cd platforms/neoforge-1.21.1 && ./gradlew --no-daemon build)
python3 tools/porting/audit_reuse.py --verify-generated
python3 tools/porting/smoke_server.py
```

Windows 在对应目录执行 `gradlew.bat`。注意不能在仓库根用 NeoForge wrapper
但不切换 Gradle project 目录。两个构建均使用同一 Git revision，无需 shared_patch
在分支间同步；旧脚本作为历史工具保存。两套 CI 都检查 master 与针对 master 的 PR。

## 关键机制实机验收

Forge 常规 CI（master 推送与 PR）或开发者本机（新建隔离测试目录，不使用玩家存档）：
```sh
python tools/run_shared_interior_native_validation.py --output /tmp/contract-shared-interior-native
```
该入口先执行 `validate-shared-interior` 和 `validate-shared-restart-prepare`，
正常停止并重启同一测试世界，再以 `validate-shared-restart-verify` 和有界
`validate-shared-restart-retry` 确认真实女仆身份与死亡物品领取记录。包装脚本
仍需在本次整合后的 CI/实机正式验证，不把旧分支原生验收结果当作新入口验收。

NeoForge 的专门 CI 同时运行共享内景重启、死亡领取和普通/SlashBlade 的创造与生存经验校验。
不将已测试的不同平台旧分支 JAR 误当作整合后的新构建。

## 发布准入

当前 NeoForge 仍是 DEV-INCOMPLETE；不做跨版本自动存档升级承诺。Forge 与 NeoForge
保持实际 mod ID maid_weapon 和独立 loader 元数据、独立注册与序列化适配。不要把
旧音乐或未完成模型打入 JAR；保留原始许可证、署名和现有 build 过滤规则。
正式发布前分别验证实际 loader server/client、存档重启、关键合约生命周期和数据安全、
可选联动及功能差异；只在准确范围内发布独立版本的 JAR，不将 CI artifacts 当作正式发布。
