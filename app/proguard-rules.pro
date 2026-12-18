# kotlinx.serialization: keep generated serializers for settings.
-keepclassmembers @kotlinx.serialization.Serializable class ** { *** Companion; *** serializer(...); }
-keep,includedescriptorclasses class dev.island.model.**$$serializer { *; }
-keepclassmembers class dev.island.model.** { kotlinx.serialization.KSerializer serializer(...); }
