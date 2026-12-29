# 构建与验证指南

**本项目不是标准 Gradle 工程**，而是一套 Python 补丁流水线：以 `base/` 下已校验的基准 JAR 作为底包，使用 `javac` 仅编译 `TARGET_SOURCES` 中的源码类，再将新 `.class` 与 `src/main/resources/` 替换写回输出 JAR。

> 历史恢复记录（2026-10-31）：原 `0.1.3.4-local` 基准 JAR 丢失后，已将重建基准重锚到 `0.1.6.4-local` 并完成全链路逐 class 哈希核对（30/30 类字节码完全一致）。

---

## 1. 目录职责

| 文件 / 目录 | 作用 |
|---|---|
| `build_patch.py` | 核心构建脚本：校验基准 SHA-256 → 编译 `TARGET_SOURCES` → 替换写入输出 JAR |
| `verify_patch.py` | 产物校验：检查必需条目、mod id、版本号、mixin 列表、字节码标记及已移除类清理 |
| `test_cache.py` | 回归测试：整数气候边界、源码契约、巨构列缓存、SearchTree 平局模型与实类对照、32 线程并发缓存压测 |
| `deploy_patch.py` | 通用部署与 `.bak` 备份脚本（通过 `--source` / `--target` 传参） |
| `src/main/java/...` | 补丁源码（Java 21 目标，使用 Intermediary 混淆名引用原版类/方法） |
| `src/main/resources/` | `fabric.mod.json` 与 Mixin 配置，构建时覆盖写入输出 JAR |
| `base/*.jar` | **重建基准（必须入库）**，`.gitignore` 通过 `!base/*.jar` 保留 |

---

## 2. 构建步骤

```powershell
cd <repo-root>
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21'

# 1. 从客户端版本 JSON 收集全部运行库 JAR（DataFixerUpper 等不在 client jar 内）
$libsRoot = '<minecraft-dir>/libraries'
$instanceDir = '<minecraft-dir>/versions/<instance-name>'
$meta = Get-Content "$instanceDir/<instance-name>.json" -Raw -Encoding utf8 | ConvertFrom-Json
$libs = @()
foreach ($lib in $meta.libraries) {
  $rel = $lib.downloads.artifact.path
  if ($rel) {
    $f = Join-Path $libsRoot ($rel -replace '/', '\')
    if (Test-Path $f) { $libs += $f }
  }
}

# 2. 五个核心构建依赖
$mc    = "$instanceDir/.fabric/remappedJars/minecraft-1.21.1-0.20.1/client-intermediary.jar"
$mixin = "$libsRoot/net/fabricmc/sponge-mixin/0.17.5+mixin.0.8.7/sponge-mixin-0.17.5+mixin.0.8.7.jar"
$litho = "$instanceDir/mods/lithostitched-1.8.1-fabric-21.1.jar"
$terra = "$instanceDir/mods/TerraBlender-fabric-1.21.1-4.1.0.8.jar"
$fl    = "$libsRoot/net/fabricmc/fabric-loader/0.20.1/fabric-loader-0.20.1.jar"

# 3. 使用与回归测试相同的 JDK 构建
$patchArgs = @(
  'build_patch.py',
  '--javac', "$env:JAVA_HOME/bin/javac.exe",
  '--base', 'base/plaincraft-lithostitched-biome-optimizer-0.1.6.4-local.jar',
  '--minecraft', $mc,
  '--mixin', $mixin,
  '--lithostitched', $litho,
  '--terrablender', $terra,
  '--fabric-loader', $fl,
  '--output', 'build/plaincraft-lithostitched-biome-optimizer-0.1.6.5-local.jar'
)
foreach ($l in $libs) { $patchArgs += @('--dependency', $l) }
python @patchArgs
```

**构建关键点**：
- `build_patch.py` 默认使用 `--release 21` 编译（`--javac` 参数可覆盖默认路径）。
- `--dependency` 为 `action="append"`，**必须逐个传入**，不可拼接为空格分隔字符串。
- 源码直接引用 Intermediary 符号（如 `class_6910` / `method_38158`），因此 `--minecraft` 必须传入 `client-intermediary.jar`，而非 Mojmap/Yarn named JAR。
- 编译时启用 `-implicit:none` 与空 `-sourcepath`：仅编译 `TARGET_SOURCES` 列出的文件，其余类（如 `DiagnosticLog`、`SanctuaryCompatibility`）从 `base/*.jar` 中解析。

---

## 3. 版本号与基准切换

1. **同步修改版本号**（两处必须一致，否则 `build_jar()` 直接抛出 `RuntimeError`）：
   - `build_patch.py` 中的 `VERSION`
   - `src/main/resources/fabric.mod.json` 中的 `"version"`
   - `verify_patch.py` 自动从 `build_patch` 导入 `VERSION`，无需手动修改。
2. **切换 `--base` 基准 JAR** 时，需同步更新 `build_patch.py` 中的 `BASE_VERSION` 与 `BASE_SHA256`（大写十六进制）。

---

## 4. 验证步骤

```powershell
python verify_patch.py build/plaincraft-lithostitched-biome-optimizer-0.1.6.5-local.jar
python test_cache.py
```

通过标准：
- `verify_patch.py` 输出 `entries=...` 与 `SHA-256=...`，退出码 `0`。
- `test_cache.py` 优先从 `JAVA_HOME` 读取 JDK，未设置时使用 `PATH`。退出码 `0`，且完整输出以下 6 项校验结果：
  ```text
  minecraftSearchTreeTie=history-second/deterministic-first, randomParity=500000
  threads=32, operations=6400000
  integerClimateBounds=8650752 exact comparisons
  fourthRoundSourceChecks=passed
  sanctuaryColumns=1024, requests=4096, resolverCalls=1024
  searchTreeTieModel=history-dependent/canonical-root-first
  ```

### 2026-12-29 巨构群系列缓存复测

`BiomeCompatibility` 用群系坐标和 45 列行距选择线程内的 2,048 个缓存槽。同一采样器连续 45×45 个群系列各占一槽，命中还需核对采样器和完整方块坐标。更大范围、不同采样器或同一群系列中的不同方块仍可能相互替换。布局变化后重新解析。

新增回归以城市接口替身执行实际列缓存代码。32×32 列重复查询四层，4,096 次请求只调用 1,024 次解析，负坐标边界、切换采样器和布局失效通过。另一次圣名之城边缘离线回放覆盖 1,024 个区块，解析次数从 19,882 降到 16,384，逐次返回的群系一致。以上计数衡量离线查询工作量，整合包运行耗时及 GPU 表现待实测。

JDK 21 离线执行 `build_patch.py`、`verify_patch.py` 与 `test_cache.py`，6 项回归通过。两份 Fabric Loader 0.19.3、0.20.1 的 intermediary 运行库各通过 500,000 次 SearchTree 对照。校验固定基准后重编 22 个类，其余 8 个类逐字节匹配基准。构件 `build/plaincraft-lithostitched-biome-optimizer-0.1.6.5-local.jar` 共 40 个条目、56,083 字节，SHA-256 为 `25422D38B9563E5D87AF9094BCBE1579C6473399C35BF7027BC5323833E92590`。日志见 `build/verification-biome-columns-20261229.log`。

---

## 5. 常见问题排查

| 现象 | 原因 | 解决方法 |
|---|---|---|
| `程序包 com.mojang.datafixers.util 不存在` | DataFixerUpper 不在 Minecraft client jar 内 | 将版本 JSON 中的全部 `libraries` 逐一通过 `--dependency` 传入 |
| `RuntimeError: Base JAR SHA-256 mismatch` | 更换了基准 JAR 但未更新 `BASE_SHA256` | 同步更新 `build_patch.py` 中的 `BASE_SHA256` 与 `BASE_VERSION` |
| `RuntimeError: Unexpected replacement classes` | 编译产出的 `.class` 集合与 `EXPECTED_CLASSES` 不一致 | 检查 `TARGET_SOURCES` 与内部类变更，同步更新 `EXPECTED_CLASSES` |
| `verify_minecraft_search_tree_tie` 找不到实例目录 | `test_cache.py` 未找到含 `.fabric/remappedJars/minecraft-1.21.1-*/client-intermediary.jar` 的目录 | 确保本地客户端目录已由 Fabric Loader 生成 `client-intermediary.jar` |
| 控制台中文乱码 | `javac` 与 PowerShell 编码页不一致 | 设置 `$env:PYTHONIOENCODING='utf-8'` |
