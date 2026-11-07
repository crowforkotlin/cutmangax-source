# 原生构建与 16 KB 页对齐

涉及 `lib_mangax/src/main/jni/`、`lib_mangax/CMakeLists.txt`、NDK 版本、OpenCC 简繁转换。

## 构建组成

`lib_mangax/CMakeLists.txt` 产生三个目标：

| 目标 | 类型 | 源 |
| --- | --- | --- |
| `OpenCC` | 静态库 | `src/main/jni/chinese_convert/OpenCC/{src,deps}` 下的固定文件清单（37 个 `.cpp`/`.cc`） |
| `ChineseConverter` | 共享库 | `src/main/jni/chinese_convert/ChineseConverter.cpp`，链接 `OpenCC`、`log`、`android` |
| `Signature` | 共享库 | `src/main/jni/signature/{ConfigSignature.cpp,config_signature_core.c,config_cipher.c,monocypher/*}` |

产物：`libChineseConverter.so`、`libSignature.so`。JNI 符号是
`Java_com_crow_mangax_tools_language_MangaXChineseConverter_nativeConvert`，
类名或包名变更会直接导致 `UnsatisfiedLinkError`。

词典在 `lib_mangax/src/main/assets/opencc_data/`，首次启动由
`Context.copyFolder("opencc_data")` 复制到 `filesDir/opencc_data`，
`MangaXChineseConverter.convert()` 传入 `<filesDir>/opencc_data/<type>.json`。
配置名见 `tools/language/MangaXConversionType.kt`（14 个）；资源目录为 22 个 `.ocd2`、14 个 `.json`
和一个 0 字节的 `zFinished2` 标记，合计约 1.3 MB。

## JNI 侧持有 converter 缓存

`ChineseConverter.cpp` 用 `std::mutex` + `unordered_map<path, unique_ptr<SimpleConverter>>`
按配置路径缓存 converter，首次调用加载、之后复用。

**不要改回“每次调用新建”。** OpenCC 1.4.x 加载 s2t 配置与词典约 45 ms，单次转换只有微秒级；
每调用新建等于把加载成本乘以调用次数。1.4.x 内部的词典缓存以 `weak_ptr` 索引，
converter 存活期间条目不会被回收，因此缓存 converter 同时复用了跨配置共享的词典。

实测（宿主 x64，200 次调用，`s2t`）：

| 用法 | 1.1.9 | 1.4.2 |
| --- | --- | --- |
| 每次新建 converter（旧 JNI 写法），`s2t` | 27 ms/次 | 47 ms/次 |
| converter 常驻（当前写法），单行转换 | 3.3 µs/次 | 1.4 µs/次 |

内存上限是全部词库的并集：`assets/opencc_data` 本身只有 1.3 MB，实际驻留按配置递增。

## 词典格式：`.ocd2` 走 marisa，不走 Darts

22 个 `.ocd2` 的文件头都是 `OPENCC_MARISA_0.2.5`，对应 `MarisaDict`：

- `Config.cpp` 的 `type == "ocd2"` 分支无条件编译，`MarisaDict::NewFromFile` 顺序读入 `marisa::fread`，不 `mmap`。
- `type == "ocd"`（Darts）分支在 `#ifdef ENABLE_DARTS` 内。当前资源里没有 `.ocd`，因此该宏未定义，
  `.ocd` 分支被编译掉。**1.4.2 已不再引用 `OPENCC_ENABLE_DARTS`**，`Common.hpp` 里没有它，
  `lib_mangax/CMakeLists.txt` 也不该再定义它。若将来要加载 `.ocd`，需要同时定义 `ENABLE_DARTS`。
- marisa 版本必须是 0.3.x：1.4.2 的 `deps/marisa-0.3.1` 读写 0.2.6 写出的 `.ocd2` 正常
  （两个方向都实测过，文件头仍是 `OPENCC_MARISA_0.2.5`）。

## OpenCC 源码准备

OpenCC 是 **git submodule**，声明在 `.gitmodules`，gitlink 固定在 tag **ver.1.4.2**
（commit `025f371dc76b598d77384fbdab90c937471844d8`）：

```bash
git submodule update --init --recursive
```

### 版本对照

| 版本 | 非测试 `.cpp` | C++ 标准 | `deps/` 目录 | `opencc_config.h` |
| --- | --- | --- | --- | --- |
| ver.1.1.9 | 21 | 14（11 也可） | `darts-clone-0.32`、`marisa-0.2.6` | 需要本仓库 shim |
| ver.1.2.0 | 21（与 1.1.9 完全相同） | 官方 17，**源码 11 可编** | 同 1.1.9 | 需要 shim |
| ver.1.3.0 | 22 | 17 | `marisa-0.3.1` | 需要 shim |
| ver.1.3.2 | 27 | 17 | 同 1.3.0 | 需要 shim |
| **ver.1.4.2（当前）** | **28** | **17（`std::string_view`）** | **`darts-clone-0.32h`、`marisa-0.3.1`** | **不需要**，改为签入的 `src/opencc_config_schema.inc` |

换版本需要同时改三处，缺一处就编不过或运行期解析失败：

1. `.gitmodules` 的 `branch` 与 gitlink。
2. `lib_mangax/CMakeLists.txt` 的源清单、`CMAKE_CXX_STANDARD`、`deps` 路径。
3. `lib_mangax/src/main/assets/opencc_data/` 的 `.ocd2` 与 `.json`。

### config 结构是单向的

1.4.x 的 config 去掉了 `segmentation` 段、新增 `normalization` 与 `match_policy`。
用 1.1.9 解析 1.4.2 的 `s2t.json` 会直接抛 `Invalid format: Required property not found: segmentation`。
反过来 1.4.2 解析 1.1.9 的 config 能跑（`segmentation` 与 `normalization` 都是可选的，
`match_policy` 缺省为 `short_circuit`），但会向 stderr 打 schema 警告：

```
warning: config does not conform to schema: document path "/conversion_chain/0/dict", ...
```

Android 上 stderr 进 logcat。仓库现在用的 14 个 config 全部来自 1.4.2，实测 0 条警告。

### 1.4.x 的唯一编译前提

不需要改 OpenCC 源码。`Common.hpp` 不再 include `opencc_config.h`，也没有 `OPENCC_ENABLE_DARTS`
引用；`opencc_config_schema.inc` 是上游签入文件。`PluginSegmentation.cpp` 用 `dlopen`，
Android 由 libc 提供，不加 `-ldl` 也能链接（实测）。

## 引擎版本与词典版本要分开看

**引擎升级对输出零影响**：用仓库原有的 16 个 `.ocd2` 与 14 个 config，1.2.0 / 1.3.2 / 1.4.2
的 14 组输出与 1.1.9 逐字节一致。所有可见变化来自词典：

| 用例 | 1.1.9 词典 | 1.4.2 词典 |
| --- | --- | --- |
| `互联网络`（s2twp） | 網際網路**絡** | 網際網路 |
| `快闪存储器`（s2twp） | 快**快**閃記憶體**儲器** | 快閃記憶體 |
| `内存条`（s2twp） | 記憶體**條** | 記憶體模組 |
| `什么`（tw2s） | 什**幺** | 什么 |
| `复盘`（s2t） | 覆盤 | 復盤 |
| `征南` / `咸淳` / `谷神`（s2t） | 徵南 / 鹹淳 / 穀神 | 征南 / 咸淳 / 谷神 |

1329 行中文语料上换词典后的改动行数：`jp2t` 159、`t2jp` 115、`s2twp` 44、`tw2sp` 27、
`tw2t` 25、`tw2s` 9、`hk2t` 8、`s2t`/`s2tw`/`s2hk` 各 2，其余 0。

新增词典 8 个：`CJK_Compatibility_Ideographs`、`HKPhrases`、`HKPhrasesRev`、`HKVariantsPhrases`、
`JPShinjitaiCharactersRev`、`STPhrases_GeneratedFromRegionalPhrases`、`TSCharactersExt`、
`TWVariantsPhrases`；1.4.2 已不引用 `JPVariants`、`JPVariantsRev`（已从 assets 删除）。

### 重新生成词典

```bash
cd lib_mangax/src/main/jni/chinese_convert/OpenCC
cmake -S . -B /tmp/b142 -DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=OFF \
      -DENABLE_GTEST=OFF -DENABLE_BENCHMARK=OFF
cmake --build /tmp/b142 --target Dictionaries -j"$(nproc)"
# 产物：/tmp/b142/data/*.ocd2（22 个），config 在 OpenCC/data/config/
```

**不要**手工把 `.txt` 转 `.ocd2`：`TSCharactersExt`、`TWVariantsRev`、`HKVariantsRev`、
`JPShinjitaiCharactersRev`、`STPhrases_GeneratedFromRegionalPhrases` 五个是生成文件，
依赖 `data/scripts/*.py` 与彼此的输出。

### 与页大小无关的部分

OpenCC 与 marisa 源码中没有 `PAGE_SIZE`、`getpagesize()` 或 4 KB 常量：

- `DartsDict::NewFromFile` 用 `malloc` + `fread`，`Darts::DoubleArray::set_array` 只追加一个 int32。
- `MarisaDict::NewFromFile` 用 `marisa::fread(FILE*)`，走 `grimoire::Reader` 顺序读，不 `mmap`。
- `Mapper::open_` 的 `mmap(NULL, size_, PROT_READ, MAP_SHARED, fd_, 0)` 偏移为 0，恒页对齐；该路径只在
  `Trie::mmap(filename)` 时用到，本仓库不调用。

**结论：16 KB 不需要改 OpenCC 源码，问题只在链接参数和第三方预编译库。**

## 16 KB 页对齐

### 判定标准

两条独立要求，缺一不可（64 位 ABI）：

1. 每个 `LOAD` 段的 `Align ≥ 2**14`。
2. `GNU_RELRO` 的舍入不得覆盖可写数据：`(VirtAddr + MemSiz) % 0x4000 == 0`，
   或 `GNU_RELRO` 占满其所在 `LOAD` 段的尾部
   （`LOAD.VirtAddr + LOAD.MemSiz == RELRO.VirtAddr + RELRO.MemSiz`）。

APK 侧还有 zip 对齐：`zipalign -c -P 16 4 app.apk` 输出 `Verification successful`。

### 本仓库实测

NDK r30（`30.0.16248370`）+ 仓库文件清单，`:app:assembleOnlineDebug` 后从 APK 解出的实测结果：

| 库 | `LOAD` Align | RELRO | 结论 |
| --- | --- | --- | --- |
| `libChineseConverter.so` | `0x4000` | 占满 `LOAD` 尾部 | 合规 |
| `libSignature.so` | `0x4000` | 末尾 `0x4000` 对齐 | 合规 |
| `libmmkv.so`（`com.tencent:mmkv:1.3.17`） | `0x4000` | RELRO 覆盖到可写 `LOAD` 尾部 | 合规 |
| `libdatastore_shared_counter.so`（datastore 1.2.1） | `0x4000` | RELRO 结束 `0x96c0` 与可写 `LOAD` 结束一致 | 合规 |
| `libandroidx.graphics.path.so`（随 `ui-graphics` 1.7.2 引入） | `0x4000` | RELRO 覆盖到可写 `LOAD` 尾部 | 合规 |

`libmmkv.so` 曾是唯一需要处理的预编译库，已通过升级到 1.3.17 解决（下表为升级前后对比）：

| mmkv 版本 | arm64 `LOAD` Align |
| --- | --- |
| 1.3.9、1.3.11 | `0x1000` |
| 1.3.14、1.3.17、2.0.0、2.4.3 | `0x4000` |

`1.3.17` 与 `1.3.9` 的公开 API 完全一致（逐类 `javap` 对比无差异），
升级只改 `gradle/libs.versions.toml`。`1.3.17` 新增对 `libz.so` 的依赖（系统提供），
AAR 自带 `proguard.txt` 的 native 方法 keep 规则。

### OpenCC 1.4.2 对产物体积的影响

stripped 后 `libChineseConverter.so`：1.1.9 是 1 044 256 B，1.4.2 是 1 548 680 B，**+约 493 KB**。
apk 压缩后约 +170 KB。多出来的是 `PrefixMatch`、`ConversionCandidates`、`ConversionAmbiguities`、
`PipelineConverter`、`PluginSegmentation`、`ResourceProvider`、`SingleStageConverter` 与 marisa 0.3.1。

### 工具链

| NDK | 64 位默认 `-z max-page-size` | 需要显式参数 |
| --- | --- | --- |
| r28 及以上 | `16384` | 否 |
| r27 及以下 | `4096` | 是 |

项目 `AppConfigs.ndk_version` 为 `30.0.16248370`（r30），默认已按 16 KB 链接；下面的参数保留，
既与官方文档写法一致，也保证把 `ndk_version` 回退到 r27 及更低时仍然合规：

```cmake
add_link_options(-Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384)
```

这两行对 r28 也无害（实测输出与默认一致，产物字节数相同）。
`common-page-size=16384` 会把 `GNU_RELRO` 的 `MemSiz` 补齐到 `0x4000`，
使上面的条件 2 成立；只增大内存镜像，不改变 `FileSiz`。
32 位 ABI 保持 4096，本仓库只出 `arm64-v8a`，无需处理。

### 验证命令（手动执行）

```bash
# 1. 单个 so：看 LOAD Align 与 GNU_RELRO
$ANDROID_HOME/ndk/30.0.16248370/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-readelf -lW libXxx.so \
  | grep -E 'LOAD|GNU_RELRO'

# 2. APK 内全部 so（官方脚本，输出 ALIGNED / UNALIGNED）
check_elf_alignment.sh app.apk

# 3. zip 对齐
$ANDROID_HOME/build-tools/36.0.0/zipalign -v -c -P 16 4 app.apk
```

本技能附带 [`scripts/check-16kb-alignment.sh`](../scripts/check-16kb-alignment.sh)，一次完成第 1、3 两项
（APK 与目录都可输入）。脚本需要 `ANDROID_HOME` 指向含 `ndk/` 与 `build-tools/` 的 SDK，
退出码 0 表示全部合规；实测 `:app:assembleOnlineDebug` 与 `:app:assembleOnlineRelease` 的
产物均为 `zip ALIGNED` 且所有 `.so` 报告 `ALIGNED`。

### 宿主验证转换逻辑

不启 Android 也能验：编 `libopencc.a`（上文的 cmake 命令去掉 `--target Dictionaries`），
链接一个读 stdin 的小程序即可跑全部 14 个 config。需要 `-std=c++17`
与 `-I OpenCC/src -I OpenCC/deps/{rapidjson-1.1.0,marisa-0.3.1/include}`。
宿主 clang 23 编 1.4.2 无需任何补丁（1.1.9 需要 `-include cstdint`）。

JNI 层也能在宿主验：用 `$JAVA_HOME/include` 编 `ChineseConverter.cpp` 成 `libChineseConverter.so`，
配一个同名空壳类 `com.crow.mangax.tools.language.MangaXChineseConverter` 即可直接调用
`nativeConvert`。

### 历史遗留文件

`lib_mangax/src/main/jni/chinese_convert/Android.mk` 和 `Application.mk` 是旧 ndk-build 配置，
Gradle 只走 `externalNativeBuild { cmake }`，这两个文件不参与构建。它们的源清单与 include 路径
已同步到 1.4.2（`marisa-0.3.1`、`darts-clone-0.32h/include`、`-std=c++17`），
若要恢复 ndk-build 还需另加 `ENABLE_DARTS` 与 16 KB 链接参数（`LOCAL_LDFLAGS`）。

### 本机环境前提

`AppConfigs` 现为 `compileSdk 36`、`buildToolsVersion 36.0.0`、`ndk 30.0.16248370`，
与 AGP 9.3 的要求一致（最低 build-tools 36.0.0、编译SDK 36）。本机已安装
NDK `28.2.13676358`、`30.0.15729638`、`30.0.16248370`，SDK Platform `android-35/36/36.1/37.0`，
build-tools `35.0.0/36.0.0/36.1.0/37.0.0`。
