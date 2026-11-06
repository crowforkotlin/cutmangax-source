#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include "config_signature_core.h"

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
