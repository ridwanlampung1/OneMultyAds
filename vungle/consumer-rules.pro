# ==============================================================================
# OneMultyAds Liftoff Monetize (Vungle) Adapter Consumer ProGuard / R8 Rules
# Automatically merged into host apps using :vungle or :all.
# ==============================================================================

-keep class com.ridwanlampung1.onemultyads.vungle.** { *; }

-keep class com.vungle.ads.** { *; }
-dontwarn com.vungle.ads.**

-keep class com.google.ads.mediation.vungle.** { *; }
-dontwarn com.google.ads.mediation.vungle.**

-keep class com.iab.omid.library.vungle.** { *; }
-dontwarn com.iab.omid.library.vungle.**
