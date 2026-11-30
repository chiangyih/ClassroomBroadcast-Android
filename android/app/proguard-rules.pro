# Keep kotlinx.serialization generated serializers and protocol data classes
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class tw.edu.hhvs.classroombroadcast.sender.protocol.**$$serializer { *; }
-keepclassmembers class tw.edu.hhvs.classroombroadcast.sender.protocol.** {
    *** Companion;
}
-keepclasseswithmembers class tw.edu.hhvs.classroombroadcast.sender.protocol.** {
    kotlinx.serialization.KSerializer serializer(...);
}
