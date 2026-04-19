# Keep model classes that are serialized by Firebase / kotlinx-serialization
-keep class com.arnote.app.data.model.** { *; }

# Kotlinx Serialization
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
-keep,includedescriptorclasses class com.arnote.app.**$$serializer { *; }
-keepclasseswithmembers class com.arnote.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# ARCore
-keep class com.google.ar.core.** { *; }

# SceneView
-keep class io.github.sceneview.** { *; }
