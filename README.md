# OneMultyAds

SDK iklan Android modular (AdMob Next-Gen + UMP GDPR + optional plugin adapter **Pangle** / **InMobi** / **Liftoff (Vungle)** / **All**) via JitPack.

Dengan arsitektur **Multi-Module JitPack**, kamu cukup memilih **1 baris dependency** sesuai jaringan iklan yang dibutuhkan aplikasi sehingga ukuran APK tetap ramping.

---

## Pilihan Varian Dependency (JitPack)

Ganti `<tag>` dengan tag rilis GitHub kamu (contoh: `v2.0.1`):

```kotlin
// Pilih SATU saja sesuai kebutuhan aplikasi:
implementation("com.github.ridwanlampung1.OneMultyAds:pangle:v2.0.1")  // AdMob + Pangle
implementation("com.github.ridwanlampung1.OneMultyAds:inmobi:v2.0.1")  // AdMob + InMobi
implementation("com.github.ridwanlampung1.OneMultyAds:vungle:v2.0.1")  // AdMob + Liftoff (Vungle)
implementation("com.github.ridwanlampung1.OneMultyAds:all:v2.0.1")     // AdMob + Pangle + InMobi + Liftoff (Vungle)
implementation("com.github.ridwanlampung1.OneMultyAds:core:v2.0.1")    // AdMob + UMP saja
```

| Varian | Isi SDK Transitif | Butuh Repo Pangle? |
|---|---|---|
| `core` | AdMob Next-Gen (`ads-mobile-sdk`), UMP, Ads Identifier | Tidak |
| `pangle` | `core` + Pangle SDK + Pangle Mediation | **Ya** |
| `inmobi` | `core` + InMobi SDK (`inmobi-ads-kotlin`) + InMobi Mediation | Tidak |
| `vungle` | `core` + Liftoff Monetize SDK (`vungle-ads`) + Vungle Mediation | Tidak |
| `all` | `core` + `pangle` + `inmobi` + `vungle` | **Ya** |

---

## Fitur Utama

- **Modular & Ramping**: Hanya mengunduh SDK jaringan iklan yang dipilih.
- **Auto-Discovery Adapter**: `AdNetworkRegistry` mendeteksi otomatis apakah modul `:pangle` / `:inmobi` / `:vungle` terpasang di classpath tanpa kode registrasi manual.
- **Auto Fallback (Main -> Backup)**: Mendukung pergantian otomatis antar jaringan (`ADMOB`, `PANGLE`, `INMOBI`, `VUNGLE` / alias `LIFTOFF`, atau `NONE`/`OFF`). Jika Remote Config meminta jaringan yang modulnya tidak terpasang, SDK tidak crash dan langsung fallback dengan aman.
- **GDPR / UMP Consent Helper**: `GdprHelper` siap pakai untuk `gatherConsent()`, `showPrivacyOptionsForm()`, dan `resetConsent()` (status consent juga diteruskan ke InMobi dan Liftoff/Vungle).
- **Deduplicated Safe Initializer**: `AdInitializer` mencegah inisialisasi ganda dengan safety timeout dan pre-init paralel untuk mediation.
- **Format Iklan Lengkap**:
  - `BannerAdHelper` (Adaptive Banner AdMob + Banner Pangle / InMobi / Vungle)
  - `InterstitialAdHelper` (Shared cache, expiry otomatis, cooldown retry, `showOrLoadAndShow()`)
  - `NativeAdHelper` (Support layout bawaan `Small` & `Medium` atau layout custom)
  - `NativeAdSlotPool` (Native Ad di `RecyclerView` dengan viewport lookahead)
- **Layout Native Bawaan**: `oma_layout_native_small` & `oma_layout_native_medium` dengan dukungan Light & Dark Mode.
- **Consumer ProGuard / R8 Rules**: Setiap modul membundel aturan `-keep` masing-masing dan digabung otomatis ke aplikasi host.

---

## Persyaratan

- `minSdk` minimal **24**
- Java **17**

---

## Instalasi via JitPack

### 1. Tambahkan Repository

**Kotlin DSL (`settings.gradle.kts`):**
```kotlin
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
        // Wajib HANYA jika memakai varian :pangle atau :all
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
        // Wajib HANYA jika memakai varian :pangle atau :all
        maven { url 'https://artifact.bytedance.com/repository/pangle' }
    }
}
```

### 2. Tambahkan Dependency di `app/build.gradle`

Kamu **tidak perlu** menambahkan dependency AdMob, Pangle, InMobi, Vungle, UMP, atau Mediation secara manual lagi!

**Kotlin DSL (`app/build.gradle.kts`):**
```kotlin
dependencies {
    // Pilih salah satu: pangle / inmobi / vungle / all / core
    implementation("com.github.ridwanlampung1.OneMultyAds:vungle:v2.0.1")
}
```

**Groovy (`app/build.gradle`):**
```groovy
dependencies {
    // Pilih salah satu: pangle / inmobi / vungle / all / core
    implementation 'com.github.ridwanlampung1.OneMultyAds:vungle:v2.0.1'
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
    selectMainAds = "ADMOB",          // "ADMOB", "PANGLE", "INMOBI", "VUNGLE" ("LIFTOFF"), "NONE", "OFF"
    selectBackupAds = "VUNGLE",       // "ADMOB", "PANGLE", "INMOBI", "VUNGLE" ("LIFTOFF"), "NONE", "OFF"
    admobAppId = "ca-app-pub-3940256099942544~3347511713", // Opsional jika sudah ada di Manifest
    admobBannerId = "ca-app-pub-3940256099942544/9214589741",
    admobInterId = "ca-app-pub-3940256099942544/1033173712",
    admobNativeId = "ca-app-pub-3940256099942544/2247696110",
    admobRewardId = "ca-app-pub-3940256099942544/5224354917",
    // Isi jika memakai varian :pangle atau :all
    pangleAppId = "8025677",
    pangleBannerId = "980099802",
    pangleInterId = "980088188",
    pangleNativeId = "980088216",
    pangleRewardId = "980088192",
    // Isi jika memakai varian :inmobi atau :all (Placement ID harus angka Long)
    inmobiAccountId = "your-inmobi-account-id",
    inmobiBannerId = "1700000000001",
    inmobiInterId = "1700000000002",
    inmobiNativeId = "1700000000003",
    inmobiRewardId = "1700000000004",
    // Isi jika memakai varian :vungle atau :all (Liftoff Monetize App ID & Placement Reference IDs)
    vungleAppId = "your-liftoff-app-id",
    vungleBannerId = "BANNER_PLACEMENT_ID",
    vungleInterId = "INTER_PLACEMENT_ID",
    vungleNativeId = "NATIVE_PLACEMENT_ID",
    vungleRewardId = "REWARD_PLACEMENT_ID",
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
          "select_backup_ads": "VUNGLE",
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
          "inmobi_account_id": "your-inmobi-account-id",
          "inmobi_ads_banner": "1700000000001",
          "inmobi_ads_intertitial": "1700000000002",
          "inmobi_ads_native": "1700000000003",
          "inmobi_ads_reward": "1700000000004",
          "vungle_app_id": "your-liftoff-app-id",
          "vungle_ads_banner": "BANNER_PLACEMENT_ID",
          "vungle_ads_intertitial": "INTER_PLACEMENT_ID",
          "vungle_ads_native": "NATIVE_PLACEMENT_ID",
          "vungle_ads_reward": "REWARD_PLACEMENT_ID",
          "native_ad_start_position": 3,
          "native_ad_interval": 15
        }
      ]
    }
""")

AdsConfig.updateFromAdsJson(json)
```

Alias key yang didukung otomatis:
- AdMob: `main_ads_inter`, `native_ad_start_index`
- Pangle: `pangle_ads_inter`
- InMobi: `inmobi_ads_account_id`, `inmobi_app_id`, `inmobi_banner`, `inmobi_ads_inter`, `inmobi_inter`, `inmobi_native`, `inmobi_reward`
- Liftoff (Vungle): nilai network `"LIFTOFF"` / `"LIFTOFF_VUNGLE"` / `"LIFTOFF_MONETIZE"` otomatis dinormalisasi ke `"VUNGLE"`, serta alias key `vungle_ads_app_id`, `liftoff_app_id`, `liftoff_ads_app_id`, `vungle_banner`, `liftoff_ads_banner`, `liftoff_banner`, `vungle_ads_inter`, `vungle_inter`, `liftoff_ads_intertitial`, `liftoff_ads_inter`, `liftoff_inter`, `vungle_native`, `liftoff_ads_native`, `liftoff_native`, `vungle_reward`, `liftoff_ads_reward`, `liftoff_reward`

---

## Cara Penggunaan

API di aplikasi host **tidak berubah**:

### 1. GDPR Consent (`GdprHelper`)

```kotlin
import com.ridwanlampung1.onemultyads.GdprHelper

val gdpr = GdprHelper.getInstance(this)
gdpr.gatherConsent(this) { error ->
    if (gdpr.canRequestAds) {
        // Lanjut inisialisasi & request iklan
    }
}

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

// Opsional: cek apakah modul adapter terpasang di build ini
val hasPangle = AdInitializer.isNetworkInstalled("PANGLE")
val hasInmobi = AdInitializer.isNetworkInstalled("INMOBI")
val hasVungle = AdInitializer.isNetworkInstalled("VUNGLE")
```

### 3. Banner Ad (`BannerAdHelper`)

```kotlin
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

### 4. Interstitial Ad (`InterstitialAdHelper`)

```kotlin
val interHelper = InterstitialAdHelper(this, this)

interHelper.loadSelectedAd(object : InterstitialAdCallback {
    override fun onAdLoaded() {}
})

if (interHelper.isAdReady) {
    interHelper.showAd(object : InterstitialAdCallback {
        override fun onAdDismissed() {}
    })
}

interHelper.showOrLoadAndShow(timeoutMs = 5000L, preloadNext = true) {
    // Dijamin dipanggil tepat satu kali di UI thread
}
```

### 5. Native Ad (`NativeAdHelper`)

```kotlin
val nativeHelper = NativeAdHelper(this, this)
nativeHelper.loadAd(callback = object : NativeAdCallback {
    override fun onAdLoaded(nativeAd: NativeAd?) {
        nativeHelper.showInSmallLayout(nativeAd, findViewById(R.id.nativeContainer))
        // atau nativeHelper.showInMediumLayout(nativeAd, findViewById(R.id.nativeContainer))
    }
})
```

### 6. Native Ad di RecyclerView (`NativeAdSlotPool`)

```kotlin
val adSlotPool = NativeAdSlotPool(
    context = activity,
    lookaheadContentCount = 2,
    onAdsChanged = { rebuildDisplayItems() },
)
```

Lihat contoh lengkap di [`app/src/main/java/com/ridwanlampung1/onemultyads/sample/MainActivity.kt`](app/src/main/java/com/ridwanlampung1/onemultyads/sample/MainActivity.kt) dan [`NativeFeedTestActivity.kt`](app/src/main/java/com/ridwanlampung1/onemultyads/sample/NativeFeedTestActivity.kt).

---

## ProGuard / R8

Tidak perlu menambahkan aturan ProGuard/R8 tambahan di aplikasi host. Setiap modul (`core`, `pangle`, `inmobi`, `vungle`) membundel aturan masing-masing lewat `consumer-rules.pro`.

---

## Verifikasi Release di JitPack

Setelah push tag (misal `v2.0.1`), cek status build di:

https://jitpack.io/#ridwanlampung1/OneMultyAds/v2.0.1

---

## Struktur Proyek

```
OneMultyAds/
├── core/          # Inti SDK + AdMob Next-Gen + UMP GDPR + SPI Registry
├── pangle/        # Adapter Pangle SDK + Pangle Mediation
├── inmobi/        # Adapter InMobi SDK + InMobi Mediation
├── vungle/        # Adapter Liftoff Monetize (Vungle) SDK + Vungle Mediation
├── all/           # Umbrella module (core + pangle + inmobi + vungle)
├── app/           # Aplikasi sample tester (memakai :all)
├── jitpack.yml    # Konfigurasi build OpenJDK 17 untuk JitPack
└── README.md
```
