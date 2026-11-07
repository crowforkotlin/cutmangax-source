#include <jni.h>

#include <memory>
#include <mutex>
#include <string>
#include <unordered_map>

#include "SimpleConverter.hpp"

namespace {

// 按配置文件路径缓存 SimpleConverter。
// OpenCC 1.4.x 加载一次 s2t 配置与词典约 45 ms（1.1.x 约 27 ms），而单次转换只有微秒级：
// 每次 JNI 调用都新建 converter 会让加载成本落在每一次调用上。缓存后同一配置只付一次加载。
// 1.4.x 内部的词典缓存以 weak_ptr 索引，converter 存活期间条目不会被回收，因此这里持有
// converter 也就同时复用了跨配置共享的词典，内存上限为全部词库的并集（assets 约 1.4 MB）。
std::mutex &ConverterCacheMutex() {
    static std::mutex mutex;
    return mutex;
}

std::unordered_map<std::string, std::unique_ptr<opencc::SimpleConverter>> &ConverterCache() {
    static std::unordered_map<std::string, std::unique_ptr<opencc::SimpleConverter>> cache;
    return cache;
}

opencc::SimpleConverter *GetConverter(const std::string &configPath) {
    std::lock_guard<std::mutex> lock(ConverterCacheMutex());
    auto &cache = ConverterCache();
    auto it = cache.find(configPath);
    if (it != cache.end()) {
        return it->second.get();
    }
    // 构造失败会抛异常，此时不写入缓存，下次调用重新尝试。
    std::unique_ptr<opencc::SimpleConverter> converter(new opencc::SimpleConverter(configPath));
    opencc::SimpleConverter *raw = converter.get();
    cache.emplace(configPath, std::move(converter));
    return raw;
}

// 把 jstring 转成 std::string。返回 false 表示原始字符尚未取得（JNI 已抛异常）。
bool FromJavaString(JNIEnv *env, jstring javaString, std::string *out, const char **chars) {
    if (javaString == nullptr) {
        return false;
    }
    *chars = env->GetStringUTFChars(javaString, nullptr);
    if (*chars == nullptr) {
        return false;
    }
    out->assign(*chars);
    return true;
}

void ThrowJavaException(JNIEnv *env, const char *message) {
    jclass exceptionClass = env->FindClass("java/lang/Exception");
    if (exceptionClass != nullptr) {
        env->ThrowNew(exceptionClass, message);
    }
}

} // namespace

/**
 * 统一路径：text 按 configFile 指定的配置做简繁转换。
 * configFile 是配置文件在磁盘上的完整路径。
 */
extern "C" JNIEXPORT jstring JNICALL
Java_com_crow_mangax_tools_language_MangaXChineseConverter_nativeConvert(
        JNIEnv *env,
        jobject /* type */,
        jstring text_,
        jstring configFile_
) {
    const char *textChars = nullptr;
    const char *configChars = nullptr;
    std::string text;
    std::string configPath;

    if (!FromJavaString(env, text_, &text, &textChars)) {
        if (textChars != nullptr) env->ReleaseStringUTFChars(text_, textChars);
        ThrowJavaException(env, "text is null");
        return nullptr;
    }
    if (!FromJavaString(env, configFile_, &configPath, &configChars)) {
        env->ReleaseStringUTFChars(text_, textChars);
        if (configChars != nullptr) env->ReleaseStringUTFChars(configFile_, configChars);
        ThrowJavaException(env, "configFile is null");
        return nullptr;
    }

    jstring result = nullptr;
    try {
        opencc::SimpleConverter *converter = GetConverter(configPath);
        result = env->NewStringUTF(converter->Convert(text).c_str());
    } catch (const std::exception &e) {
        ThrowJavaException(env, e.what());
    }

    env->ReleaseStringUTFChars(text_, textChars);
    env->ReleaseStringUTFChars(configFile_, configChars);
    return result;
}

/**
 * 丢弃全部缓存的 converter。词典目录被删除或替换后必须调用，否则后续转换仍使用旧词典。
 */
extern "C" JNIEXPORT void JNICALL
Java_com_crow_mangax_tools_language_MangaXChineseConverter_nativeClearConverterCache(
        JNIEnv * /* env */,
        jobject /* type */
) {
    std::lock_guard<std::mutex> lock(ConverterCacheMutex());
    ConverterCache().clear();
}
