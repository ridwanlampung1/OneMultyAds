# ==============================================================================
# OneMultyAds Pangle Adapter Consumer ProGuard / R8 Rules
# Automatically merged into host apps using :pangle or :all.
# ==============================================================================

-keep class com.ridwanlampung1.onemultyads.pangle.** { *; }

-keep class com.bytedance.sdk.** { *; }
-keep class com.pgl.ssdk.** { *; }
-keep class com.bykv.vk.openvk.** { *; }
-keep class com.tiktok.** { *; }
-dontwarn com.bytedance.sdk.**
-dontwarn com.pgl.ssdk.**
-dontwarn com.bykv.vk.openvk.**
-dontwarn com.tiktok.**
