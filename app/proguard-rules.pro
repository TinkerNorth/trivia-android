# Trivia Android: R8/ProGuard rules.
#
# R8 is enabled on release (isMinifyEnabled = true, with resource shrinking).
# Everything not kept here is renamed or removed, so each block below names
# the code that reaches its classes by name.

# Preserve line numbers in stack traces shipped via crash reports.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ── kotlinx.serialization ───────────────────────────────────────────────────
# The Gradle plugin generates serializer classes that R8 doesn't see referenced
# directly. The plugin ships consumer rules but they only cover the runtime;
# our @Serializable model classes still need keep clauses so the generated
# `$serializer` companions resolve at runtime.
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault

-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
    *** Companion;
}

-keepclassmembers @kotlinx.serialization.Serializable class * {
    static **$* *;
}

-keepclasseswithmembers class **$$serializer {
    static **$$serializer INSTANCE;
}

# ── LiteRT ──────────────────────────────────────────────────────────────────
# The interpreter's native layer looks its Java classes, fields and methods up
# by name, and TensorFlowLite finds the interpreter factory by reflection, so
# none of them may be renamed or stripped. A minified build cuts portraits out
# on the device with this rule. The package is a few dozen small classes, so it
# stays whole rather than narrowed to what one device happened to exercise.
-keep class org.tensorflow.lite.** { *; }
