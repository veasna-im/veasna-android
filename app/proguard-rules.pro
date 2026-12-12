# The engine is called through JNA: keep JNA and the generated bindings as they are.
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
-keep class im.veasna.core.** { *; }
-dontwarn java.awt.**
