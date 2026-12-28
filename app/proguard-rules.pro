# Keep kotlinx.serialization generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.gitdive.app.**$$serializer { *; }
-keepclassmembers class com.gitdive.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.gitdive.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room entities / database
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Markwon
-keep class io.noties.markwon.** { *; }
-dontwarn io.noties.markwon.**
