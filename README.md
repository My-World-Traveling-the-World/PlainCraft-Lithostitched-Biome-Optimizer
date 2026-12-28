<div align="center">

# PlainCraft Lithostitched Biome Optimizer

**面向 Minecraft 1.21.1 的 Lithostitched 群系注入索引优化、TerraBlender 确定性树搜索与 C2ME OpenCL 气候桥接补丁**

![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1-5D8731?style=flat-square)
![Loader](https://img.shields.io/badge/Loader-Fabric-DBD0B4?style=flat-square)
![Java](https://img.shields.io/badge/Java-21+-ED8B00?style=flat-square)
![Type](https://img.shields.io/badge/Type-Mixin%20%2B%20Python%20Patcher-4A6FA5?style=flat-square)
![License](https://img.shields.io/badge/License-未声明-7A7A7A?style=flat-square)
[![GitHub Stars](https://img.shields.io/github/stars/My-World-Traveling-the-World/PlainCraft-Lithostitched-Biome-Optimizer?style=flat-square)](https://github.com/My-World-Traveling-the-World/PlainCraft-Lithostitched-Biome-Optimizer/stargazers)
[![GitHub Issues](https://img.shields.io/github/issues/My-World-Traveling-the-World/PlainCraft-Lithostitched-Biome-Optimizer?style=flat-square)](https://github.com/My-World-Traveling-the-World/PlainCraft-Lithostitched-Biome-Optimizer/issues)

</div>

---

## 简介

`plaincraft-lithostitched-biome-optimizer` 是一个独立运行的 Fabric 优化补丁（不修改或覆盖 Lithostitched、TerraBlender 或 C2ME 的原始 JAR），用于消除高并发区块生成场景下 `InjectorBiomeSource` 与 `MultiNoise` 群系采样路径中的重复计算、反射开销与线程历史平局假差异。

当前源码版本为 `0.1.6.5-local`（以 `base/plaincraft-lithostitched-biome-optimizer-0.1.6.4-local.jar` 作为增量重建基准）。

CPU 和 OpenCL 的基础群系查询均支持黄金树圣域、圣名之城单独或同时安装。两座巨构各自按当前世界的采样器提供群系。加载和卸载时通过 `plaincraft-lithostitched-biome-optimizer:invalidate_layout_v1` 清空列缓存和三维缓存，写回前检查查询开始时的布局代次与数据源代次，防止旧请求覆盖新世界的结果。离线验证包含四种安装组合与切换场景，实际 GPU 驱动及模组联装结果需在游戏日志中核对。

---

## 解决的问题与优化机制

| 优化维度 | 上游瓶颈 / 问题 | 本补丁实现 |
|---|---|---|
| **Lithostitched 规则索引与求值** | 每次采样遍历未分组规则；参数校验反复执行 `long / 10000.0` 浮点除法与昂贵密度函数 | `CompiledSource` 按 `Force` / `Alternate` / `Partial` / `Full` 预编译并按目标群系建索引；`CompiledParameters` 将气候范围预编译为等价整数单元边界，按求值代价由低到高短路 |
| **规则数组与圣域列缓存** | 同一坐标列不同高度反复调用圣域兼容逻辑或重复查规则表 | `BiomeCompatibility` 对圣域判定按 `sampler + (blockX, blockZ)` 维护 `ThreadLocal<ColumnCache>`（2048 槽直接映射）；`CompiledSource` 维护 `ThreadLocal<RuleCache>` |
| **TerraBlender 确定性树遍历** | 原版 `SearchTree` 依赖线程局部历史叶子作为初始最优解，导致多线程下平局结果随线程历史漂移，引发 GPU/CPU parity 假阳性；早期 Mixin Accessor 存在字段描述符兼容性问题 | `PlainCraftDeterministicSearchTree` 在启动时缓存 `MethodHandle`（`field_34487` / `field_34489`），从根节点传入 `null` 历史进行无状态确定性搜索，并完整保留 `Region.DEFERRED_PLACEHOLDER` 回退 |
| **C2ME OpenCL 气候与基础群系桥接** | GPU 已算出的六维气候点或基础群系 ID 未在 Lithostitched 注入阶段复用，引发大量 CPU 冗余求值 | `InjectorBiomeSourceMixin` 实现 `OpenCLBiomeResolver` 接口，接收 C2ME OpenCL 传入的气候点或打包基础群系 ID，跳过冗余坐标缓存写入并做抽样一致性校验 |
| **采样点桥接与结果缓存** | 嵌套调用重复采样相同 quart 坐标的气候点；CPU 路径重复查询相同坐标 | `MultiNoiseSamplerMixin` + `BiomePointBridge` 复用当前采样点；CPU 路径通过 `BiomeResultCache`（带世代 `epoch` 失效）缓存最终群系 |

```mermaid
flowchart LR
    A["OpenCL / CPU 群系采样请求"] --> B{"是否携带 OpenCL 气候点?"}
    B -- "是" --> C["OpenCLBiomeResolver 桥接 (跳过 ResultCache 写入)"]
    B -- "否" --> D["查询 ThreadLocal BiomeResultCache"]
    D -- "命中且未抽样" --> R["返回缓存群系"]
    D -- "未命中或抽样校验" --> E["BiomeCompatibility 圣域列缓存 / MultiNoiseBaseResolver"]
    C --> E
    E --> F["CompiledSource 规则匹配 (整数气候边界 + 规则缓存)"]
    F --> G{"OpenCL Parity 抽样校验"}
    G -- "一致" --> R
    G -- "单次差异" --> H["仅当前坐标精确回退 CPU 结果"]
    G -- "连续 4 次差异" --> I["熔断当前源 OpenCL 桥"]
```

---

## 运行环境与依赖

依据 [`src/main/resources/fabric.mod.json`](src/main/resources/fabric.mod.json)：

| 项目 | 要求 | 说明 |
|---|---|---|
| **Minecraft** | `1.21.1` | 源码使用 Intermediary 映射（如 `class_6910` / `method_38158`） |
| **Fabric Loader** | `>=0.16.0` | 必填 |
| **Java** | `21` 编译目标（构建脚本默认使用 JDK 25） | Mixin `compatibilityLevel` 为 `JAVA_21` |
| **Lithostitched** | `>=1.7.12` | 必填 |
| **TerraBlender** | `4.1.0.8` | 必填 |
| **建议搭配（Suggests）** | `c2me`、`c2me-opts-accel-opencl`、`plaincraft_erdtree_sanctuary >=0.4.1`、`ac_nailong_1` | 启用 OpenCL 气候及基础群系桥接，按安装情况接入黄金树圣域和圣名之城 |

> 本项目**不使用** JVM `-D` 系统属性或独立 `.properties` 配置文件；所有优化开关、抽样频率与熔断阈值均为内置策略。

---

## 构建与本地验证

本仓库**不是 Gradle 构建工程**，而是一套 **Python + `javac` 增量补丁流水线**：先以 `base/plaincraft-lithostitched-biome-optimizer-0.1.6.4-local.jar` 作为基准，仅编译 `build_patch.py` 中列出的 `TARGET_SOURCES`（使用 `-implicit:none`），再覆盖资源与目标 `.class` 生成新 JAR。

详细参数、依赖清单与排障说明见 [BUILD.md](BUILD.md)，核心流程如下：

```powershell
# 1. 增量构建补丁 JAR（需提供 MC intermediary JAR、Mixin、Lithostitched、TerraBlender、Fabric Loader 及全部运行库）
python build_patch.py `
  --base base/plaincraft-lithostitched-biome-optimizer-0.1.6.4-local.jar `
  --minecraft <client-intermediary.jar> `
  --mixin <mixin-0.8.5.jar> `
  --lithostitched <lithostitched.jar> `
  --terrablender <TerraBlender.jar> `
  --fabric-loader <fabric-loader.jar> `
  --output build/plaincraft-lithostitched-biome-optimizer-0.1.6.5-local.jar `
  --dependency <lib1.jar> ...

# 2. 校验产物条目、版本号与关键字节码标记
python verify_patch.py build/plaincraft-lithostitched-biome-optimizer-0.1.6.5-local.jar

# 3. 运行离线/本地单元测试（整数气候边界、源码契约、SearchTree 平局模型、32 线程并发缓存）
python test_cache.py
```

运行时安全指标要求（来自日志 Telemetry）：
- `openCLParity` mismatch 为 `0`，`openCLDisabled=0`，`openCLFaults=0`
- `baseParity` / `cacheParity` mismatch 为 `0`，`bridgeExitFaults=0`
- `OpenCL local parity fallback` 不应连续出现（连续 4 次将熔断该源的 OpenCL 桥）

---

## 文档与已知限制

- **构建指南**：[BUILD.md](BUILD.md)
- **架构与校验细节**：[docs/architecture.md](docs/architecture.md)
- **已知限制**：
  1. **基准 JAR 与源码版本差**：`fabric.mod.json` 与 `build_patch.py` 当前版本为 `0.1.6.5-local`，而 `base/` 内入库的重建基准为 `0.1.6.4-local`（`build_patch.py` 会强制校验其 SHA-256）；未列在 `TARGET_SOURCES` 中的类直接从基准 JAR 继承。
  2. **TerraBlender 版本强绑定**：`fabric.mod.json` 固定依赖 `terrablender: 4.1.0.8`，OpenCL 基础群系树打包索引上限为 `255` 棵树。
  3. **局部辅助脚本的环境假设**：`test_cache.py` 中的 `verify_minecraft_search_tree_tie` 与 `deploy_patch.py` / `verify_deployment.py` 面向本机运行环境，在全新环境中运行 `test_cache.py` 需确保本地存在已重映射的 `1.21.1` `client-intermediary.jar` 与相关库。

---

## 许可证

`未声明`（`src/main/resources/fabric.mod.json` 中未包含 `license` 字段，仓库内无 `LICENSE` 文件）。
---

## 🧩 云游四海生态

本项目属于 **[云游四海（PlainCraft）](https://github.com/My-World-Traveling-the-World)** Minecraft 1.21.1 Fabric 开源模组生态：

- 🌏 **[云游四海组织主页](https://github.com/My-World-Traveling-the-World)** — 全生态 44 个公开模组/组件索引与世界生成架构总览
- 🔌 **[PlainCraft-Worldgen-API](https://github.com/My-World-Traveling-the-World/PlainCraft-Worldgen-API)** — 公共世界生成与负载协同前置契约（`roadweaver_api`）
- 🌊 **[Streams-Reflowing](https://github.com/My-World-Traveling-the-World/Streams-Reflowing)** → 🏯 **[PlainCraft-Great-Wall](https://github.com/My-World-Traveling-the-World/PlainCraft-Great-Wall)** → 🛤️ **[Roadweaver-Remastered](https://github.com/My-World-Traveling-the-World/Roadweaver-Remastered)** — 主世界严格串行生成核心三部曲
