# PlainCraft Lithostitched Biome Optimizer 0.1.6.4

## 第四轮：OpenCL 最终群系解析

- 圣域群系判定按 sampler 与二维列坐标使用线程局部直接映射缓存，将同一列不同高度的重复判定合并。
- 气候参数范围由每次 `long / 10000.0` 浮点比较改为预编译的等价整数边界比较。
- Partial/Full 规则数组增加线程局部最近群系快取；无对应规则的类型直接返回共享空数组。
- 新增圣域列缓存和规则数组缓存命中率日志。
- 保持 OpenCL Base Biome、Lithostitched 注入、黄金树圣域和 parity 验证结果不变。

本版统一混合快路径和校验路径的 TerraBlender 树遍历：直接从根节点进行确定性搜索，不读取或改写原版 `ThreadLocal` 历史叶子。边界平局不再因工作线程历史不同而产生假阳性差异。

`0.1.6.3` 移除字段描述符不兼容的 SearchTree Mixin Accessor，改用启动时缓存的 `MethodHandle` 读取私有根节点和结果值；热路径不再执行反射查找，也不会阻止世界注册表加载。

独立 Fabric 补丁，不覆盖 Lithostitched、TerraBlender 或 C2ME 原始 JAR。

## OpenCL 气候桥接

- 接收 C2ME OpenCL 计算出的温度、湿度、大陆性、侵蚀、深度与怪异度六维气候值。
- TerraBlender 区域树选择、Lithostitched 注入规则和黄金树圣域覆盖仍在 CPU 端执行。
- 基础群系树使用无历史根节点遍历，并完整保留 `DEFERRED_PLACEHOLDER` 默认树回退。
- OpenCL 路径不使用坐标结果缓存，避免为一次性区块回写制造数千万次缓存写入。
- 首次调用及每 8192 次调用抽样比较最终群系；单次差异只对当前坐标精确回退，连续 4 次差异才关闭当前群系源的 OpenCL 桥。

## 安全指标

测试日志应满足：

- `openCLParity` mismatch 为 `0`
- `openCLDisabled=0`
- `OpenCL local parity fallback` 不应连续出现
- `openCLFaults=0`
- `baseParity` mismatch 为 `0`
- `cacheParity` mismatch 为 `0`
- `bridgeExitFaults=0`

## 本地验证

- `python test_cache.py`
- `python verify_patch.py <jar>`
- Java 21 编译目标，使用 JDK 25 构建
