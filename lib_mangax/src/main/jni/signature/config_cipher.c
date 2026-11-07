#include <stdlib.h>
#include <string.h>
#include "config_cipher.h"
#include "monocypher/monocypher.h"

/*
 * 配置文件加密。
 *
 * 目标：仓库里看到的是密文，不是明文 JSON。密钥编译进 so，与验签公钥分开。
 *
 * 必须说清楚的局限：密钥在客户端里，能反编译 so 的人就能解密。这挡的是
 * "有人直接浏览 gitee/gitlab 页面或克隆仓库读配置"，不挡专门逆向这个 app 的人。
 * 想挡住后者需要服务端下发密钥，而那会推翻"离线可用"和"无后端"两个前提。
 *
 * 算法选择：
 * - ChaCha20-Poly1305（RFC 8439）：Monocypher 已带 ChaCha20 与 Poly1305，
 *   不额外引依赖；输出与 Node 的 `chacha20-poly1305` 逐字节一致，签名端不必自己拼 AEAD。
 * - 密钥派生用 HMAC-SHA256：Node 的 crypto 直接支持，语义在两端都没有歧义。
 *   （BLAKE2b 的 key 长度语义在 Monocypher 与 OpenSSL 之间不一致，容易踩坑。）
 */

/* 主密钥。与验签私钥无关：私钥在签名端，这把只用于对称加密。
 *
 * 换这把等于换一整套密文：仓库里已发布的 *.json 全部要重新 seal，
 * 旧版本客户端会解不开新密文（表现为配置回退默认值）。 */
static const uint8_t MASTER_KEY[CONFIG_CIPHER_KEY_SIZE] = {
    2, 191, 18, 136, 7, 139, 239, 140, 56, 42, 37, 152, 139, 97, 55, 110,
    254, 141, 243, 171, 59, 221, 211, 218, 229, 115, 242, 172, 76, 226, 152, 44
};

/* 派生上下文。换掉它等于换一整套密钥，旧密文全部解不开。
 * 用 strlen 而不是 sizeof：sizeof 会把结尾 NUL 也算进去，
 * 而签名端（JS 字符串没有隐式 NUL）拿不到那个字节，两端会派生出不同密钥。 */
static const char DERIVE_CONTEXT[] = "cutmangax.config.v1";
#define DERIVE_CONTEXT_SIZE (sizeof(DERIVE_CONTEXT) - 1)

/* ---------------------------------------------------------------- SHA-256 */

/*
 * SHA-256 只是为 HMAC 服务。Monocypher 只有 BLAKE2b，没有 SHA-256；
 * 而 Node 端 HMAC-SHA256 是现成的，所以这里补一个最小实现，
 * 而不是让签名端去模拟 Monocypher 的 BLAKE2b 参数语义。
 */
typedef struct {
    uint32_t state[8];
    uint64_t total;
    uint8_t buffer[64];
    size_t used;
} sha256_ctx;

static const uint32_t SHA256_K[64] = {
    0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1, 0x923f82a4, 0xab1c5ed5,
    0xd807aa98, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174,
    0xe49b69c1, 0xefbe4786, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
    0x983e5152, 0xa831c66d, 0xb00327c8, 0xbf597fc7, 0xc6e00bf3, 0xd5a79147, 0x06ca6351, 0x14292967,
    0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85,
    0xa2bfe8a1, 0xa81a664b, 0xc24b8b70, 0xc76c51a3, 0xd192e819, 0xd6990624, 0xf40e3585, 0x106aa070,
    0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
    0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208, 0x90befffa, 0xa4506ceb, 0xbef9a3f7, 0xc67178f2
};

static uint32_t ror32(uint32_t v, int n) { return (v >> n) | (v << (32 - n)); }

static void sha256_block(sha256_ctx *ctx, const uint8_t *block) {
    uint32_t w[64];
    for (int i = 0; i < 16; i++) {
        w[i] = ((uint32_t) block[i * 4] << 24) | ((uint32_t) block[i * 4 + 1] << 16) |
               ((uint32_t) block[i * 4 + 2] << 8) | (uint32_t) block[i * 4 + 3];
    }
    for (int i = 16; i < 64; i++) {
        uint32_t s0 = ror32(w[i - 15], 7) ^ ror32(w[i - 15], 18) ^ (w[i - 15] >> 3);
        uint32_t s1 = ror32(w[i - 2], 17) ^ ror32(w[i - 2], 19) ^ (w[i - 2] >> 10);
        w[i] = w[i - 16] + s0 + w[i - 7] + s1;
    }
    uint32_t a = ctx->state[0], b = ctx->state[1], c = ctx->state[2], d = ctx->state[3];
    uint32_t e = ctx->state[4], f = ctx->state[5], g = ctx->state[6], h = ctx->state[7];
    for (int i = 0; i < 64; i++) {
        uint32_t s1 = ror32(e, 6) ^ ror32(e, 11) ^ ror32(e, 25);
        uint32_t ch = (e & f) ^ (~e & g);
        uint32_t t1 = h + s1 + ch + SHA256_K[i] + w[i];
        uint32_t s0 = ror32(a, 2) ^ ror32(a, 13) ^ ror32(a, 22);
        uint32_t maj = (a & b) ^ (a & c) ^ (b & c);
        uint32_t t2 = s0 + maj;
        h = g; g = f; f = e; e = d + t1;
        d = c; c = b; b = a; a = t1 + t2;
    }
    ctx->state[0] += a; ctx->state[1] += b; ctx->state[2] += c; ctx->state[3] += d;
    ctx->state[4] += e; ctx->state[5] += f; ctx->state[6] += g; ctx->state[7] += h;
}

static void sha256_init(sha256_ctx *ctx) {
    static const uint32_t iv[8] = {
        0x6a09e667, 0xbb67ae85, 0x3c6ef372, 0xa54ff53a,
        0x510e527f, 0x9b05688c, 0x1f83d9ab, 0x5be0cd19
    };
    memcpy(ctx->state, iv, sizeof(iv));
    ctx->total = 0;
    ctx->used = 0;
}

static void sha256_update(sha256_ctx *ctx, const uint8_t *data, size_t size) {
    ctx->total += size;
    while (size > 0) {
        size_t room = 64 - ctx->used;
        size_t take = size < room ? size : room;
        memcpy(ctx->buffer + ctx->used, data, take);
        ctx->used += take;
        data += take;
        size -= take;
        if (ctx->used == 64) {
            sha256_block(ctx, ctx->buffer);
            ctx->used = 0;
        }
    }
}

static void sha256_final(sha256_ctx *ctx, uint8_t out[32]) {
    uint64_t bits = ctx->total * 8;
    uint8_t pad = 0x80;
    sha256_update(ctx, &pad, 1);
    uint8_t zero = 0;
    while (ctx->used != 56) sha256_update(ctx, &zero, 1);
    uint8_t length[8];
    for (int i = 0; i < 8; i++) length[i] = (uint8_t) (bits >> (56 - 8 * i));
    sha256_update(ctx, length, 8);
    for (int i = 0; i < 8; i++) {
        out[i * 4] = (uint8_t) (ctx->state[i] >> 24);
        out[i * 4 + 1] = (uint8_t) (ctx->state[i] >> 16);
        out[i * 4 + 2] = (uint8_t) (ctx->state[i] >> 8);
        out[i * 4 + 3] = (uint8_t) ctx->state[i];
    }
}

/* HMAC-SHA256，用于密钥派生。 */
static void hmac_sha256(uint8_t out[32],
                        const uint8_t *key, size_t key_size,
                        const uint8_t *message, size_t message_size) {
    uint8_t block[64];
    memset(block, 0, sizeof(block));
    if (key_size > sizeof(block)) {
        sha256_ctx key_ctx;
        sha256_init(&key_ctx);
        sha256_update(&key_ctx, key, key_size);
        sha256_final(&key_ctx, block);
    } else {
        memcpy(block, key, key_size);
    }

    uint8_t ipad[64], opad[64];
    for (int i = 0; i < 64; i++) {
        ipad[i] = block[i] ^ 0x36;
        opad[i] = block[i] ^ 0x5c;
    }

    sha256_ctx inner;
    sha256_init(&inner);
    sha256_update(&inner, ipad, sizeof(ipad));
    sha256_update(&inner, message, message_size);
    uint8_t inner_digest[32];
    sha256_final(&inner, inner_digest);

    sha256_ctx outer;
    sha256_init(&outer);
    sha256_update(&outer, opad, sizeof(opad));
    sha256_update(&outer, inner_digest, sizeof(inner_digest));
    sha256_final(&outer, out);

    crypto_wipe(block, sizeof(block));
    crypto_wipe(ipad, sizeof(ipad));
    crypto_wipe(opad, sizeof(opad));
    crypto_wipe(inner_digest, sizeof(inner_digest));
}

/* ------------------------------------------------------------ 密钥派生 */

/*
 * 派生输入固定为 `context || 0x00 || fileId || 0x00 || label`，
 * label 取 'k'（对称密钥）或 'n'（nonce）。与 Node 端逐字节一致。
 */
static void derive(uint8_t *out, size_t out_size,
                   const char *file_id, size_t file_id_size, char label) {
    size_t message_size = DERIVE_CONTEXT_SIZE + 1 + file_id_size + 1;
    uint8_t *message = (uint8_t *) malloc(message_size);
    if (message == NULL) {
        memset(out, 0, out_size);
        return;
    }
    size_t offset = 0;
    memcpy(message + offset, DERIVE_CONTEXT, DERIVE_CONTEXT_SIZE);
    offset += DERIVE_CONTEXT_SIZE;
    message[offset++] = 0x00;
    memcpy(message + offset, file_id, file_id_size);
    offset += file_id_size;
    message[offset++] = (uint8_t) label;

    uint8_t digest[32];
    hmac_sha256(digest, MASTER_KEY, sizeof(MASTER_KEY), message, message_size);
    memcpy(out, digest, out_size);

    crypto_wipe(digest, sizeof(digest));
    free(message);
}

void config_cipher_derive_key(uint8_t out[CONFIG_CIPHER_KEY_SIZE],
                              const char *file_id, size_t file_id_size) {
    derive(out, CONFIG_CIPHER_KEY_SIZE, file_id, file_id_size, 'k');
}

void config_cipher_nonce(uint8_t out[12], const char *file_id, size_t file_id_size) {
    /* 固定 nonce 配"每文件独立密钥"是安全的：ChaCha20-Poly1305 只要求同一密钥下
     * nonce 不重复。用文件名派生而不是全 0，让不同文件即使内容相同、密文也不同。 */
    derive(out, 12, file_id, file_id_size, 'n');
}

/* ------------------------------------------------------------------ AEAD */

/*
 * RFC 8439 的 AEAD 组合：poly 密钥取 counter=0 的 ChaCha20 块，正文从 counter=1 开始。
 *
 * Monocypher 自带的 crypto_aead_lock 用的是 XChaCha20 且 nonce 24 字节，
 * 与 Node 的 `chacha20-poly1305` 不兼容；所以按标准手工拼装，两端才有互通的字节约定。
 *
 * 加解密共用一个函数：ChaCha20 是对合运算，把密文当 source 再跑一遍即得明文；
 * tag 始终按 RFC 布局（AAD + 密文 + 长度）计算，所以解密方向算出的是同一个 tag。
 *
 * @param out 输出缓冲区（加密时是密文，解密时是明文）
 * @param cipher_text tag 覆盖的密文字节：加密时即 out，解密时是输入
 * @param source 明文（加密时）或密文（解密时）
 */
static void aead_crypt(uint8_t *out, const uint8_t *cipher_text,
                       uint8_t mac[CONFIG_CIPHER_MAC_SIZE],
                       const uint8_t key[CONFIG_CIPHER_KEY_SIZE],
                       const uint8_t nonce[12],
                       const uint8_t *ad, size_t ad_size,
                       const uint8_t *source, size_t plain_size) {
    uint8_t zero[64] = {0};
    uint8_t first_block[64];
    crypto_chacha20_ietf(first_block, zero, sizeof(first_block), key, nonce, 0);

    crypto_chacha20_ietf(out, source, plain_size, key, nonce, 1);

    crypto_poly1305_ctx ctx;
    crypto_poly1305_init(&ctx, first_block);

    static const uint8_t padding[16] = {0};
    crypto_poly1305_update(&ctx, ad, ad_size);
    if (ad_size % 16 != 0) crypto_poly1305_update(&ctx, padding, 16 - (ad_size % 16));
    crypto_poly1305_update(&ctx, cipher_text, plain_size);
    if (plain_size % 16 != 0) crypto_poly1305_update(&ctx, padding, 16 - (plain_size % 16));

    uint8_t lengths[16];
    for (int i = 0; i < 8; i++) lengths[i] = (uint8_t) (ad_size >> (8 * i));
    for (int i = 0; i < 8; i++) lengths[8 + i] = (uint8_t) (plain_size >> (8 * i));
    crypto_poly1305_update(&ctx, lengths, sizeof(lengths));
    crypto_poly1305_final(&ctx, mac);

    crypto_wipe(first_block, sizeof(first_block));
    crypto_wipe(&ctx, sizeof(ctx));
}

size_t config_cipher_seal(uint8_t *out, size_t capacity,
                          const char *file_id, size_t file_id_size,
                          const uint8_t *plain, size_t plain_size) {
    if (out == NULL || plain == NULL || file_id == NULL) return 0;
    if (file_id_size == 0 || plain_size == 0) return 0;
    if (plain_size > CONFIG_CIPHER_MAX_PLAIN) return 0;
    if (capacity < plain_size + CONFIG_CIPHER_MAC_SIZE) return 0;

    uint8_t key[CONFIG_CIPHER_KEY_SIZE];
    uint8_t nonce[12];
    config_cipher_derive_key(key, file_id, file_id_size);
    config_cipher_nonce(nonce, file_id, file_id_size);

    aead_crypt(out, out, out + plain_size, key, nonce,
               (const uint8_t *) file_id, file_id_size, plain, plain_size);

    crypto_wipe(key, sizeof(key));
    crypto_wipe(nonce, sizeof(nonce));
    return plain_size + CONFIG_CIPHER_MAC_SIZE;
}

/* Poly1305 的常数时间比较；不用 memcmp，避免按字节提前返回泄漏前缀信息。 */
static int mac_equal(const uint8_t *a, const uint8_t *b, size_t size) {
    uint8_t diff = 0;
    for (size_t i = 0; i < size; i++) diff |= (uint8_t) (a[i] ^ b[i]);
    return diff == 0;
}

size_t config_cipher_open(uint8_t *out, size_t capacity,
                          const char *file_id, size_t file_id_size,
                          const uint8_t *sealed, size_t sealed_size) {
    if (out == NULL || sealed == NULL || file_id == NULL || file_id_size == 0) return 0;
    if (sealed_size <= CONFIG_CIPHER_MAC_SIZE) return 0;

    size_t plain_size = sealed_size - CONFIG_CIPHER_MAC_SIZE;
    if (plain_size > CONFIG_CIPHER_MAX_PLAIN || capacity < plain_size) return 0;

    uint8_t key[CONFIG_CIPHER_KEY_SIZE];
    uint8_t nonce[12];
    config_cipher_derive_key(key, file_id, file_id_size);
    config_cipher_nonce(nonce, file_id, file_id_size);

    /* 先解到临时区并按 RFC 布局重算 tag，认证通过才把明文交给调用方；
     * 直接写进 out 会在篡改输入时留下未认证的明文。 */
    uint8_t *scratch = (uint8_t *) malloc(plain_size);
    if (scratch == NULL) {
        crypto_wipe(key, sizeof(key));
        crypto_wipe(nonce, sizeof(nonce));
        return 0;
    }

    uint8_t mac[CONFIG_CIPHER_MAC_SIZE];
    aead_crypt(scratch, sealed, mac, key, nonce,
               (const uint8_t *) file_id, file_id_size, sealed, plain_size);

    int ok = mac_equal(mac, sealed + plain_size, CONFIG_CIPHER_MAC_SIZE);
    if (ok) memcpy(out, scratch, plain_size);

    crypto_wipe(key, sizeof(key));
    crypto_wipe(nonce, sizeof(nonce));
    crypto_wipe(mac, sizeof(mac));
    crypto_wipe(scratch, plain_size);
    free(scratch);
    return ok ? plain_size : 0;
}
