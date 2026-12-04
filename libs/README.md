# Forge build dependencies · Forge 构建依赖

The binaries listed here are pinned `compileOnly` inputs for Minecraft 1.12.2 / Forge 14.23.5.2864 / Java 8. They are separate mods, not bundled in Cogwork Bridge and not installed by Gradle. Do not copy the whole directory into `mods/`. Never put Create or the Cleanroom dependency jars here.

本目录只维护下面两份固定版本的 `compileOnly` 依赖，不会一起打进齿轮桥接器，也不会自动进入游戏。原版 Create 由玩家自己放进实例的 `mods/`，不进入仓库。JEI、拼音搜索和 FFD 的编译接口由 Gradle 从 CurseMaven 获取，运行时按根目录 [README](../README.md) 安装。

| JAR | SHA-256 | Usage / 用途 |
| --- | --- | --- |
| [`ponder_legacy-0.3.7-beta-forge.1.jar`](ponder_legacy-0.3.7-beta-forge.1.jar) | `b74db6c347059f3481e4661558e1dbb0be99799f4570e2a6466cf9fa56e34d8f` | Full Java 8, reobfuscated Forge build with modid `ponder_legacy`. Enables the adapter at build time; optional on the client with **MixinBooter 10.7**. Replaces the incompatible Cleanroom `ponder-legacy-1.7.1.jar` on this branch. |
| [`CraftTweaker2-1.12-4.1.20.699.jar`](CraftTweaker2-1.12-4.1.20.699.jar) | `0c7d4b303322604c62bed0494f45ea0104c10fdbd4b54db777228c05c134ea50` | Full CraftTweaker release JAR; contains the CraftTweaker API and ZenScript. Optional at runtime for recipe scripts. Do not install separate API/ZenScript JARs. |

### Provenance and notices · 来源与许可

- **Ponder** was built from the `0.3.7-beta` [Ponder-for-1.12.2 backport](https://github.com/MCMGGF/ponder-for-1.12.2), credited to **wuxiaoya** and based on [The Create Team's Ponder](https://github.com/Creators-of-Create/Ponder). The Forge build uses Java 8 / ForgeGradle and does not ship the Cleanroom-only recording subprocess. Its accompanying [Ponder MIT license](licenses/Ponder-Legacy-LICENSE.txt) is part of this distribution.
- **CraftTweaker** is the unchanged `4.1.20.699` JAR from the local dependency set. See the [CraftTweaker 1.12 source](https://github.com/CraftTweaker/CraftTweaker/tree/1.12), the [CraftTweaker MIT license](licenses/CraftTweaker-LICENSE.txt), and the [MIT license for the included ZenScript](licenses/ZenScript-LICENSE.txt).
- Keep the corresponding license notices with redistributed copies. Cogwork Bridge's own `LICENSE` does not replace these notices.
