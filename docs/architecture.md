# 架构与校验设计说明

本文档补充说明 `plaincraft-lithostitched-biome-optimizer` 的核心模块分工与运行时校验策略。

## 1. 模块组成

| 类名 | 职责 |
|---|---|
| `PlainCraftBiomeOptimizer` | Fabric `ModInitializer` 入口，启动时触发 `MixinSelfAudit.run()` 自检 |
| `InjectorBiomeSourceMixin` | 注入 Lithostitched `InjectorBiomeSource`，编译规则并实现 `OpenCLBiomeResolver` |
| `MultiNoiseSamplerMixin` / `BiomePointBridge` | 拦截 `MultiNoiseSampler` 采样调用，在嵌套调用链上复用同一 quart 坐标的气候点 |
| `CompiledSource` / `CompiledParameters` | 将 `ForcePlacement`、`DispatchAlternateLayout`、`ReplacePartially`、`ReplaceFully` 预编译为紧凑数组，按评估成本排序，并将气候边界转为整数单元范围 |
| `MultiNoiseBaseResolver` | 直接解析基础 `MultiNoise` 参数；支持普通位置解析与无历史确定性规范解析（`resolveCanonical`） |
| `PlainCraftDeterministicSearchTree` | 通过启动期缓存的 `MethodHandle` 读取 `SearchTree` 私有根节点与叶子值，传入 `null` 历史进行根节点确定性遍历 |
| `BiomeCompatibility` / `SanctuaryCompatibility` | 按 `(sampler, blockX, blockZ)` 维护 2048 槽 `ThreadLocal<ColumnCache>`，缓存黄金树和圣名之城的覆盖判定 |
| `BiomeResultCache` | 基于 `ThreadLocal` 与全局 `epoch` 的 CPU 采样结果缓存（OpenCL 路径刻意绕过，避免高频写缓存） |
| `BiomeOptimizerTelemetry` | 线程局部统计与按位掩码触发的抽样一致率校验 |

区块生成时，`Climate.Sampler` 的密度函数可能引用整个 `NoiseChunk`。列缓存和三维结果缓存都通过 `SamplerKeys` 弱引用采样器，连续查询同一采样器时共用一个键。查询按对象身份和完整坐标匹配，世界或布局变化仍按 `epoch` 失效。`test_cache.py` 同时检查已结束的区块可回收、存活采样器仍能命中。

## 2. 抽样一致率与降级阈值

`BiomeOptimizerTelemetry` 使用位掩码按固定间隔触发一致性核对（同时所有路径在首次调用时各执行一次强制校验）：

| 校验项 | 抽样周期 | 异常处置 |
|---|---|---|
| OpenCL 最终群系 (`OPENCL_PARITY_MASK = 8191`) | 每 8192 次调用 | 单次不一致仅对当前坐标精确回退 CPU 参考值；**连续 4 次**不一致熔断该源的 OpenCL 桥 |
| OpenCL 基础群系 ID (`OPENCL_BASE_PARITY_MASK = 16383`) | 每 16384 次调用 | 校验失败或抛出异常时立即关闭该源的 OpenCL Base ID 加速 |
| CPU 结果缓存 (`CACHE_PARITY_MASK = 32767`) | 每 32768 次命中 | 不一致时关闭该源的 `plaincraft$resultCacheEnabled` |
| 直接基础解析 (`BASE_PARITY_MASK = 131071`) | 每 131072 次调用 | 不一致或抛出异常时回退到原版委托解析 |
