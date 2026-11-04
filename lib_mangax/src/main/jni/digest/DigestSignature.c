#include <string.h>
#include <jni.h>
#include "include/DigestSignature.h"

jint check_signature(JNIEnv *env, jobject thiz, jobject context, int sign) {

    //Context的类
    jclass context_clazz = (*env)->GetObjectClass(env, context);

    // 得到 getPackageManager 方法的 ID
    jmethodID methodID_getPackageManager = (*env)->GetMethodID(env, context_clazz, "getPackageManager", "()Landroid/content/pm/PackageManager;");

    // 获得PackageManager对象
    jobject packageManager = (*env)->CallObjectMethod(env, context, methodID_getPackageManager);

    // 获得 PackageManager 类
    jclass pm_clazz = (*env)->GetObjectClass(env, packageManager);

    // 得到 getPackageInfo 方法的 ID
    jmethodID methodID_pm = (*env)->GetMethodID(env, pm_clazz, "getPackageInfo", "(Ljava/lang/String;I)Landroid/content/pm/PackageInfo;");

	// 得到 getPackageName 方法的 ID
    jmethodID methodID_pack = (*env)->GetMethodID(env, context_clazz, "getPackageName", "()Ljava/lang/String;");

    // 获得当前应用的包名
    jstring application_package = (*env)->CallObjectMethod(env, context, methodID_pack);

    const char *package_name = (*env)->GetStringUTFChars(env, application_package, 0);

    // 获得PackageInfo
    jobject packageInfo = (*env)->CallObjectMethod(env, packageManager, methodID_pm, application_package, 64);

    jclass packageinfo_clazz = (*env)->GetObjectClass(env, packageInfo);

    jfieldID fieldID_signatures = (*env)->GetFieldID(env, packageinfo_clazz, "signatures", "[Landroid/content/pm/Signature;");

    jobjectArray signature_arr = (jobjectArray) (*env)->GetObjectField(env, packageInfo, fieldID_signatures);

    //Signature数组中取出第一个元素
    jobject signature = (*env)->GetObjectArrayElement(env, signature_arr, 0);

    //读signature的hashcode
    jclass signature_clazz = (*env)->GetObjectClass(env, signature);

    jmethodID methodID_hashcode = (*env)->GetMethodID(env, signature_clazz, "hashCode", "()I");

    jint hashCode = (*env)->CallIntMethod(env, signature, methodID_hashcode);

//     LOGE("packageName: %s \t hashcode : %d \t app sign is : %d", package_name, hashCode, sign);

    if (strcmp(package_name, app_packageName) != 0) { return -1; }
    if (hashCode != sign) { return -2; }
    return 1;
}

jlong getCrc(JNIEnv *env, jobject thiz, jobject context) {
    // 获取Context类
    jclass contextClass = (*env)->GetObjectClass(env, context);

    // 获取getPackageCodePath方法的ID
    jmethodID getPackageCodePathMethod = (*env)->GetMethodID(env, contextClass, "getPackageCodePath", "()Ljava/lang/String;");

    // 调用getPackageCodePath方法
    jstring packageCodePath = (jstring)(*env)->CallObjectMethod(env, context, getPackageCodePathMethod);

    // 获取ZipFile类
    jclass zipFileClass = (*env)->FindClass(env, "java/util/zip/ZipFile");

    // 获取ZipFile构造函数的ID
    jmethodID zipFileConstructor = (*env)->GetMethodID(env, zipFileClass, "<init>", "(Ljava/lang/String;)V");

    // 创建ZipFile对象
    jobject zipFile = (*env)->NewObject(env, zipFileClass, zipFileConstructor, packageCodePath);

    // 获取getEntry方法的ID
    jmethodID getEntryMethod = (*env)->GetMethodID(env, zipFileClass, "getEntry", "(Ljava/lang/String;)Ljava/util/zip/ZipEntry;");

    // 创建一个表示"classes.dex"的jstring
    jstring classesDex = (*env)->NewStringUTF(env, "classes.dex");

    // 调用getEntry方法
    jobject zipEntry = (*env)->CallObjectMethod(env, zipFile, getEntryMethod, classesDex);

    // 获取ZipEntry类
    jclass zipEntryClass = (*env)->FindClass(env, "java/util/zip/ZipEntry");

    // 获取getCrc方法的ID
    jmethodID getCrcMethod = (*env)->GetMethodID(env, zipEntryClass, "getCrc", "()J");

    // 调用getCrc方法
    jlong crc = (*env)->CallLongMethod(env, zipEntry, getCrcMethod);

    // 返回CRC32
    return crc;
}