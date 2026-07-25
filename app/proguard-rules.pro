# ─────────────────────────────────────────────────────────────────────────────
# Granulab ProGuard Rules
# ─────────────────────────────────────────────────────────────────────────────

# Keep JNI native methods (AudioEngine bridge)
-keepclasseswithmembernames class * {
    native <methods>;
}

# Keep the NativeAudioEngine class referenced from C++ via JNI
-keep class com.granulab.synth.NativeAudioEngine { *; }

# Keep Compose runtime metadata
-keep class androidx.compose.** { *; }
-dontwarn androidx.compose.**

# Keep data classes used for JSON serialization (presets)
-keep class com.granulab.synth.ui.SynthPreset { *; }
-keep class com.granulab.synth.ui.FxEffect { *; }
-keep class com.granulab.synth.ui.VoiceLane { *; }
-keep class com.granulab.synth.ui.components.EnvelopePoint { *; }

# Keep enum values (used by valueOf in deserialization)
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Oboe native library
-keep class com.google.oboe.** { *; }

# Remove logging in release
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
