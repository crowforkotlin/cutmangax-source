#include <jni.h>
#include "include/Base64Util.h"

extern "C" {
#include "include/DigestSignature.h"
}

//私钥
std::string str_private_key = "YPom3N5xk2lPrRrs7ACP8/BgTlgQtsCz3aKAy3KgDg9yg6NmKEzo+z2+I71khT4qcP+NkD21n6kgkN44oxSWvihznWZf+Ym4dceuR1i5heQS1SAk0xfaEV8xwRXkVNfsRbtSx/exkg+Rkps+KQ4fuWRbmSgI3fBaUIbbLqZc/muewvxGKoqHLpRG/CEXoqWW+43MYEsS7+WWjEtRWpOXhEJXgSOuVTFhFoZqa4YlxvpGuT0YRuc6Xg314XEkwicPAON7WSy+zUhLycm7bfZdi7ghdnEAd0h2o184yV75K4/V6DW+l0bchFcBfeTp7dnjak5MHSXKieJLM7I3mtBOSmcKWO1JPySSZJ3vzfIkGtmf9jOcp+MlfPOH6XndtGme2oCxyfPR9OVq+MKzjMS+b0y4P8JxhhPSU+mrxTbHR1Cc9GMhaAX1xIxlwsn5+OWEb4uAEWpHrF3fSQee+leY5LBObHgYRY81M21eDzDtZ2pHxKmYjxK+OHps/yVxGUAcVEXYYLRNxaAuIDc25p4Gsz7kgYm2XPwRu3O/U0/yMrgij8YwqJD1Sewm+QXrZ0kfK0N5w+45qYnkRUpIfeQVMRFIQyW/+DKgkiZXv179c+55VwBynkAA3m09+WVak12Z3/TYUZ5O+uZ68oiCIVt4UklxNijFkyjDSsixkOIc7IM1Z5MkMBSfJxn5pZrPr+aVf+XG5XcGsVnG7VRI+1IRKuEXlxJJ3IKNwHlyYeh+DavzBFGWv0IOhY8agHYqDkjWgbIk7muMOLNRjdCkYn7NnCMzy+QtGyAw1gD4IlHUF+PA94JK5vyEODBQcZ6joumTkBB9G/YQ5A149qdv6QlONDDF/zt077X7OjOcSsM0xXCePVPGfp0rXxulpGxczsx9e58bX9SBDjcyxcAyI1qCo1t7w15f36TTvEhWjfIZXKomDl19WZSzrW56+x4AY/m7xBM7EF1pQeGkUzNZ4FCQybDgU/ERn8xaFFpxkGc5/r6CU4YaMSgEBuFwUtHZFBxJTKiPbO1rCocX7FZjXtvCObWL+HNKR9xPXwfmTpitgI2/9d07989+hp+OuIcpWeftn8TJIXkKnRpsLNzqySQHlrdmuoSaYTtrQZiZUiILBasv/iRFA4ef7RqYtRox5VO1";

extern "C" JNIEXPORT jstring JNICALL
Java_com_crow_mangax_tools_digest_Digest_getDigestA(JNIEnv *env, jobject instance, jobject context) {
    // Anti-tamper comparison removed for the rebuilt client: see
    // patch_digest_native.py. A rebuilt APK can never satisfy the hardcoded
    // signature hash and classes.dex CRC, and the abort here is a deliberate
    // null-pointer write, so keeping it would kill the process on startup.
    return env->NewStringUTF(str_private_key.c_str());
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_crow_mangax_tools_digest_Digest_getDigestB(JNIEnv *env, jobject instance, jobject context) {
    std::string _aes_key = Base64Util::base64_decodestring(base_aes_key);
    // Anti-tamper comparison removed for the rebuilt client: see
    // patch_digest_native.py. A rebuilt APK can never satisfy the hardcoded
    // signature hash and classes.dex CRC, and the abort here is a deliberate
    // null-pointer write, so keeping it would kill the process on startup.
    return env->NewStringUTF(_aes_key.c_str());
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_crow_mangax_tools_digest_Digest_isDigest(JNIEnv *env, jobject instance, jobject context) {
    // Anti-tamper comparison removed for the rebuilt client: see
    // patch_digest_native.py. A rebuilt APK can never satisfy the hardcoded
    // signature hash and classes.dex CRC, and the abort here is a deliberate
    // null-pointer write, so keeping it would kill the process on startup.
    // The package and signature are checked in Kotlin instead, where a mismatch
    // disables the remote update/notice decryption path without killing the app.
    return JNI_TRUE;
}