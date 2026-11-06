#ifndef CUTMANGAX_CONFIG_SIGNATURE_CORE_H
#define CUTMANGAX_CONFIG_SIGNATURE_CORE_H

#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

/** 内嵌公钥长度。 */
#define CONFIG_SIGNATURE_PUBLIC_KEY_SIZE 32

/** 签名字节长度。 */
#define CONFIG_SIGNATURE_SIZE 64

/** 单份配置的载荷上限；超出直接判失败，不截断。 */
#define CONFIG_SIGNATURE_MAX_PAYLOAD (256 * 1024)

/**
 * 拼出 domain\0 fileId\0 payload。
 *
 * domain 常量自带结尾 NUL，已充当分隔符，不要在两者之间再补一个。
 * @return 消息长度；容量不足返回 0。
 */
size_t config_signature_build_message(uint8_t *out, size_t capacity,
                                      const char *file_id, size_t file_id_size,
                                      const uint8_t *payload, size_t payload_size);

/**
 * 校验签名。
 * @return 1 通过，0 不通过（长度非法、载荷超限、验签失败都返回 0）。
 */
int config_signature_verify(const char *file_id, size_t file_id_size,
                            const uint8_t *payload, size_t payload_size,
                            const uint8_t signature[CONFIG_SIGNATURE_SIZE]);

/** 取内嵌公钥，用于诊断。 */
const uint8_t *config_signature_public_key(void);

#ifdef __cplusplus
}
#endif

#endif
