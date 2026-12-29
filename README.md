# OneMultyAds

SDK iklan Android siap pakai (AdMob Next-Gen + Pangle + Mediation Bidding/Waterfall + UMP GDPR) dalam satu dependency JitPack.

Dengan **OneMultyAds**, setiap membuat aplikasi baru kamu tidak perlu lagi menyalin folder `iklan` atau menambahkan dependency AdMob, Pangle, UMP, Mediation, dan aturan ProGuard/R8 satu per satu.

## Fitur Utama

- **All-in-One Transitive SDK**: Sudah menyertakan Google Mobile Ads Next-Gen SDK (`ads-mobile-sdk`), Google UMP (`user-messaging-platform`), Google Ads Identifier (`play-services-ads-identifier`), Pangle SDK (`pag-sdk`), dan Pangle Mediation (`com.google.ads.mediation:pangle` tanpa konflik legacy `play-services-ads`).
- **Auto Fallback (Main -> Backup)**: Mendukung pergantian otomatis dari jaringan utama ke jaringan backup (`ADMOB` -> `PANGLE`, `PANGLE` -> `ADMOB`, single network, atau `NONE`/`OFF`).
- **GDPR / UMP Consent Helper**: `GdprHelper` siap pakai untuk `gatherConsent()`, `showPrivacyOptionsForm()`, dan `resetConsent()`.
- **Deduplicated Safe Initializer**: `AdInitializer` mencegah inisialisasi ganda dengan safety timeout.
- **Format Iklan Lengkap**:
  - `BannerAdHelper` (Adaptive Banner AdMob + Banner Pangle)
  - `InterstitialAdHelper` (Shared cache, expiry otomatis, cooldown retry, `showOrLoadAndShow()`)
  - `NativeAdHelper` (Support layout bawaan `Small` & `Medium` atau layout custom)
  - `NativeAdSlotPool` (Native Ad di `RecyclerView` dengan viewport lookahead)
- **Layout Native Bawaan**: `oma_layout_native_small` & `oma_layout_native_medium` dengan dukungan Light & Dark Mode.
- **Consumer ProGuard / R8 Rules**: Semua aturan `-keep` sudah dibundel di dalam library dan otomatis digabung ke aplikasi host.

---

## Persyaratan

- `minSdk` minimal **24**
- Java **17**

---

## Instalasi via JitPack

### 1. Tambahkan Repository

> **Penting:** Repository `artifact.bytedance.com/repository/pangle` tetap wajib ada di `settings.gradle` aplikasi agar Gradle bisa mengunduh artifact Pangle SDK yang dibawa secara transitif oleh OneMultyAds.

**Kotlin DSL (`settings.gradle.kts`):**
```kotlin
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
        maven { url = uri("https://artifact.bytedance.com/repository/pangle") }
    }
}
```

**Groovy (`settings.gradle`):**
```groovy
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url 'https://jitpack.io' }
        maven { url 'https://artifact.bytedance.com/repository/pangle' }
    }
}
```

### 2. Tambahkan Dependency di `app/build.gradle`

Kamu **tidak perlu** menambahkan dependency AdMob, Pangle, UMP, atau Mediation secara manual lagi!

**Kotlin DSL (`app/build.gradle.kts`):**
```kotlin
dependencies {
    implementation("com.github.ridwanlampung1:OneMultyAds:Anggur")
}
```

**Groovy (`app/build.gradle`):**
```groovy
dependencies {
    implementation 'com.github.ridwanlampung1:OneMultyAds:Anggur'
}
```

---

## Konfigurasi `AndroidManifest.xml`

Tambahkan `APPLICATION_ID` AdMob di dalam tag `<application>` aplikasi host:

```xml
<application ...>
    <meta-data
        android:name="com.google.android.gms.ads.APPLICATION_ID"
        android:value="ca-app-pub-xxxxxxxxxxxxxxxx~yyyyyyyyyy" />
</application>
```

---

## Konfigurasi ID Iklan (`AdsConfig`)

Panggil `AdsConfig.configure(...)` di `Application` atau `Activity` awal sebelum memuat iklan:

```kotlin
import com.ridwanlampung1.onemultyads.AdsConfig

AdsConfig.configure(
    selectMainAds = "ADMOB",          // "ADMOB", "PANGLE", "NONE", "OFF"
    selectBackupAds = "PANGLE",       // "ADMOB", "PANGLE", "NONE", "OFF"
    admobAppId = "ca-app-pub-3940256099942544~3347511713", // Opsional jika sudah ada di Manifest
    admobBannerId = "ca-app-pub-3940256099942544/9214589741",
    admobInterId = "ca-app-pub-3940256099942544/1033173712",
    admobNativeId = "ca-app-pub-3940256099942544/2247696110",
    admobRewardId = "ca-app-pub-3940256099942544/5224354917",
    pangleAppId = "8025677",
    pangleBannerId = "980099802",
    pangleInterId = "980088188",
    pangleNativeId = "980088216",
    pangleRewardId = "980088192",
    nativeAdStartPosition = 3,
    nativeAdInterval = 15,
    debugMode = false,
)
```

### Update dari JSON Remote Config

`AdsConfig.updateFromAdsJson(jsonObject)` mendukung objek datar maupun wrapper `"Ads": [{ ... }]`:

```kotlin
val json = JSONObject("""
    {
      "Ads": [
        {
          "select_main_ads": "ADMOB",
          "select_backup_ads": "PANGLE",
          "admob_app_id": "ca-app-pub-xxx~yyy",
          "main_ads_banner": "ca-app-pub-xxx/111",
          "main_ads_intertitial": "ca-app-pub-xxx/222",
          "main_ads_native": "ca-app-pub-xxx/333",
          "main_ads_reward": "ca-app-pub-xxx/444",
          "pangle_ads_app_id": "8025677",
          "pangle_ads_banner": "980099802",
          "pangle_ads_intertitial": "980088188",
          "pangle_ads_native": "980088216",
          "pangle_ads_reward": "980088192",
          "native_ad_start_position": 3,
          "native_ad_interval": 15
        }
      ]
    }
""")

AdsConfig.updateFromAdsJson(json)
```

*(Alias key `main_ads_inter`, `pangle_ads_inter`, dan `native_ad_start_index` juga didukung otomatis.)*

---

## Cara Penggunaan

### 1. GDPR Consent (`GdprHelper`)

```kotlin
import com.ridwanlampung1.onemultyads.GdprHelper

val gdpr = GdprHelper.getInstance(this)
gdpr.gatherConsent(this) { error ->
    if (gdpr.canRequestAds) {
        // Lanjut inisialisasi & request iklan
    }
}

// Tampilkan tombol Privacy Options di halaman Settings jika diperlukan:
if (gdpr.isPrivacyOptionsRequired) {
    gdpr.showPrivacyOptionsForm(this) { }
}
```

### 2. Inisialisasi SDK (`AdInitializer`)

```kotlin
import com.ridwanlampung1.onemultyads.AdInitializer

AdInitializer.initSelectedAds(this) {
    // Jaringan utama & backup siap digunakan
}
```

### 3. Banner Ad (`BannerAdHelper`)

```kotlin
import com.ridwanlampung1.onemultyads.BannerAdCallback
import com.ridwanlampung1.onemultyads.BannerAdHelper
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError

val bannerHelper = BannerAdHelper(this, this)
bannerHelper.loadBanner(
    container = findViewById(R.id.bannerContainer),
    callback = object : BannerAdCallback {
        override fun onAdLoaded() {
            // Network aktif: bannerHelper.loadedAdNetwork
        }
        override fun onAdFailedToLoad(error: LoadAdError) {}
        override fun onAdImpression() {}
        override fun onAdClicked() {}
    }
)
```

*(Lifecycle observer otomatis membersihkan iklan saat Activity dihancurkan.)*

### 4. Interstitial Ad (`InterstitialAdHelper`)

```kotlin
import com.ridwanlampung1.onemultyads.InterstitialAdCallback
import com.ridwanlampung1.onemultyads.InterstitialAdHelper

val interHelper = InterstitialAdHelper(this, this)

// Opsi A: Preload lalu tampilkan
interHelper.loadSelectedAd(object : InterstitialAdCallback {
    override fun onAdLoaded() {
        // siap ditampilkan
    }
})

// Saat ingin menampilkan:
if (interHelper.isAdReady) {
    interHelper.showAd(object : InterstitialAdCallback {
        override fun onAdDismissed() {
            // Lanjutkan aksi / pindah halaman
        }
    })
}

// Opsi B: Tampilkan jika siap, atau load lalu tampilkan dengan batas timeout
interHelper.showOrLoadAndShow(timeoutMs = 5000L, preloadNext = true) {
    // Dijamin dipanggil tepat satu kali di UI thread
}
```

### 5. Native Ad (`NativeAdHelper`)

**Menggunakan layout bawaan (Small atau Medium):**
```kotlin
import com.ridwanlampung1.onemultyads.NativeAdCallback
import com.ridwanlampung1.onemultyads.NativeAdHelper
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAd

val nativeHelper = NativeAdHelper(this, this)
nativeHelper.loadAd(callback = object : NativeAdCallback {
    override fun onAdLoaded(nativeAd: NativeAd?) {
        // Pilih salah satu:
        nativeHelper.showInSmallLayout(nativeAd, findViewById(R.id.nativeContainer))
        // atau:
        // nativeHelper.showInMediumLayout(nativeAd, findViewById(R.id.nativeContainer))
    }
})
```

**Menggunakan layout custom:**
```kotlin
nativeHelper.populateNativeAdView(
    nativeAd = nativeAd,
    adView = customNativeAdView,
    headlineView = tvHeadline,
    bodyView = tvBody,
    callToActionView = btnCta,
    iconView = ivIcon,
    mediaView = customMediaView, // null jika tidak pakai MediaView
)
```

### 6. Native Ad di RecyclerView (`NativeAdSlotPool`)

```kotlin
import com.ridwanlampung1.onemultyads.FeedItemWithAds
import com.ridwanlampung1.onemultyads.NativeAdSlotPool
import com.ridwanlampung1.onemultyads.computeContentIndexForDisplayPosition
import com.ridwanlampung1.onemultyads.mergeContentWithLoadedAds

val adSlotPool = NativeAdSlotPool(
    context = activity,
    lookaheadContentCount = 2,
    onAdsChanged = { rebuildDisplayItems() },
)

// Gabungkan data konten dengan slot iklan yang sudah berhasil dimuat:
val displayItems: List<FeedItemWithAds<MyItem>> = mergeContentWithLoadedAds(
    items = contentList,
    loadedSlotIndices = adSlotPool.getLoadedSlotIndices(),
    adsEnabled = true,
    startPosition = AdsConfig.NATIVE_AD_START_POSITION,
    interval = AdsConfig.NATIVE_AD_INTERVAL,
)

// Saat onBindViewHolder konten:
val contentIndex = computeContentIndexForDisplayPosition(displayItems, position)
if (contentIndex >= 0) {
    adSlotPool.onContentBound(contentIndex, contentList.size)
}

// Jangan lupa panggil saat Activity/Fragment dihancurkan:
adSlotPool.destroyAll()
```

Lihat contoh implementasi lengkap di [`app/src/main/java/com/ridwanlampung1/onemultyads/sample/MainActivity.kt`](app/src/main/java/com/ridwanlampung1/onemultyads/sample/MainActivity.kt) dan [`NativeFeedTestActivity.kt`](app/src/main/java/com/ridwanlampung1/onemultyads/sample/NativeFeedTestActivity.kt).

---

## ProGuard / R8

Tidak perlu menambahkan aturan ProGuard/R8 tambahan di aplikasi host. Semua aturan yang dibutuhkan untuk OneMultyAds, AdMob Next-Gen, Gson adapters, Mediation, UMP, Pangle, dan Glide sudah dibundel di `onemultyads/consumer-rules.pro`.

---

## Verifikasi Release di JitPack

Setelah push tag `Anggur`, cek status build di:

https://jitpack.io/#ridwanlampung1/OneMultyAds/Anggur

---

## Struktur Proyek

```
OneMultyAds/
├── onemultyads/   # Modul Android Library yang dipublish ke JitPack
├── app/           # Aplikasi sample tester (hanya bergantung ke :onemultyads)
├── jitpack.yml    # Konfigurasi build OpenJDK 17 untuk JitPack
└── README.md
```
