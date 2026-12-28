# The model runner's native code looks these classes up by name.
-keep class ai.onnxruntime.** { *; }

# ML Kit creates its parts by reflection. Without this, reading a bill fails in release builds only.
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
