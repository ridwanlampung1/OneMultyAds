# ==============================================================================
# OneMultyAds InMobi Adapter Consumer ProGuard / R8 Rules
# Automatically merged into host apps using :inmobi or :all.
# ==============================================================================

-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod

-keep class com.ridwanlampung1.onemultyads.inmobi.** { *; }

-keep class com.inmobi.** { *; }
-dontwarn com.inmobi.**

-keep class com.google.ads.mediation.inmobi.** { *; }
-dontwarn com.google.ads.mediation.inmobi.**

-keep class com.iab.** { *; }
-dontwarn com.iab.**

-keep class com.squareup.picasso.** { *; }
-dontwarn com.squareup.picasso.**
