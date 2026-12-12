-keep class com.gitplay.app.data.model.** { *; }
-keepattributes *Annotation*, InnerClasses
-dontwarn org.jetbrains.annotations.**

# Archive libraries (upload screen). They mention optional codecs and desktop-only classes that are not on Android.
-dontwarn org.apache.commons.compress.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.brotli.dec.**
-dontwarn org.objectweb.asm.**
-dontwarn org.slf4j.impl.**
-dontwarn javax.annotation.**
-dontwarn java.awt.**
-keep class net.lingala.zip4j.** { *; }
-keep class com.github.junrar.** { *; }
