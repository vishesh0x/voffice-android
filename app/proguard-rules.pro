# Native (Rust) core: reached through JNA (the UniFFI bindings load libdocuments_ffi.so and call it by name).
-keep class com.sun.jna.** { *; }
-keep class documents.core.** { *; }
-dontwarn com.sun.jna.**
-dontwarn java.awt.**

# ML Kit text recognition. An earlier release build threw "NullPointerException: Attempt to read from field ... on a null
# object reference" inside the recognizer's process step: R8 (full mode, the AGP default) had changed ML Kit's internal classes,
# which ML Kit finds by reflection (component registrars named in its manifest) and from its native code. Google ships these
# classes already obfuscated, so R8 must not change them again. ui/Ocr.kt also catches every failure, so a scan still saves.
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_** { *; }
-keep class com.google.android.gms.common.** { *; }
-keep class com.google.android.gms.tasks.** { *; }
-keep class com.google.android.odml.** { *; }
-keep class com.google.firebase.components.** { *; }
-keep class com.google.android.datatransport.** { *; }
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**
-dontwarn com.google.android.odml.**

# Keep line numbers in crash reports from release builds.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
