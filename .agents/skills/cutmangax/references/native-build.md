# 原生构建与 16 KB 页对齐

涉及 `lib_mangax/src/main/jni/`、`lib_mangax/CMakeLists.txt`、NDK 版本、OpenCC 简繁转换。

## 构建组成

`lib_mangax/CMakeLists.txt` 产生三个目标：

| 目标 | 类型 | 源 |
| --- | --- | --- |
| `OpenCC` | 静态库 | `src/main/jni/chinese_convert/OpenCC/{src,deps}` 下的固定文件清单 |
| `ChineseConverter` | 共享库 | `src/main/jni/chinese_convert/ChineseConverter.cpp`，链接 `OpenCC`、`log`、`android`、`Digest` |
| `Digest` | 共享库 | `src/main/jni/digest/{Base64Util.cpp,DigestLib.cpp,DigestSignature.c}` |

产物：`libChineseConverter.so`、`libDigest.so`。JNI 符号是
`Java_com_crow_mangax_tools_language_MangaXChineseConverter_nativeConvert`，
类名或包名变更会直接导致 `UnsatisfiedLinkError`。

词典在 `lib_mangax/src/main/assets/opencc_data/`，首次启动由
`Context.copyFolder("opencc_data")` 复制到 `filesDir/opencc_data`，
`MangaXChineseConverter.convert()` 传入 `<filesDir>/opencc_data/<type>.json`。
配置名见 `tools/language/MangaXConversionType.kt`（14 个）；资源目录里另有 16 个 `.ocd2` 和一个 0 字节的 `zFinished2`。

## 词典格式：`.ocd2` 走 marisa，不走 Darts

14 个 `.ocd2` 的文件头都是 `OPENCC_MARISA_0.2.5`，对应 `MarisaDict`：

- `Config.cpp` 的 `type == "ocd2"` 分支无条件编译，`MarisaDict::NewFromFile` → `marisa::fread` 从 `FILE*` 顺序读入，不 `mmap`。
- `type == "ocd"`（Darts）分支在 `#ifdef ENABLE_DARTS` 内。本仓库只定义了
  `OPENCC_ENABLE_DARTS`（供 `Common.hpp` 的前向声明使用），因此 `.ocd` 分支被编译掉。
  当前资源里没有 `.ocd`，不影响功能；若将来要加载 `.ocd`，需要同时定义 `ENABLE_DARTS`。
- `marisa` 版本必须是 0.2.x：`OPENCC_MARISA_0.2.5` 是本仓库词典的实际格式。

## OpenCC 源码准备

OpenCC 是 **git submodule**，声明在 `.gitmodules`，gitlink 固定在 tag **ver.1.1.9**
（commit `556ed22496d650bd0b13b6c163be9814637970ae`）：

```bash
git submodule update --init --recursive
```

历史上 `.gitmodules` 里的 `branch = master` 与实际 gitlink 不一致，本地已改为 `ver.1.1.9`。
**不要切到 master 或 ver.1.4.x**，两个层面都会断：

| 版本 | `CMakeLists.txt` 源文件清单 | `deps/` |
| --- | --- | --- |
| ver.1.1.9（当前） | 完全一致 | `darts-clone-0.32`、`marisa-0.2.6` |
| ver.1.2.0 | 完全一致（但要求 C++17） | 同左 |
| ver.1.3.0 / 1.3.2 | 多 1 / 6 个 `.cpp` | `marisa-0.3.1` |
| ver.1.4.0 / 1.4.2 | 多 8 个 `.cpp` | `marisa-0.3.1`、`darts-clone-0.32h`（`darts.h` 移到 `include/`） |

若将来要升到 1.4.x，需要同时做四件事：重写 `CMakeLists.txt` 的源文件清单、把
`CMAKE_CXX_STANDARD` 抬到 17、把 `deps` 路径改成 `marisa-0.3.1` 与
`darts-clone-0.32h/include`、并删掉 `opencc_config.h` shim（1.4.x 不再 include 它，
改为 `#include "opencc_config_schema.inc"`，是上游签入文件）。1.4.x 另需 `dlopen`
（Android 由 libc 提供，实测不加 `-ldl` 可链接）。

**但 1.4.x 对这 14 种转换的输出零收益**：用 1.1.9 与 1.4.2 分别加载仓库现有 14 个 config
与 16 个 `.ocd2`，14 组结果逐字节一致；1.4.2 的 `OCD2_HEADER` 仍是 `OPENCC_MARISA_0.2.5`。
1.4.2 自带的 config 全部新增 `normalization` 段与 `match_policy`，并引用 8 个本仓库没有的
词典（`CJK_Compatibility_Ideographs`、`TSCharactersExt`、`HKPhrases` 等），换版本等于换词典包。

### 唯一必须的适配：补 `opencc_config.h`

`OpenCC/src/Common.hpp` 无条件 `#include "opencc_config.h"`，该头只在 OpenCC 作为
顶层 CMake 工程时由 `configure_file` 生成；本仓库把它的源文件拉进自己的工程，不会生成。

做法：在 `src/main/jni/chinese_convert/opencc_config.h` 放两行，并把
`src/main/jni/chinese_convert/` 加入 `OpenCC` 的 include 目录。文件在 OpenCC 目录之外，
更新上游源码时无需重新打补丁。

```c
#pragma once
#define OPENCC_ENABLE_DARTS 1
```

**不需要**修改 OpenCC 或 rapidjson 的源码，也**不需要**重命名 `deps` 下的目录（用 ver.1.1.9 时）。

### 版本与语言标准

- C++11 与 C++14 都能编译（NDK r28 / clang 19 实测；仓库当前设 C++11）。
- 用宿主机 clang 23 单独编译 OpenCC 时，`SerializedValues` 需要 `-include cstdint`，
  且 `rapidjson-1.1.0/document.h` 的 `GenericStringRef::operator=` 报 const 赋值错误；
  这两种情况在 NDK r28 上都不出现。宿主构建只用于跑通转换逻辑，不代表 Android 构建失败。

### 与页大小无关的部分

OpenCC 与 marisa 源码中没有 `PAGE_SIZE`、`getpagesize()` 或 4 KB 常量：

- `DartsDict::NewFromFile` 用 `malloc` + `fread`，`Darts::DoubleArray::set_array` 只追加一个 int32。
- `MarisaDict::NewFromFile` 用 `marisa::fread(FILE*)`，走 `grimoire::Reader` 顺序读，不 `mmap`。
- `Mapper::open_` 的 `mmap(NULL, size_, PROT_READ, MAP_SHARED, fd_, 0)` 偏移为 0，恒页对齐；该路径只在 `Trie::mmap(filename)` 时用到，本仓库不调用。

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

NDK r30（`30.0.16248370`）+ 仓库文件清单 + 上面的 shim 头，`:app:assembleOnlineDebug` 后从 APK 解出的实测结果：

| 库 | `LOAD` Align | RELRO | 结论 |
| --- | --- | --- | --- |
| `libChineseConverter.so` | `0x4000` | 占满 `LOAD` 尾部 | 合规 |
| `libDigest.so` | `0x4000` | 末尾 `0x4000` 对齐 | 合规 |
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

### 历史遗留文件

`lib_mangax/src/main/jni/chinese_convert/Android.mk` 和 `Application.mk` 是旧 ndk-build 配置，
Gradle 只走 `externalNativeBuild { cmake }`，这两个文件不参与构建。
`Android.mk` 里仍写着 `-DOPENCC_ENABLE_DARTS`，若要恢复 ndk-build 需另加 `ENABLE_DARTS`
与 16 KB 链接参数（`LOCAL_LDFLAGS`）。

### 本机环境前提

`AppConfigs` 现为 `compileSdk 36`、`buildToolsVersion 36.0.0`、`ndk 30.0.16248370`，
与 AGP 9.3 的要求一致（最低 build-tools 36.0.0、编译SDK 36）。本机已安装
NDK `28.2.13676358`、`30.0.15729638`、`30.0.16248370`，SDK Platform `android-35/36/36.1/37.0`，
build-tools `35.0.0/36.0.0/36.1.0/37.0.0`。
