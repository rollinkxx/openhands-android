# R8 / ProGuard rules for OpenHands Android.
# Compose and AndroidX ship their own consumer rules; these keep app entry points.

-keep class dev.rollinkxx.openhands.MainActivity { *; }
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-dontwarn kotlinx.coroutines.**
