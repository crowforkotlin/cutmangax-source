#include <stdlib.h>
#include <string.h>
#include "config_signature_core.h"
#include "monocypher/monocypher-ed25519.h"

/*
 * 配置签名校验的核心实现，不依赖 JNI，便于在主机上直接跑测试。
 *
 * 这里只有公钥：私钥在签名端（本地 CLI / qq-trigger 的 Worker secret）。
 * 公钥放在 native 的理由是让"改签名逻辑"必须先动 so，而不是 jadx 改一行 Kotlin；
 * 公钥本身不是秘密，被看到也不影响安全。
 *
 * 当前公钥 wuya-2 = base64url UT3NHu-qcX9rnydnREZvy3jOEb5cUSMJr6BrwtG2_4I。
 * wuya-1 已轮换退役：私钥曾以测试向量的形式出现在 qq-trigger 的历史里。
 */
static const uint8_t PUBLIC_KEY[CONFIG_SIGNATURE_PUBLIC_KEY_SIZE] = {
    81, 61, 205, 30, 239, 170, 113, 127, 107, 159, 39, 103,
    68, 70, 111, 203, 120, 206, 17, 190, 92, 81, 35, 9,
    175, 160, 107, 194, 209, 182, 255, 130
};

/* 含结尾 NUL，长度即分隔符位置。换格式版本时改这里，旧签名自然失效。 */
static const char DOMAIN[] = "cutmangax.config.v1";
#define DOMAIN_SIZE (sizeof(DOMAIN))

size_t config_signature_build_message(uint8_t *out, size_t capacity,
                                      const char *file_id, size_t file_id_size,
                                      const uint8_t *payload, size_t payload_size) {
    size_t total = DOMAIN_SIZE + file_id_size + 1 + payload_size;
    if (total > capacity) return 0;
    size_t offset = 0;
    memcpy(out + offset, DOMAIN, DOMAIN_SIZE);
    offset += DOMAIN_SIZE;
    memcpy(out + offset, file_id, file_id_size);
    offset += file_id_size;
    out[offset] = 0;
    offset += 1;
    memcpy(out + offset, payload, payload_size);
    return total;
}

int config_signature_verify(const char *file_id, size_t file_id_size,
                            const uint8_t *payload, size_t payload_size,
                            const uint8_t signature[CONFIG_SIGNATURE_SIZE]) {
    if (file_id == NULL || payload == NULL || signature == NULL) return 0;
    if (file_id_size == 0 || payload_size == 0) return 0;
    if (payload_size > CONFIG_SIGNATURE_MAX_PAYLOAD) return 0;

    size_t capacity = DOMAIN_SIZE + file_id_size + 1 + payload_size;
    uint8_t *message = (uint8_t *) malloc(capacity);
    if (message == NULL) return 0;

    int result = 0;
    size_t message_size = config_signature_build_message(message, capacity, file_id, file_id_size, payload, payload_size);
    if (message_size != 0) {
        result = crypto_ed25519_check(signature, PUBLIC_KEY, message, message_size) == 0 ? 1 : 0;
    }
    free(message);
    return result;
}

const uint8_t *config_signature_public_key(void) {
    return PUBLIC_KEY;
}
