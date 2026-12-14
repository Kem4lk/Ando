# Ando's own classes are kept whole (services, receivers and anything looked up by name);
# R8 still optimises and shrinks the libraries, Compose above all.
-keep class com.ando.launcher.** { *; }
-dontwarn org.jetbrains.annotations.**
