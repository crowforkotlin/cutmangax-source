# 方法名等混淆指定配置
-obfuscationdictionary ../proguard-dict1.txt
# 类名混淆指定配置
-classobfuscationdictionary ../proguard-dict1.txt
# 包名混淆指定配置
-packageobfuscationdictionary ../proguard-dict1.txt
-keep class okio.** { *; }
# PasteMangaX
-keepclassmembers  class com.crow.mangax.model.resp.** { *; }
-keepclassmembers  class com.crow.module_anime.model.resp.** { *; }
-keepclassmembers  class com.crow.module_book.model.resp.** { *; }
-keepclassmembers  class com.crow.module_book.model** { *; }
-keepclassmembers  class com.crow.module_bookshelf.model.** { *; }
-keepclassmembers  class com.crow.module_discover.model.resp.** { *; }
-keepclassmembers  class com.crow.module_discover.model.bean.** { *; }
-keepclassmembers  class com.crow.module_home.model.** { *; }
-keepclassmembers  class com.crow.module_home.model.** { *; }
-keepclassmembers  class com.crow.module_main.model.entity.** { *; }
-keepclassmembers  class com.crow.module_main.model.resp.** { *; }
-keepclassmembers  class com.crow.module_mine.model.resp.** { *; }
-keepclassmembers  class com.crow.module_anime.model.resp.** { *; }
-keepclassmembers  class com.crow.module_anime.model.entity.** { *; }
-keepclassmembers  class com.crow.module_anime.model.req.** { *; }
-keepclassmembers class androidx.appcompat.widget.Toolbar {
    private android.widget.TextView mSubtitleTextView;
}
# PictureSelector (contains uCrop)
-keep class com.luck.picture.lib.** { *; }
-keep class com.luck.lib.camerax.** { *; }
-dontwarn com.yalantis.ucrop**
-keep class com.yalantis.ucrop** { *; }
-keep interface com.yalantis.ucrop** { *; }




#----------------------Android通用-----------------

## 避免混淆Android基本组件，下面是兼容性比较高的规则
#-keep public class * extends android.app.Activity
#-keep public class * extends android.app.Fragment
#-keep public class * extends android.app.Application
#-keep public class * extends android.app.Service
#-keep public class * extends android.content.BroadcastReceiver
#-keep public class * extends android.content.ContentProvider
#-keep public class * extends android.app.backup.BackupAgentHelper
#-keep public class * extends android.preference.Preference
#-keep public class * extends android.view.View
#
## 保留support下的所有类及其内部类
#-keep class android.support.** {*;}
#-keep interface android.support.** {*;}
#-keep public class * extends android.support.v4.**
#-keep public class * extends android.support.v7.**
#-keep public class * extends android.support.annotation.**
#-dontwarn android.support.**
#
## 保留androidx下的所有类及其内部类
#-keep class androidx.** {*;}
#-keep public class * extends androidx.**
#-keep interface androidx.** {*;}
#-keep class com.google.android.material.** {*;}
#-dontwarn androidx.**
#-dontwarn com.google.android.material.**
#-dontnote com.google.android.material.**
#
## 保持Activity中与View相关方法不被混淆
#-keepclassmembers class * extends android.app.Activity{
#        public void *(android.view.View);
#}
#
## 避免混淆所有native的方法,涉及到C、C++
#-keepclasseswithmembernames class * {
#        native <methods>;
#}

# 避免混淆自定义控件类的get/set方法和构造函数
-keep public class * extends android.view.View{
        *** get*();
        void set*(***);
        public <init>(android.content.Context);
        public <init>(android.content.Context,android.util.AttributeSet);
        public <init>(android.content.Context,android.util.AttributeSet,int);
}
-keepclasseswithmembers class * {
        public <init>(android.content.Context, android.util.AttributeSet);
        public <init>(android.content.Context, android.util.AttributeSet, int);
}

# 避免混淆枚举类
-keepclassmembers enum * {
        public static **[] values();
        public static ** valueOf(java.lang.String);
}

# 避免混淆序列化类
# 不混淆Parcelable和它的实现子类，还有Creator成员变量
-keep class * implements android.os.Parcelable {
        public static final android.os.Parcelable$Creator *;
}

# 不混淆Serializable和它的实现子类、其成员变量
-keep public class * implements java.io.Serializable {*;}
-keepclassmembers class * implements java.io.Serializable {
        static final long serialVersionUID;
        private static final java.io.ObjectStreamField[] serialPersistentFields;
        private void writeObject(java.io.ObjectOutputStream);
        private void readObject(java.io.ObjectInputStream);
        java.lang.Object writeReplace();
        java.lang.Object readResolve();
}

# 资源ID不被混淆
#-keep class **.R$* {*;}

# 回调函数事件不能混淆
#-keepclassmembers class * {
#        void *(**On*Event);
#        void *(**On*Listener);
#}

# 使用GSON、fastjson等框架时，所写的JSON对象类不混淆，否则无法将JSON解析成对应的对象
-keepclassmembers class * {
         public <init>(org.json.JSONObject);
}

#不混淆泛型
-keepattributes Signature

#避免混淆注解类
-dontwarn android.annotation.NonNull
-dontwarn android.annotation.Nullable
-dontwarn android.annotation.SuppressLint
-dontwarn android.annotation.TargetApi
-keepattributes *Annotation*

#避免混淆内部类
-keepattributes InnerClasses

#（可选）避免Log打印输出
-assumenosideeffects class android.util.Log {
        public static *** v(...);
        public static *** d(...);
        public static *** i(...);
        public static *** w(...);
        public static *** e(...);
}

#kotlin 相关
#-dontwarn kotlin.**
#-keep class kotlin.** { *; }
#-keep interface kotlin.** { *; }
#-keepclassmembers class kotlin.Metadata {
#    public <methods>;
#}
-keep class kotlin.Metadata
#-keepclasseswithmembers @kotlin.Metadata class * { *; }
#-keepclassmembers class **.WhenMappings {
#    <fields>;
#}
#-assumenosideeffects class kotlin.jvm.internal.Intrinsics {
#    static void checkParameterIsNotNull(java.lang.Object, java.lang.String);
#}
#
#-keep class kotlinx.** { *; }
#-keep interface kotlinx.** { *; }
#-dontwarn kotlinx.**
#-dontnote kotlinx.serialization.*
#
#-keep class org.jetbrains.** { *; }
#-keep interface org.jetbrains.** { *; }
#-dontwarn org.jetbrains.**

#-keep class kotlinx.coroutines.**

# ==================glide start===================
-keep public class * implements com.bumptech.glide.module.GlideModule
-keep public class * extends com.bumptech.glide.module.AppGlideModule
-keep public enum com.bumptech.glide.load.ImageHeaderParser$** {
  **[] $VALUES;
  public *;
}
#glide如果你的API级别<=Android API 27 则需要添加
-dontwarn com.bumptech.glide.load.resource.bitmap.VideoDecoder
# for DexGuard only
#-keepresourcexmlelements manifest/application/meta-data@value=GlideModule
# ==================glide end=====================

# ==================okhttp start===================
#-dontwarn okhttp3.**
#-dontwarn okio.**
#-dontwarn javax.annotation.**
#-dontwarn org.conscrypt.**
# A resource is loaded with a relative path so the package of this class must be preserved.
#-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase
# Animal Sniffer compileOnly dependency to ensure APIs are compatible with older versions of Java.
#-dontwarn org.codehaus.mojo.animal_sniffer.*
# OkHttp platform used only on JVM and when Conscrypt dependency is available.
#-dontwarn okhttp3.internal.platform.ConscryptPlatform
# ==================okhttp end=====================

# ==================retrofit2 start===================
# Retain generic type information for use by reflection by converters and adapters.
-keepattributes Signature
# Retain service method parameters.
-keepclassmembernames,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}

# ==================retrofit2 end=====================

# ==================gson start=====================
-dontwarn com.google.gson.**
-keep class com.google.gson.**{*;}
-keep interface com.google.gson.**{*;}
-dontwarn sun.misc.**
-keepclassmembers,allowobfuscation class * {
  @com.google.gson.annotations.SerializedName <fields>;
}

#实体类单独配置
# ==================gson end=====================

# ==================eventbus start===================
#eventbus
-keepattributes *Annotation*
-keepclassmembers class * {
    @org.greenrobot.eventbus.Subscribe <methods>;
}
-keep enum org.greenrobot.eventbus.ThreadMode { *; }

# Only required if you use AsyncExecutor
-keepclassmembers class * extends org.greenrobot.eventbus.util.ThrowableFailureEvent {
    <init>(java.lang.Throwable);
}
# ==================eventbus end===================

# JSR 305 annotations are for embedding nullability information.
-dontwarn javax.annotation.**

# kotlinx.serialization 依赖编译器生成的 serializer()，R8 看不到这些引用，
# 必须显式保留；否则 release 包在解码时才抛 SerializationException: Serializer for class 'X' is not found。
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# 本项目所有 @Serializable 模型都带 @SerialName，名字映射写在生成的序列化器里，
# 因此只需要保留模型类本身与其 Companion。
-keep,includedescriptorclasses class com.crow.**$$serializer { *; }
-keepclassmembers class com.crow.** {
    *** Companion;
}
-keepclasseswithmembers class com.crow.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Retrofit does reflection on generic parameters. InnerClasses is required to use Signature and
# EnclosingMethod is required to use InnerClasses.
-keepattributes Signature, InnerClasses, EnclosingMethod

# Retrofit does reflection on method and parameter annotations.
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations

# Keep annotation default values (e.g., retrofit2.http.Field.encoded).
-keepattributes AnnotationDefault

# Retain service method parameters when optimizing.
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}

# Ignore annotation used for build tooling.
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement

# Ignore JSR 305 annotations for embedding nullability information.
-dontwarn javax.annotation.**

# Guarded by a NoClassDefFoundError try/catch and only used when on the classpath.
-dontwarn kotlin.Unit

# Top-level functions that can only be used by Kotlin.
-dontwarn retrofit2.KotlinExtensions
-dontwarn retrofit2.KotlinExtensions$*

# With R8 full mode, it sees no subtypes of Retrofit interfaces since they are created with a Proxy
# and replaces all potential values with null. Explicitly keeping the interfaces prevents this.
-if interface * { @retrofit2.http.* <methods>; }
-keep,allowobfuscation interface <1>

# Keep inherited services.
-if interface * { @retrofit2.http.* <methods>; }
-keep,allowobfuscation interface * extends <1>

# Keep generic signature of Call, Response (R8 full mode strips signatures from non-kept items).
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response

# With R8 full mode generic signatures are stripped for classes that are not
# kept. Suspend functions are wrapped in continuations where the type argument
# is used.
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
# ------------------------------------------------------------------
# Copy-manga request signing, added with the cutmangax rebuild.
# The signer is plain Kotlin crypto and must survive R8 unchanged.
-keep class com.crow.mangax.tools.digest.CopyMangaSigner { *; }
-keepclassmembers class com.crow.mangax.tools.digest.CopyMangaSigner { *; }

# ---------------- 反射实例化的类 ----------------
# res/navigation/*.xml 只按"类名字符串"引用 Fragment，Kotlin 代码里没有对它们的引用，
# R8 会把类名混淆甚至整类删除，表现为跳转时 ClassNotFoundException、页面白屏。
# 这条规则是运行期正确性的前提，不要为了减小体积去掉。
-keep public class * extends androidx.fragment.app.Fragment
-keep public class * extends androidx.fragment.app.DialogFragment