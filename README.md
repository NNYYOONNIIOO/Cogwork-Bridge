# Cogwork Bridge · 齿轮桥接器

[![Forge build](https://github.com/NNYYOONNIIOO/Cogwork-Bridge/actions/workflows/forge-build.yml/badge.svg?branch=Forge)](https://github.com/NNYYOONNIIOO/Cogwork-Bridge/actions/workflows/forge-build.yml)

[简体中文](#简体中文) · [English](#english) · [Cleanroom 版](https://github.com/NNYYOONNIIOO/Cogwork-Bridge/tree/Cleanroom)

## 简体中文

**Forge 分支**面向 **Minecraft 1.12.2 / Forge 14.23.5.2864 / 64 位 Java 8**，支持客户端与独立服务端，不需要 Cleanroom。桥接器实现了传动、机械加工、物流、流体、移动结构等 Create 玩法。目前仍是 Alpha，并非 Create 1.21.1 的完整复刻。Cleanroom 版在独立的 `Cleanroom` 分支，两版不要混装。

### 安装

在客户端和服务端各自的 `mods/` 放入以下三个 JAR：

| 文件 | 要求 |
| --- | --- |
| `cogworkbridge-forge-0.1.0-alpha.jar` | Forge 版桥接器，modid 为 `cogworkbridge`。下方有构建命令。 |
| Farmer's Future Delight（`farmers_future_delight`） | 必需；已实测 **1.7.1**，桥接器声明最低为 1.6.0。 |
| 原版 Create for Minecraft 1.21.1 | 自行取得并原样放入 `mods/`。只放一份，已验证 `create-1.21.1-6.0.10.jar`。 |

**原版 Create 可以直接放进 `mods/`**，不需要 `.meta`、额外启动参数或预先创建 `cogworkbridge-resources/`。桥接器只读取资源和配方，不下载、不修改、不打包该 JAR，也不执行其中的代码或 Mixin。此安装方式适用于标准 Forge 和没有 Forge 1.12 启动钩子的原版 Create 档案，不适用于任意重打包的模组。想把原版 Create 单独存放时，可在 `mods/` 旁手动建 `cogworkbridge-resources/`，只在该目录保留一份。缺包时查客户端 `logs/latest.log` 或服务端控制台里的 `CogworkBridgeCore`，提示会列出路径。旧 `create_retro` modid 的存档不会自动迁移。

### 可选联动

| 联动 | 安装与已验证版本 |
| --- | --- |
| 思索（Ponder） | 默认构建已包含 Cogwork 教程适配器。在**客户端**安装 [`ponder_legacy-0.3.7-beta-forge.1.jar`](libs/ponder_legacy-0.3.7-beta-forge.1.jar) 和 **MixinBooter 10.7**。独立服务端无需安装两者。不要用 `ponder-legacy-1.7.1.jar` 或旧 `1.3.0-alpha.1` 替代。可对机械压力机按提示键，或用 `/ponderui cogworkbridge:mechanical_press` 复测。Forge 版 Ponder 不支持依赖 Cleanroom 的沙盒录像子进程。 |
| JEI | 客户端可选，已验证 **4.24.0.1040** 的机械压力机及序列组装配方。 |
| Just Enough Characters | 客户端可选，已验证 **1.12.0-3.7.4**：简体中文下在桥接器创造标签输入 `chuangzaomada` 可找到创造马达。 |
| CraftTweaker | 配方脚本可选，使用 [`CraftTweaker2-1.12-4.1.20.699.jar`](libs/CraftTweaker2-1.12-4.1.20.699.jar)。联机时两端建议使用相同的模组和脚本，以对齐 JEI 显示与实际配方。 |

只有安装思索的客户端才需要 MixinBooter。`libs/` 是构建依赖目录，不是整包安装清单，不要把整个目录复制到 `mods/`。

### 从源码构建

也可以在 [GitHub Actions](https://github.com/NNYYOONNIIOO/Cogwork-Bridge/actions/workflows/forge-build.yml) 打开一次成功的运行，在 **Artifacts** 中下载 `cogworkbridge-forge-*`。解压后取其中的 JAR 放入 `mods/`；同时提供 `SHA256SUMS.txt`，产物保留 30 天。工作流在推送 `Forge`、以 `Forge` 为目标的 Pull Request 或手动 **Run workflow** 时运行。

使用 **JDK 8**（不是仅有 JRE），将 `JAVA_HOME` 指向它。仓库附带 Gradle 5.6.4 Wrapper 和固定版本的本地编译依赖；首次构建需要联网获取 Forge、映射及其他 Maven 依赖。构建不需要原版 Create JAR，也不需要额外指定 Ponder 路径。

```powershell
$env:JAVA_HOME = 'C:\path\to\jdk8'
.\gradlew.bat --no-daemon clean build
```

Linux/macOS 可在设置 `JAVA_HOME` 后执行 `./gradlew --no-daemon clean build`。发行文件为 **`build/libs/cogworkbridge-forge-0.1.0-alpha.jar`**。`build` 执行单元测试，并检查重混淆后 JAR 的 Java 8 字节码、Forge 元数据和打包边界。Ponder、CraftTweaker 与其他运行依赖不嵌入桥接器 JAR。

- 只构建本体、不含教程适配器：`./gradlew --no-daemon clean build -PforgePonder=false`（Windows 使用 `gradlew.bat`）。
- 需要使用另一份兼容的 Ponder 编译输入时，传 `-PforgePonderApi=<路径>`，可用 `-PforgePonderApiSha256=<摘要>` 固定摘要。默认使用仓库内已固定摘要的 JAR。参见 [`libs/` 的依赖说明与许可证](libs/README.md)。
- 依赖下载完成后，可以加 `--offline` 使用已有缓存。

### 如何复测

用两个干净实例分别启动标准 Forge 客户端和独立服务端，先把原版 Create 直接放到 `mods/`，检查启动、方块材质和机械配方；再移除 Create，确认两端都有安装提示。客户端可再从正面、掠射角和下方观察仓储链接站、显示链接器和数码管，检查强力胶边框是否可见、是否仍被实墙遮挡。已有实测不代表所有方块、资源包或着色器都经过逐项验证。

## English

The **Forge** branch targets **Minecraft 1.12.2, Forge 14.23.5.2864, and 64-bit Java 8** on the client and dedicated server, without Cleanroom. Cogwork Bridge brings Create-style power, processing, logistics, fluids, and contraptions to 1.12.2. It is an alpha, not a feature-complete port of Create. The [Cleanroom edition](https://github.com/NNYYOONNIIOO/Cogwork-Bridge/tree/Cleanroom) is separate; do not install both editions together.

### Install

On **both sides**, put `cogworkbridge-forge-0.1.0-alpha.jar`, **Farmer's Future Delight** (tested with **1.7.1**, declared minimum **1.6.0**), and **one unmodified original Create JAR for Minecraft 1.21.1** directly in `mods/`. The tested archive is `create-1.21.1-6.0.10.jar`. Create is read for assets and recipes only; it is not fetched, modified, bundled, or executed. No `.meta`, extra JVM flag, or separate folder is needed for a supported original archive. Do not use an arbitrary repacked JAR. If you prefer separate storage, `cogworkbridge-resources/` next to `mods/` is optional. For missing inputs, look for `CogworkBridgeCore` in `logs/latest.log` or the server console. Worlds using the old `create_retro` mod ID are not migrated automatically.

- **Tutorials:** The normal build includes the adapter. Install [Forge Ponder `0.3.7-beta-forge.1`](libs/ponder_legacy-0.3.7-beta-forge.1.jar) and **MixinBooter 10.7** on the client only. Do not use Ponder Legacy `1.7.1` for Cleanroom or the older `1.3.0-alpha.1`. Cleanroom-dependent subprocess recording is unavailable in the Forge Ponder build.
- **Other optional mods:** JEI **4.24.0.1040** for recipe browsing, Just Enough Characters **1.12.0-3.7.4** for pinyin search in the Cogwork creative tab, and [CraftTweaker **4.1.20.699**](libs/CraftTweaker2-1.12-4.1.20.699.jar) for scripting. JEI and Just Enough Characters are client mods for these integrations; use matching CraftTweaker scripts on both sides in multiplayer.

### Build

[GitHub Actions](https://github.com/NNYYOONNIIOO/Cogwork-Bridge/actions/workflows/forge-build.yml) builds pushes and pull requests targeting `Forge` and also supports manual runs. Download `cogworkbridge-forge-*` from **Artifacts** on a successful run and extract the installable JAR and `SHA256SUMS.txt`. Artifacts are retained for 30 days.

Set `JAVA_HOME` to a **JDK 8**. Run `gradlew.bat --no-daemon clean build` on Windows, or `./gradlew --no-daemon clean build` on Linux/macOS. The reobfuscated mod is written to `build/libs/cogworkbridge-forge-0.1.0-alpha.jar`. The wrapper and remote build dependencies need network access on the first build. The pinned binaries in [`libs/`](libs/README.md) are compile-only; they are not bundled or installed automatically. No original Create archive is needed to build. Use `-PforgePonder=false` to omit the adapter or `-PforgePonderApi=<path>` to test a compatible local Ponder build.

For a smoke test, start a stock Forge client and dedicated server with Create in `mods/`, then repeat without it and check the installation prompt. With the optional client mods installed, open the mechanical press tutorial to check playback.

## Credits and licenses · 致谢与许可

- **Cogwork Bridge:** [MIT](LICENSE). Thanks to [The Creators of Create](https://github.com/Creators-of-Create/Create), [Create Legacy](https://github.com/Siepert123/create-legacy), and the [Ponder Legacy contributors](https://github.com/MCMGGF/ponder-for-1.12.2) for their work and references.
- The contraption implementation includes adapted [MovingWorld](https://github.com/darkevilmac/MovingWorld) code under [Apache-2.0](src/main/resources/META-INF/licenses/MovingWorld-LICENSE.txt).
- [Create's license](src/main/resources/META-INF/licenses/Create-1.21.1-LICENSE.md) covers upstream code and reserves rights to upstream assets. See [third-party notices for the bridge](src/main/resources/META-INF/licenses/THIRD-PARTY-NOTICES.txt) and [notices for the separate dependencies](libs/README.md).
