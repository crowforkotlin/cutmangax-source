#include <jni.h>

static const char *base_aes_key = "UU1NSkRmU0JycGVIbmJtNg";

static const char *app_packageName = "com.crow.pastemanga";
//static const char *app_packageName = "com.crow.pastemanga.dev.debug";

//static const int app_signature_hash_code = -566025696;
static const char *app_signature_hash_code_string = "LTU2NjAyNTY5Ng";

//static const int app_dex_crc = 2795712731;
static const char *app_dex_crc_string = "MTgxMjY0NjI0Ng";

// 校验APP 包名和签名是否合法 返回值为1 表示合法
jint check_signature(JNIEnv *env, jobject thiz, jobject context, int sign);

jlong getCrc(JNIEnv *env, jobject thiz, jobject context);