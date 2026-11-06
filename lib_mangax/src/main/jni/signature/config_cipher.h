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
 * 每个文件用不同密钥，因此可以安全地用固定 nonce（见 [config_cipher_nonce]）：
 * ChaCha20-Poly1305 只要求"同一密钥下 nonce 不重复"。
 *
 * @param out 输出 32 字节
 * @param file_id 文件名，例如 `site.json`
 */
void config_cipher_derive_key(uint8_t out[CONFIG_CIPHER_KEY_SIZE],
                              const char *file_id, size_t file_id_size);

/**
 * 这份文件使用的 nonce。
 *
 * 固定值来自 fileId 的派生，不是随机数：同一份明文每次加密得到同样的密文，
 * 提交历史里只有真正的内容变更才会产生 diff，而不是每次重新加密都全量变化。
 */
void config_cipher_nonce(uint8_t out[12], const char *file_id, size_t file_id_size);

/**
 * 加密。
 *
 * 输出布局为 `ciphertext || tag[16]`，因此密文长度恒等于明文长度 + 16。
 * AAD 用 fileId，把密文与文件名绑定：换名之后解密会失败，而不是解出错误内容。
 *
 * @param out 容量至少 plain_size + CONFIG_CIPHER_MAC_SIZE
 * @return 写入长度；参数非法返回 0
 */
size_t config_cipher_seal(uint8_t *out, size_t capacity,
                          const char *file_id, size_t file_id_size,
                          const uint8_t *plain, size_t plain_size);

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
