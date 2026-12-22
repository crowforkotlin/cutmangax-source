#ifndef CUTMANGAX_CONFIG_CIPHER_H
#define CUTMANGAX_CONFIG_CIPHER_H

#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

/** 对称密钥长度。 */
#define CONFIG_CIPHER_KEY_SIZE 32

/** Poly1305 认证标签长度。 */
#define CONFIG_CIPHER_MAC_SIZE 16

/** 解密后明文上限，防止构造超长载荷触发大块分配。 */
#define CONFIG_CIPHER_MAX_PLAIN (256 * 1024)

/**
 * 由主密钥与文件名派生这份文件专属的对称密钥。
 *
 * @param out 输出 32 字节
 * @param file_id 文件名，例如 `site.json`
 */
void config_cipher_derive_key(uint8_t out[CONFIG_CIPHER_KEY_SIZE],
                              const char *file_id, size_t file_id_size);

/**
 * 解密并校验认证标签。
 *
 * @return 明文长度；失败返回 0（含认证失败）。调用方必须把 0 当作失败，
 *         不能当成"空文件"继续解析。
 */
size_t config_cipher_open(uint8_t *out, size_t capacity,
                          const char *file_id, size_t file_id_size,
                          const uint8_t *sealed, size_t sealed_size);

#ifdef __cplusplus
}
#endif

#endif
