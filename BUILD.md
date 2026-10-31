# 怎么重建这个 mod

**这不是 gradle 工程**，是一套 Python 补丁流水线：拿一个已发布的 jar 当基准，
用 `javac` 编译 `src/main/java` 里的补丁类，再把它们替换进基准 jar。

2026-10-31 恢复记录：原来的基准 jar `0.1.3.4-local` 已丢失、工程无法重建。
本次把基准重锚到部署中的 `0.1.6.4-local`，并验证了整条流水线（见 §5）。

## 1. 目录里各是什么

| 文件 | 作用 |
|---|---|
| `build_patch.py` | 构建：编译 `TARGET_SOURCES` → 替换进 base jar → 输出 |
| `verify_patch.py` | 校验产物：必需条目、mod id、版本、mixin 列表、已移除的类不得出现 |
| `test_cache.py` | 回归测试：整数气候边界、源码契约、SearchTree 平局模型、并发缓存 |
| `deploy_patch.py` | 部署到客户端 mods |
| `src/main/java/...` | 补丁源码（Java 21，用 intermediary 名字引用原版） |
| `src/main/resources/` | `fabric.mod.json` + mixins 配置，构建时覆盖进产物 |
| `base/*.jar` | **重建基准，必须入库**（`.gitignore` 里已 `!base/*.jar`） |

## 2. 构建（唯一正确姿势）

```powershell
cd D:\云游四海-Mod源码\plaincraft-lithostitched-biome-optimizer

# ① 生成 classpath：从实例版本 JSON 抽全部库 jar（datafixerupper 等不在 client jar 里）
$L = 'D:\minecraft\Plain Craft Launcher 2\.minecraft\libraries'
$game = 'D:\minecraft\Plain Craft Launcher 2\.minecraft\versions\【云游四海】WAYFARING'
$meta = Get-Content "$game\【云游四海】WAYFARING.json" -Raw -Encoding utf8 | ConvertFrom-Json
$libs = @()
foreach($lib in $meta.libraries){
  $rel = $lib.downloads.artifact.path
  if($rel){ $f = Join-Path $L ($rel -replace '/','\'); if(Test-Path $f){ $libs += $f } }
}

# ② 五个固定输入
$mc    = "$game\.fabric\remappedJars\minecraft-1.21.1-0.19.3\client-intermediary.jar"
$mixin = "$env:USERPROFILE\.gradle\caches\modules-2\files-2.1\org.spongepowered\mixin\0.8.5\9d1c0c3a304ae6697ecd477218fa61b850bf57fc\mixin-0.8.5.jar"
$litho = 'D:\minecraft\Plain Craft Launcher 2\.minecraft\versions\【云游四海】WAYFARING\mods\lithostitched-1.8.0+beta6-fabric-21.1.jar'
$terra = 'D:\minecraft\Plain Craft Launcher 2\.minecraft\versions\【云游四海】WAYFARING\mods\TerraBlender-fabric-1.21.1-4.1.0.8.jar'
$fl    = 'D:\minecraft\Plain Craft Launcher 2\.minecraft\libraries\net\fabricmc\fabric-loader\0.19.3\fabric-loader-0.19.3.jar'

# ③ 构建
$args = @('build_patch.py',
  '--base','base\plaincraft-lithostitched-biome-optimizer-0.1.6.4-local.jar',
  '--minecraft',$mc,'--mixin',$mixin,'--lithostitched',$litho,
  '--terrablender',$terra,'--fabric-loader',$fl,
  '--output','build\plaincraft-lithostitched-biome-optimizer-0.1.6.5-local.jar')
foreach($l in $libs){ $args += '--dependency'; $args += $l }
python @args
```

**关键点**

- `--javac` 默认 `C:\Program Files\Java\jdk-25.0.3\bin\javac.exe`（用 JDK 25 编 `--release 21`）
- `--dependency` 是 `action="append"`，**必须一个一个传**，不能空格分隔
- 源码用 **intermediary** 名字（`class_6910` / `method_38158`），所以 `--minecraft` 给的是
  `client-intermediary.jar`，不是 named jar
- `-implicit:none` + 空 `-sourcepath`：只有 `TARGET_SOURCES` 里的文件会被编译；
  它们引用的其它类（`DiagnosticLog`、`SanctuaryCompatibility` 等）必须**从 base jar 里解析**

## 3. 改版本号的两处（必须同时改）

```
build_patch.py            VERSION
src/main/resources/fabric.mod.json   "version"
```

`build_jar()` 会校验两者一致，不一致直接 `RuntimeError`。
`verify_patch.py` 的期望版本从 `build_patch.py` 导入（`from build_patch import VERSION`），不用改。

## 4. 换基准（`--base` 指向别的版本时）

`build_patch.py` 头部的这两个常量必须同步：

```python
BASE_VERSION = "0.1.6.4-local"   # 必须等于 base jar 里 fabric.mod.json 的 version
BASE_SHA256  = "9C17FB4F..."     # 必须等于 base jar 的 SHA-256（大写）
```

## 5. 验证（三步，缺一不可）

```powershell
python verify_patch.py build\plaincraft-lithostitched-biome-optimizer-0.1.6.5-local.jar
python test_cache.py
```

通过标准：

- `verify_patch.py` → 打印 `entries=…` 与 `SHA-256=…`，退出码 0
- `test_cache.py` → 五行全出且退出码 0：
  ```
  minecraftSearchTreeTie=history-second/deterministic-first, randomParity=500000
  threads=32, operations=6400000
  integerClimateBounds=8650752 exact comparisons
  fourthRoundSourceChecks=passed
  searchTreeTieModel=history-dependent/canonical-root-first
  ```

**最强的正确性证据**：把新产物和旧产物解压后**逐 class 比 SHA-256**。
2026-10-31 那次恢复得到 **30/30 完全一致**，说明 `src` 与部署件严格对应。

## 6. 踩过的坑

| 现象 | 原因 | 解决 |
|---|---|---|
| `错误: 程序包 com.mojang.datafixers.util 不存在` | DataFixerUpper 不在 client jar 里，是独立库 | 把实例版本 JSON 里的全部 library 都加进 `--dependency` |
| `RuntimeError: Base JAR SHA-256 mismatch` | 换了 base 但没改 `BASE_SHA256` | 同步改两个常量（§4） |
| `RuntimeError: Unexpected base JAR id/version` | base 的 `fabric.mod.json` 版本 ≠ `BASE_VERSION` | 同步改 `BASE_VERSION` |
| `RuntimeError: Unexpected replacement classes` | 编译出的 class 集合 ≠ `EXPECTED_CLASSES` | 检查 `TARGET_SOURCES` 是否漏文件，或内部类增删了 |
| `test_cache.py` 报 `versions\1.6-RC1\1.6-RC1.json` 不存在 | 测试里硬编码了一个已删除的实例目录 | 2026-10-31 已改成按「remappedJars 里真有 `client-intermediary.jar` 的实例」自动定位 |
| 控制台中文乱码 | javac 按 GBK 输出、PowerShell 按 UTF-8 读 | 设 `$env:PYTHONIOENCODING='utf-8'` 并把输出重定向到文件再读 |
