# sherpa-onnx's native code finds these Kotlin classes, their fields and their `native` methods by name through JNI.
# If R8 renamed or removed any of them, the release app would crash the moment the wake word or the voice check starts.
-keep class com.k2fsa.sherpa.onnx.** { *; }
-keepclasseswithmembernames class * { native <methods>; }
