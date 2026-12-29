# ==============================================================================
# OneMultyAds Consumer ProGuard / R8 Rules
# Automatically merged into host apps using this library.
# ==============================================================================

-keep class com.ridwanlampung1.onemultyads.** { *; }

# ==============================================================================
# Ads & Mediation (AdMob Next Gen, Pangle, UMP GDPR)
# ==============================================================================
-keep class com.google.ads.mediation.** { *; }
-keep class com.google.android.gms.ads.mediation.** { *; }
-keep class com.google.android.libraries.ads.mobile.sdk.nativead.** { *; }
-keep class com.google.android.libraries.ads.mobile.sdk.mediation.** { *; }
-keep class com.google.android.gms.ads.identifier.** { *; }
-keep class com.google.android.ump.** { *; }

-keep class com.bytedance.sdk.** { *; }
-keep class com.pgl.ssdk.** { *; }
-keep class com.bykv.vk.openvk.** { *; }
-keep class com.tiktok.** { *; }
-dontwarn com.bytedance.sdk.**
-dontwarn com.pgl.ssdk.**
-dontwarn com.bykv.vk.openvk.**
-dontwarn com.tiktok.**

# ==============================================================================
# AdMob Next-Gen Internal Gson Adapters
# ==============================================================================
-keep class com.google.android.libraries.ads.mobile.sdk.internal.** extends com.google.gson.TypeAdapter {
    <init>(...);
}
-keep class com.google.android.libraries.ads.mobile.sdk.internal.** implements com.google.gson.TypeAdapterFactory {
    <init>(...);
}
-keep class com.google.android.libraries.ads.mobile.sdk.internal.** implements com.google.gson.JsonSerializer {
    <init>(...);
}
-keep class com.google.android.libraries.ads.mobile.sdk.internal.** implements com.google.gson.JsonDeserializer {
    <init>(...);
}

# ==============================================================================
# Glide
# ==============================================================================
-keep public class * implements com.bumptech.glide.module.GlideModule
-keep class * extends com.bumptech.glide.module.AppGlideModule {
    <init>(...);
}
-keep public enum com.bumptech.glide.load.ImageHeaderParser$** {
    **[] $VALUES;
    public *;
}
-keep class com.bumptech.glide.load.data.ParcelFileDescriptorRewinder$InternalRewinder {
    *** rewind();
}
-dontwarn com.bumptech.glide.**
