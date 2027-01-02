package com.ridwanlampung1.onemultyads.sample

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAd
import com.ridwanlampung1.onemultyads.AdInitializer
import com.ridwanlampung1.onemultyads.AdsConfig
import com.ridwanlampung1.onemultyads.BannerAdCallback
import com.ridwanlampung1.onemultyads.BannerAdHelper
import com.ridwanlampung1.onemultyads.GdprHelper
import com.ridwanlampung1.onemultyads.InterstitialAdCallback
import com.ridwanlampung1.onemultyads.InterstitialAdHelper
import com.ridwanlampung1.onemultyads.NativeAdCallback
import com.ridwanlampung1.onemultyads.NativeAdHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var tvActiveConfig: TextView
    private lateinit var tvLog: TextView
    private lateinit var bannerContainer: FrameLayout
    private lateinit var nativeContainer: FrameLayout

    private var bannerAdHelper: BannerAdHelper? = null
    private var interstitialAdHelper: InterstitialAdHelper? = null
    private var nativeAdHelper: NativeAdHelper? = null

    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.rootMain)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        // Official Google AdMob & Pangle Test IDs + InMobi placeholders
        AdsConfig.configure(
            selectMainAds = "ADMOB",
            selectBackupAds = "PANGLE",
            admobAppId = "ca-app-pub-3940256099942544~3347511713",
            admobBannerId = "ca-app-pub-3940256099942544/9214589741",
            admobInterId = "ca-app-pub-3940256099942544/1033173712",
            admobNativeId = "ca-app-pub-3940256099942544/2247696110",
            pangleAppId = "8025677",
            pangleBannerId = "980099802",
            pangleInterId = "980088188",
            pangleNativeId = "980088216",
            // Official InMobi documentation reference sample IDs
            // (For live test fills on your device, enable Test Mode in InMobi Publisher Dashboard with your own IDs)
            inmobiAccountId = "4028cb8b2c3a0b45012c406824e800ba",
            inmobiBannerId = "1467162141987",
            inmobiInterId = "1468078426600",
            inmobiNativeId = "1471550843415",
            // Liftoff Monetize (Vungle) SDK 7 has no universal public test IDs.
            // Replace with your Liftoff App ID & Placement Reference IDs and enable Test Mode in dashboard.
            vungleAppId = "APP_ID_DARI_DASHBOARD_LIFTOFF",
            vungleBannerId = "BANNER_PLACEMENT_REF_ID",
            vungleInterId = "INTERSTITIAL_PLACEMENT_REF_ID",
            vungleNativeId = "NATIVE_PLACEMENT_REF_ID",
            nativeAdStartPosition = 3,
            nativeAdInterval = 5,
            debugMode = true,
        )

        tvActiveConfig = findViewById(R.id.tvActiveConfig)
        tvLog = findViewById(R.id.tvLog)
        bannerContainer = findViewById(R.id.bannerContainer)
        nativeContainer = findViewById(R.id.nativeContainer)

        bannerAdHelper = BannerAdHelper(this, this)
        interstitialAdHelper = InterstitialAdHelper(this, this)
        nativeAdHelper = NativeAdHelper(this, this)

        updateConfigLabel()
        log(
            "Ready! Installed -> " +
                "ADMOB=${AdInitializer.isNetworkInstalled("ADMOB")}, " +
                "PANGLE=${AdInitializer.isNetworkInstalled("PANGLE")}, " +
                "INMOBI=${AdInitializer.isNetworkInstalled("INMOBI")}, " +
                "VUNGLE=${AdInitializer.isNetworkInstalled("VUNGLE")}"
        )

        // Network Mode Selectors
        findViewById<View>(R.id.btnModeAdmobPangle).setOnClickListener { setMode("ADMOB", "PANGLE") }
        findViewById<View>(R.id.btnModePangleAdmob).setOnClickListener { setMode("PANGLE", "ADMOB") }
        findViewById<View>(R.id.btnModeAdmobOnly).setOnClickListener { setMode("ADMOB", "NONE") }
        findViewById<View>(R.id.btnModePangleOnly).setOnClickListener { setMode("PANGLE", "NONE") }
        findViewById<View>(R.id.btnModeAdmobInmobi).setOnClickListener { setMode("ADMOB", "INMOBI") }
        findViewById<View>(R.id.btnModeInmobiAdmob).setOnClickListener { setMode("INMOBI", "ADMOB") }
        findViewById<View>(R.id.btnModeInmobiOnly).setOnClickListener { setMode("INMOBI", "NONE") }
        findViewById<View>(R.id.btnModeAdmobVungle).setOnClickListener { setMode("ADMOB", "VUNGLE") }
        findViewById<View>(R.id.btnModeVungleAdmob).setOnClickListener { setMode("VUNGLE", "ADMOB") }
        findViewById<View>(R.id.btnModeVungleOnly).setOnClickListener { setMode("VUNGLE", "NONE") }
        findViewById<View>(R.id.btnModeOff).setOnClickListener { setMode("NONE", "NONE") }

        // GDPR & Init
        findViewById<View>(R.id.btnGatherConsent).setOnClickListener {
            log("GDPR: gatherConsent() started...")
            GdprHelper.getInstance(this).gatherConsent(this) { error ->
                val gdpr = GdprHelper.getInstance(this)
                if (error != null) {
                    log("GDPR error: ${error.message} | canRequestAds=${gdpr.canRequestAds}")
                } else {
                    log("GDPR done | canRequestAds=${gdpr.canRequestAds}, privacyRequired=${gdpr.isPrivacyOptionsRequired}")
                }
            }
        }

        findViewById<View>(R.id.btnPrivacyOptions).setOnClickListener {
            log("GDPR: showPrivacyOptionsForm()...")
            GdprHelper.getInstance(this).showPrivacyOptionsForm(this) { error ->
                log(if (error != null) "Privacy form error: ${error.message}" else "Privacy form dismissed.")
            }
        }

        findViewById<View>(R.id.btnResetConsent).setOnClickListener {
            GdprHelper.getInstance(this).resetConsent()
            log("GDPR consent reset.")
        }

        findViewById<View>(R.id.btnInitAds).setOnClickListener {
            log("Init: AdInitializer.initSelectedAds(${AdsConfig.SELECT_MAIN_ADS}, ${AdsConfig.SELECT_BACKUP_ADS})...")
            AdInitializer.initSelectedAds(this) {
                log(
                    "Init complete | " +
                        "ADMOB=${AdInitializer.isInitialized("ADMOB")}, " +
                        "PANGLE=${AdInitializer.isInitialized("PANGLE")}, " +
                        "INMOBI=${AdInitializer.isInitialized("INMOBI")}, " +
                        "VUNGLE=${AdInitializer.isInitialized("VUNGLE")}"
                )
            }
        }

        // Banner
        findViewById<View>(R.id.btnLoadBanner).setOnClickListener {
            log("Banner: loading...")
            bannerAdHelper?.loadBanner(
                container = bannerContainer,
                callback = object : BannerAdCallback {
                    override fun onAdLoaded() {
                        log("Banner loaded from ${bannerAdHelper?.loadedAdNetwork}")
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        log("Banner failed: ${error.code} - ${error.message}")
                    }

                    override fun onAdImpression() {
                        log("Banner impression")
                    }

                    override fun onAdClicked() {
                        log("Banner clicked")
                    }
                }
            )
        }

        findViewById<View>(R.id.btnDestroyBanner).setOnClickListener {
            bannerAdHelper?.destroyAd()
            bannerContainer.removeAllViews()
            log("Banner destroyed.")
        }

        // Interstitial
        findViewById<View>(R.id.btnLoadInter).setOnClickListener {
            log("Interstitial: loading...")
            interstitialAdHelper?.loadSelectedAd(object : InterstitialAdCallback {
                override fun onAdLoaded() {
                    log("Interstitial loaded from ${interstitialAdHelper?.loadedAdNetwork}")
                }

                override fun onAdFailedToLoad(error: String?) {
                    log("Interstitial failed to load: $error")
                }
            })
        }

        findViewById<View>(R.id.btnShowInter).setOnClickListener {
            val shown = interstitialAdHelper?.showAd(object : InterstitialAdCallback {
                override fun onAdShowed() = log("Interstitial showed")
                override fun onAdClicked() = log("Interstitial clicked")
                override fun onAdDismissed() = log("Interstitial dismissed")
                override fun onAdFailedToShow(error: String?) = log("Interstitial failed to show: $error")
            }) ?: false
            if (!shown) {
                log("Interstitial not ready yet.")
            }
        }

        findViewById<View>(R.id.btnShowOrLoadInter).setOnClickListener {
            log("Interstitial: showOrLoadAndShow(5000ms)...")
            interstitialAdHelper?.showOrLoadAndShow(timeoutMs = 5000L) {
                log("Interstitial showOrLoadAndShow completed.")
            }
        }

        // Native
        findViewById<View>(R.id.btnLoadNativeSmall).setOnClickListener { loadNative(useMedium = false) }
        findViewById<View>(R.id.btnLoadNativeMedium).setOnClickListener { loadNative(useMedium = true) }

        findViewById<View>(R.id.btnOpenNativeFeed).setOnClickListener {
            startActivity(Intent(this, NativeFeedTestActivity::class.java))
        }

        findViewById<View>(R.id.btnClearLog).setOnClickListener {
            tvLog.text = ""
        }
    }

    private fun setMode(main: String, backup: String) {
        AdsConfig.configure(selectMainAds = main, selectBackupAds = backup)
        InterstitialAdHelper.clearAllCachedAds()
        updateConfigLabel()
        log("Mode changed -> Main=$main, Backup=$backup (configVersion=${AdsConfig.adsConfigVersion})")
    }

    private fun updateConfigLabel() {
        tvActiveConfig.text = "Main: ${AdsConfig.SELECT_MAIN_ADS} | Backup: ${AdsConfig.SELECT_BACKUP_ADS}"
    }

    private fun loadNative(useMedium: Boolean) {
        val sizeLabel = if (useMedium) "Medium" else "Small"
        log("Native ($sizeLabel): loading...")
        nativeAdHelper?.destroyAd()
        val helper = NativeAdHelper(this, this)
        nativeAdHelper = helper

        helper.loadAd(
            callback = object : NativeAdCallback {
                override fun onAdLoaded(nativeAd: NativeAd?) {
                    log("Native ($sizeLabel) loaded from ${helper.loadedAdNetwork}")
                    if (useMedium) {
                        helper.showInMediumLayout(nativeAd, nativeContainer)
                    } else {
                        helper.showInSmallLayout(nativeAd, nativeContainer)
                    }
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    log("Native ($sizeLabel) failed: ${error.code} - ${error.message}")
                    nativeContainer.removeAllViews()
                }

                override fun onAdImpression() = log("Native ($sizeLabel) impression")
                override fun onAdClicked() = log("Native ($sizeLabel) clicked")
            }
        )
    }

    private fun log(message: String) {
        runOnUiThread {
            val timestamp = timeFormat.format(Date())
            val line = "[$timestamp] $message\n"
            tvLog.append(line)
        }
    }
}
