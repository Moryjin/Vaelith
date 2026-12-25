-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

-keep,includedescriptorclasses class com.moryjin.moriyumi.core.model.**$$serializer { *; }
-keepclassmembers class com.moryjin.moriyumi.core.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.moryjin.moriyumi.core.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.moryjin.moriyumi.core.data.**$$serializer { *; }
-keepclassmembers class com.moryjin.moriyumi.core.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.moryjin.moriyumi.core.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.moryjin.moriyumi.core.data.VaelithPackageManifest { *; }
-keep class com.moryjin.moriyumi.core.data.VaelithNotePayload { *; }
-keep class androidx.room.** { *; }
-keep class com.moryjin.moriyumi.core.database.** { *; }
-keep class com.moryjin.moriyumi.core.model.** { *; }

# PDFBox-Android optional JPEG-2000 & crypto references
-dontwarn com.gemalto.jp2.**
-dontwarn org.bouncycastle.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-keep class com.tom_roush.pdfbox.** { *; }

# Stage 3P (P3-09): Strip verbose/debug/info logs from transitive libraries in release & benchmark builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
