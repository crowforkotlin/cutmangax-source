# 指定 CMake 最低版本要求；原值 3.4.1 会被 CMake 4.x 拒绝，3.22.1 是 SDK 中随附的版本
cmake_minimum_required(VERSION 3.22.1)

# 设置项目名
project(ChineseConverter)

# 设置 C++ 标准版本；OpenCC 1.4.x 的 ResourceProvider.hpp 使用 std::string_view，C++11 无法编译
set(CMAKE_CXX_STANDARD 17)

# 设置 Android 平台版本
set(CMAKE_SYSTEM_VERSION 23)

# 设置 STL 类型
set(CMAKE_ANDROID_STL_TYPE c++_static)

# 添加编译选项
add_compile_options(-fexceptions)

# 16 KB 页对齐：NDK r28 起 64 位 ABI 已默认按 16 KB 链接，这两行对当前 r30 无副作用，
# 保留是为了让搜索参数与官方文档一致，并在回退到 r27 及更低时仍然成立。
# common-page-size 会把 GNU_RELRO 补齐到 16 KB 边界，避免 RELRO 舍入后覆盖紧随其后的可写数据。
add_link_options(-Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384)

# 添加源文件 编译成名为OpenCC的静态库（编译时链接到程序中）
# 源文件清单与 OpenCC ver.1.4.2 的 src/CMakeLists.txt 一致（不含 py_opencc.cpp 与测试）
add_library(OpenCC STATIC
        src/main/jni/chinese_convert/OpenCC/src/BinaryDict.cpp
        src/main/jni/chinese_convert/OpenCC/src/Config.cpp
        src/main/jni/chinese_convert/OpenCC/src/Conversion.cpp
        src/main/jni/chinese_convert/OpenCC/src/ConversionAmbiguities.cpp
        src/main/jni/chinese_convert/OpenCC/src/ConversionCandidates.cpp
        src/main/jni/chinese_convert/OpenCC/src/ConversionChain.cpp
        src/main/jni/chinese_convert/OpenCC/src/Converter.cpp
        src/main/jni/chinese_convert/OpenCC/src/DartsDict.cpp
        src/main/jni/chinese_convert/OpenCC/src/Dict.cpp
        src/main/jni/chinese_convert/OpenCC/src/DictConverter.cpp
        src/main/jni/chinese_convert/OpenCC/src/DictEntry.cpp
        src/main/jni/chinese_convert/OpenCC/src/DictGroup.cpp
        src/main/jni/chinese_convert/OpenCC/src/Lexicon.cpp
        src/main/jni/chinese_convert/OpenCC/src/MarisaDict.cpp
        src/main/jni/chinese_convert/OpenCC/src/MaxMatchSegmentation.cpp
        src/main/jni/chinese_convert/OpenCC/src/PhraseExtract.cpp
        src/main/jni/chinese_convert/OpenCC/src/PipelineConverter.cpp
        src/main/jni/chinese_convert/OpenCC/src/PluginSegmentation.cpp
        src/main/jni/chinese_convert/OpenCC/src/PrefixMatch.cpp
        src/main/jni/chinese_convert/OpenCC/src/ResourceProvider.cpp
        src/main/jni/chinese_convert/OpenCC/src/SerializableDict.cpp
        src/main/jni/chinese_convert/OpenCC/src/SerializedValues.cpp
        src/main/jni/chinese_convert/OpenCC/src/Segmentation.cpp
        src/main/jni/chinese_convert/OpenCC/src/SimpleConverter.cpp
        src/main/jni/chinese_convert/OpenCC/src/SingleStageConverter.cpp
        src/main/jni/chinese_convert/OpenCC/src/TextDict.cpp
        src/main/jni/chinese_convert/OpenCC/src/UTF8StringSlice.cpp
        src/main/jni/chinese_convert/OpenCC/src/UTF8Util.cpp
        src/main/jni/chinese_convert/OpenCC/deps/marisa-0.3.1/lib/marisa/trie.cc
        src/main/jni/chinese_convert/OpenCC/deps/marisa-0.3.1/lib/marisa/agent.cc
        src/main/jni/chinese_convert/OpenCC/deps/marisa-0.3.1/lib/marisa/grimoire/io/reader.cc
        src/main/jni/chinese_convert/OpenCC/deps/marisa-0.3.1/lib/marisa/grimoire/io/writer.cc
        src/main/jni/chinese_convert/OpenCC/deps/marisa-0.3.1/lib/marisa/grimoire/io/mapper.cc
        src/main/jni/chinese_convert/OpenCC/deps/marisa-0.3.1/lib/marisa/grimoire/trie/louds-trie.cc
        src/main/jni/chinese_convert/OpenCC/deps/marisa-0.3.1/lib/marisa/grimoire/trie/tail.cc
        src/main/jni/chinese_convert/OpenCC/deps/marisa-0.3.1/lib/marisa/grimoire/vector/bit-vector.cc
        src/main/jni/chinese_convert/OpenCC/deps/marisa-0.3.1/lib/marisa/keyset.cc
)

# 设置包含目录；1.4.x 的 darts.h 位于 darts-clone-0.32h/include/ 下
target_include_directories(
        OpenCC PUBLIC
        src/main/jni/chinese_convert/
        src/main/jni/chinese_convert/OpenCC/src/
        src/main/jni/chinese_convert/OpenCC/deps/darts-clone-0.32h/include/
        src/main/jni/chinese_convert/OpenCC/deps/marisa-0.3.1/include/
        src/main/jni/chinese_convert/OpenCC/deps/marisa-0.3.1/lib/
        src/main/jni/chinese_convert/OpenCC/deps/rapidjson-1.1.0/
        src/main/jni/chinese_convert/OpenCC/deps/rapidjson-1.1.0/rapidjson
)

# 添加源文件 编译成名为ChineseConverter的共享库（共享库是动态链接的，运行时被加载）
add_library(ChineseConverter SHARED src/main/jni/chinese_convert/ChineseConverter.cpp)

# 配置签名验签。Monocypher 是单文件公开实现（BSD-2 / CC0），只取 Ed25519，
# 不引入 BoringSSL、Tink 或 libsodium，避免为了 20 KB 的功能多带几百 KB。
# 这里只有公钥：私钥在签名端，泄漏也不影响客户端。
add_library(Signature
        SHARED
        src/main/jni/signature/ConfigSignature.cpp
        src/main/jni/signature/config_signature_core.c
        src/main/jni/signature/config_cipher.c
        src/main/jni/signature/monocypher/monocypher.c
        src/main/jni/signature/monocypher/monocypher-ed25519.c
)
target_include_directories(Signature PRIVATE src/main/jni/signature)

# 链接静态库和动态库
target_link_libraries(
        ChineseConverter
        OpenCC
        log android
)
