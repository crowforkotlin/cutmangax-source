#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include "config_signature_core.h"
#include "config_cipher.h"

/*
 * JNI 桥接。真正的校验逻辑在 config_signature_core.c，那边不依赖 JNI，
 * 可以直接在主机上编译测试，不必启动模拟器。
 */

extern "C" JNIEXPORT jboolean JNICALL
Java_com_crow_mangax_tools_signature_ConfigSignature_nativeVerify(
        JNIEnv *env, jobject instance,
        jstring file_id_, jbyteArray payload_, jbyteArray signature_) {
    if (file_id_ == NULL || payload_ == NULL || signature_ == NULL) return JNI_FALSE;

    jsize payload_size = env->GetArrayLength(payload_);
    jsize signature_size = env->GetArrayLength(signature_);
    if (signature_size != CONFIG_SIGNATURE_SIZE || payload_size <= 0) return JNI_FALSE;

    const char *file_id = env->GetStringUTFChars(file_id_, NULL);
    if (file_id == NULL) return JNI_FALSE;

    jboolean result = JNI_FALSE;
    uint8_t *payload = (uint8_t *) malloc((size_t) payload_size);
    uint8_t signature[CONFIG_SIGNATURE_SIZE];

    if (payload != NULL) {
        env->GetByteArrayRegion(payload_, 0, payload_size, (jbyte *) payload);
        env->GetByteArrayRegion(signature_, 0, CONFIG_SIGNATURE_SIZE, (jbyte *) signature);
        result = config_signature_verify(file_id, (size_t) strlen(file_id),
                                         payload, (size_t) payload_size, signature)
                 ? JNI_TRUE : JNI_FALSE;
        free(payload);
    }

    env->ReleaseStringUTFChars(file_id_, file_id);
    return result;
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_crow_mangax_tools_signature_ConfigSignature_nativePublicKey(
        JNIEnv *env, jobject instance) {
    jbyteArray result = env->NewByteArray(CONFIG_SIGNATURE_PUBLIC_KEY_SIZE);
    if (result != NULL) {
        env->SetByteArrayRegion(result, 0, CONFIG_SIGNATURE_PUBLIC_KEY_SIZE,
                                (const jbyte *) config_signature_public_key());
    }
    return result;
}

/*
 * 解密一份配置。
 *
 * 调用方已经用 nativeVerify 验过密文的签名；这里再解密并校验 Poly1305 标签。
 * 两道校验都在 native 完成，Kotlin 侧拿不到密钥，也没有"跳过校验"的开关。
 *
 * @return 明文字节；任一步失败返回 null，由 Kotlin 侧当作"没有配置"。
 */
extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_crow_mangax_tools_signature_ConfigSignature_nativeOpen(
        JNIEnv *env, jobject instance,
        jstring file_id_, jbyteArray sealed_) {
    if (file_id_ == NULL || sealed_ == NULL) return NULL;

    jsize sealed_size = env->GetArrayLength(sealed_);
    if (sealed_size <= CONFIG_CIPHER_MAC_SIZE) return NULL;

    const char *file_id = env->GetStringUTFChars(file_id_, NULL);
    if (file_id == NULL) return NULL;

    jbyteArray result = NULL;
    uint8_t *sealed = (uint8_t *) malloc((size_t) sealed_size);
    uint8_t *plain = (uint8_t *) malloc((size_t) sealed_size);

    if (sealed != NULL && plain != NULL) {
        env->GetByteArrayRegion(sealed_, 0, sealed_size, (jbyte *) sealed);
        size_t plain_size = config_cipher_open(plain, (size_t) sealed_size,
                                              file_id, strlen(file_id),
                                              sealed, (size_t) sealed_size);
        if (plain_size > 0) {
            result = env->NewByteArray((jsize) plain_size);
            if (result != NULL) env->SetByteArrayRegion(result, 0, (jsize) plain_size, (const jbyte *) plain);
        }
    }

    if (sealed != NULL) free(sealed);
    if (plain != NULL) free(plain);
    env->ReleaseStringUTFChars(file_id_, file_id);
    return result;
}
