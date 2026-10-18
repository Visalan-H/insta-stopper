# kotlinx.serialization: keep generated serializers for the snapshot classes.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class dev.visalan.instastopper.snapshot.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class dev.visalan.instastopper.snapshot.**$$serializer { *; }

# Manifest-declared service. AGP keeps it already; this documents the intent.
-keep class dev.visalan.instastopper.service.InstagramAccessibilityService
