package com.ridwanlampung1.onemultyads.vungle

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import com.google.android.libraries.ads.mobile.sdk.nativead.MediaView
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdView
import com.ridwanlampung1.onemultyads.AdPolicyHelper
import com.ridwanlampung1.onemultyads.AdsConfig
import com.ridwanlampung1.onemultyads.GdprHelper
import com.ridwanlampung1.onemultyads.InterstitialAdCallback
import com.ridwanlampung1.onemultyads.NativeAdCallback
import com.ridwanlampung1.onemultyads.spi.AdNetworkProvider
import com.ridwanlampung1.onemultyads.spi.BannerLoadListener
import com.ridwanlampung1.onemultyads.spi.InterstitialLoadListener
import com.ridwanlampung1.onemultyads.spi.LoadedBannerAd
import com.ridwanlampung1.onemultyads.spi.LoadedInterstitialAd
import com.ridwanlampung1.onemultyads.spi.LoadedNativeAdContent
import com.ridwanlampung1.onemultyads.spi.NativeLoadListener
import com.vungle.ads.AdConfig
import com.vungle.ads.BannerAdListener
import com.vungle.ads.BaseAd
import com.vungle.ads.InitializationListener
import com.vungle.ads.InterstitialAd
import com.vungle.ads.InterstitialAdListener
import com.vungle.ads.NativeAd
import com.vungle.ads.NativeAdListener
import com.vungle.ads.VungleAdSize
import com.vungle.ads.VungleAds
import com.vungle.ads.VungleBannerView
import com.vungle.ads.VungleError
import com.vungle.ads.VunglePrivacySettings
import com.vungle.ads.internal.ui.view.MediaView as VungleMediaView
import java.util.concurrent.atomic.AtomicBoolean

class VungleAdNetworkProvider : AdNetworkProvider {

    override val networkName: String = "VUNGLE"

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    override fun hasInitCredentials(): Boolean {
        return AdsConfig.VUNGLE_APP_ID.isNotBlank()
    }

    override fun isSdkInitialized(): Boolean {
        return runCatching { VungleAds.isInitialized() }.getOrDefault(false)
    }

    override fun initialize(context: Context, onDone: (Boolean) -> Unit) {
        val appContext = context.applicationContext
        runOnMain {
            try {
                if (VungleAds.isInitialized()) {
                    onDone(true)
                    return@runOnMain
                }

                val appId = AdsConfig.VUNGLE_APP_ID.trim()
                if (appId.isBlank()) {
                    Log.w(TAG, "Liftoff/Vungle App ID kosong, lewati inisialisasi Vungle.")
                    onDone(false)
                    return@runOnMain
                }

                runCatching {
                    val canRequestAds = GdprHelper.getInstance(appContext).canRequestAds
                    VunglePrivacySettings.setGDPRStatus(canRequestAds, GDPR_CONSENT_VERSION)
                }

                VungleAds.init(
                    appContext,
                    appId,
                    object : InitializationListener {
                        override fun onSuccess() {
                            Log.d(TAG, "Liftoff/Vungle SDK initialized successfully (App ID: $appId)")
                            onDone(true)
                        }

                        override fun onError(vungleError: VungleError) {
                            Log.e(
                                TAG,
                                "Liftoff/Vungle init failed: code=${vungleError.code}, msg=${vungleError.errorMessage}",
                            )
                            onDone(false)
                        }
                    },
                )
            } catch (e: Exception) {
                Log.e(TAG, "Liftoff/Vungle init exception: ${e.message}", e)
                onDone(false)
            }
        }
    }

    override fun getBannerUnitId(): String = AdsConfig.VUNGLE_ADS_BANNER

    override fun getInterstitialUnitId(): String = AdsConfig.VUNGLE_ADS_INTER

    override fun getNativeUnitId(): String = AdsConfig.VUNGLE_ADS_NATIVE

    override fun loadBanner(
        activity: Activity,
        adUnitId: String,
        isBackup: Boolean,
        listener: BannerLoadListener,
    ) {
        val placementId = AdPolicyHelper.resolveVunglePlacementId(
            requestedPlacementId = adUnitId,
            backupPlacementId = AdsConfig.BACKUP_ADS_BANNER,
            defaultPlacementId = AdsConfig.VUNGLE_ADS_BANNER,
        )

        if (placementId.isBlank() || placementId.startsWith("ca-app-pub")) {
            listener.onFailed("Invalid Liftoff/Vungle Banner Placement ID: $placementId")
            return
        }

        if (!isSdkInitialized()) {
            listener.onFailed("Liftoff/Vungle SDK is not initialized")
            return
        }

        runOnMain {
            try {
                val settled = AtomicBoolean(false)
                val bannerView = VungleBannerView(activity, placementId, VungleAdSize.BANNER)

                bannerView.adListener = object : BannerAdListener {
                    override fun onAdLoaded(baseAd: BaseAd) {
                        if (settled.compareAndSet(false, true)) {
                            listener.onLoaded(
                                ad = object : LoadedBannerAd {
                                    override fun destroy() {
                                        runOnMain { runCatching { bannerView.finishAd() } }
                                    }
                                },
                                bannerView = bannerView,
                            )
                        }
                    }

                    override fun onAdStart(baseAd: BaseAd) {}

                    override fun onAdImpression(baseAd: BaseAd) {
                        listener.onImpression()
                    }

                    override fun onAdEnd(baseAd: BaseAd) {}

                    override fun onAdClicked(baseAd: BaseAd) {
                        listener.onClicked()
                    }

                    override fun onAdLeftApplication(baseAd: BaseAd) {}

                    override fun onAdFailedToLoad(baseAd: BaseAd, adError: VungleError) {
                        if (settled.compareAndSet(false, true)) {
                            runCatching { bannerView.finishAd() }
                            listener.onFailed("Code ${adError.code}: ${adError.errorMessage}")
                        }
                    }

                    override fun onAdFailedToPlay(baseAd: BaseAd, adError: VungleError) {
                        Log.w(TAG, "Banner failed to play: ${adError.errorMessage}")
                    }
                }

                bannerView.load()
            } catch (e: Exception) {
                Log.e(TAG, "Liftoff/Vungle loadBanner exception: ${e.message}", e)
                listener.onFailed("Liftoff/Vungle banner exception: ${e.message}")
            }
        }
    }

    override fun loadInterstitial(
        context: Context,
        adUnitId: String,
        isBackup: Boolean,
        listener: InterstitialLoadListener,
    ) {
        val placementId = AdPolicyHelper.resolveVunglePlacementId(
            requestedPlacementId = adUnitId,
            backupPlacementId = AdsConfig.BACKUP_ADS_INTER,
            defaultPlacementId = AdsConfig.VUNGLE_ADS_INTER,
        )

        if (placementId.isBlank() || placementId.startsWith("ca-app-pub")) {
            listener.onFailed("Invalid Liftoff/Vungle Interstitial Placement ID: $placementId")
            return
        }

        if (!isSdkInitialized()) {
            listener.onFailed("Liftoff/Vungle SDK is not initialized")
            return
        }

        val appContext = context.applicationContext
        runOnMain {
            try {
                val loadSettled = AtomicBoolean(false)
                var activeCallback: InterstitialAdCallback? = null
                var dismissAction: (() -> Unit)? = null

                val interstitialAd = InterstitialAd(appContext, placementId, AdConfig())

                interstitialAd.adListener = object : InterstitialAdListener {
                    override fun onAdLoaded(baseAd: BaseAd) {
                        if (loadSettled.compareAndSet(false, true)) {
                            Log.d(
                                TAG,
                                "Liftoff/Vungle Interstitial loaded (placement=$placementId, isBackup=$isBackup)",
                            )
                            listener.onLoaded(
                                object : LoadedInterstitialAd {
                                    override fun show(
                                        activity: Activity,
                                        callback: InterstitialAdCallback?,
                                        onDismissedOnce: () -> Unit,
                                    ) {
                                        activeCallback = callback
                                        dismissAction = onDismissedOnce
                                        runOnMain {
                                            try {
                                                if (interstitialAd.canPlayAd()) {
                                                    interstitialAd.play(activity)
                                                } else {
                                                    callback?.onAdFailedToShow(
                                                        "Liftoff/Vungle interstitial not ready",
                                                    )
                                                    onDismissedOnce()
                                                }
                                            } catch (e: Exception) {
                                                Log.e(
                                                    TAG,
                                                    "Error showing Liftoff/Vungle interstitial: ${e.message}",
                                                    e,
                                                )
                                                callback?.onAdFailedToShow(e.message)
                                                onDismissedOnce()
                                            }
                                        }
                                    }
                                },
                            )
                        }
                    }

                    override fun onAdStart(baseAd: BaseAd) {
                        activeCallback?.onAdShowed()
                    }

                    override fun onAdImpression(baseAd: BaseAd) {}

                    override fun onAdEnd(baseAd: BaseAd) {
                        dismissAction?.invoke()
                    }

                    override fun onAdClicked(baseAd: BaseAd) {
                        activeCallback?.onAdClicked()
                    }

                    override fun onAdLeftApplication(baseAd: BaseAd) {}

                    override fun onAdFailedToLoad(baseAd: BaseAd, adError: VungleError) {
                        if (loadSettled.compareAndSet(false, true)) {
                            listener.onFailed("Code ${adError.code}: ${adError.errorMessage}")
                        }
                    }

                    override fun onAdFailedToPlay(baseAd: BaseAd, adError: VungleError) {
                        activeCallback?.onAdFailedToShow(adError.errorMessage)
                        dismissAction?.invoke()
                    }
                }

                interstitialAd.load()
            } catch (e: Exception) {
                Log.e(TAG, "Liftoff/Vungle loadInterstitial exception: ${e.message}", e)
                listener.onFailed("Liftoff/Vungle interstitial exception: ${e.message}")
            }
        }
    }

    override fun loadNative(
        activity: Activity,
        adUnitId: String,
        isBackup: Boolean,
        listener: NativeLoadListener,
    ) {
        val placementId = AdPolicyHelper.resolveVunglePlacementId(
            requestedPlacementId = adUnitId,
            backupPlacementId = AdsConfig.BACKUP_ADS_NATIVE,
            defaultPlacementId = AdsConfig.VUNGLE_ADS_NATIVE,
        )

        if (placementId.isBlank() || placementId.startsWith("ca-app-pub")) {
            listener.onFailed("Invalid Liftoff/Vungle Native Placement ID: $placementId")
            return
        }

        if (!isSdkInitialized()) {
            listener.onFailed("Liftoff/Vungle SDK is not initialized")
            return
        }

        Log.d(
            TAG,
            "Loading Liftoff/Vungle Native Ad with Placement ID: $placementId (isBackup=$isBackup)",
        )

        runOnMain {
            try {
                val loadSettled = AtomicBoolean(false)
                var activeCallback: NativeAdCallback? = null

                val nativeAd = NativeAd(activity, placementId)

                nativeAd.adListener = object : NativeAdListener {
                    override fun onAdLoaded(baseAd: BaseAd) {
                        if (loadSettled.compareAndSet(false, true)) {
                            listener.onLoaded(
                                VungleLoadedNativeAd(
                                    ad = nativeAd,
                                    onCallbackAttached = { cb -> activeCallback = cb },
                                    runOnMain = ::runOnMain,
                                ),
                            )
                        }
                    }

                    override fun onAdStart(baseAd: BaseAd) {}

                    override fun onAdImpression(baseAd: BaseAd) {
                        runOnMain { activeCallback?.onAdImpression() }
                    }

                    override fun onAdEnd(baseAd: BaseAd) {}

                    override fun onAdClicked(baseAd: BaseAd) {
                        runOnMain { activeCallback?.onAdClicked() }
                    }

                    override fun onAdLeftApplication(baseAd: BaseAd) {}

                    override fun onAdFailedToLoad(baseAd: BaseAd, adError: VungleError) {
                        if (loadSettled.compareAndSet(false, true)) {
                            runCatching { nativeAd.unregisterView() }
                            listener.onFailed("Code ${adError.code}: ${adError.errorMessage}")
                        }
                    }

                    override fun onAdFailedToPlay(baseAd: BaseAd, adError: VungleError) {
                        Log.w(TAG, "Native ad failed to play: ${adError.errorMessage}")
                    }
                }

                nativeAd.load()
            } catch (e: Exception) {
                Log.e(TAG, "Liftoff/Vungle loadNative exception: ${e.message}", e)
                listener.onFailed("Liftoff/Vungle native exception: ${e.message}")
            }
        }
    }

    private class VungleLoadedNativeAd(
        private val ad: NativeAd,
        private val onCallbackAttached: (NativeAdCallback?) -> Unit,
        private val runOnMain: (() -> Unit) -> Unit,
    ) : LoadedNativeAdContent {

        override fun bind(
            activity: Activity,
            adView: NativeAdView,
            headlineView: TextView?,
            bodyView: TextView?,
            callToActionView: Button?,
            iconView: ImageView?,
            mediaView: MediaView?,
            callback: NativeAdCallback?,
        ) {
            onCallbackAttached(callback)

            val clickableViews = mutableListOf<View>()

            headlineView?.let {
                val title = ad.getAdTitle()
                it.text = title
                it.visibility = if (title.isEmpty()) View.GONE else View.VISIBLE
                if (title.isNotEmpty()) clickableViews.add(it)
            }

            bodyView?.let {
                val body = ad.getAdBodyText()
                if (body.isEmpty()) {
                    it.visibility = View.GONE
                } else {
                    it.visibility = View.VISIBLE
                    it.text = body
                    clickableViews.add(it)
                }
            }

            callToActionView?.let {
                val cta = ad.getAdCallToActionText()
                if (cta.isEmpty()) {
                    it.visibility = View.GONE
                } else {
                    it.visibility = View.VISIBLE
                    it.text = cta
                    clickableViews.add(it)
                }
            }

            iconView?.let { img ->
                val hasIcon = ad.getAppIcon().isNotEmpty()
                img.visibility = if (hasIcon) View.VISIBLE else View.GONE
                if (hasIcon) clickableViews.add(img)
            }

            val vungleMediaView = VungleMediaView(activity)
            if (mediaView != null) {
                mediaView.removeAllViews()
                mediaView.addView(
                    vungleMediaView,
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    ),
                )
                mediaView.visibility = View.VISIBLE
                clickableViews.add(vungleMediaView)
            } else {
                vungleMediaView.visibility = View.GONE
                adView.addView(vungleMediaView, ViewGroup.LayoutParams(0, 0))
            }

            if (clickableViews.isEmpty()) {
                clickableViews.add(adView)
            }

            runCatching {
                ad.registerViewForInteraction(
                    adView,
                    vungleMediaView,
                    iconView,
                    clickableViews,
                )
            }
            adView.requestLayout()
            adView.invalidate()
        }

        override fun destroy() {
            onCallbackAttached(null)
            runOnMain { runCatching { ad.unregisterView() } }
        }
    }

    private fun runOnMain(action: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action()
        } else {
            mainHandler.post(action)
        }
    }

    private companion object {
        const val TAG = "VungleProvider"
        const val GDPR_CONSENT_VERSION = "1.0.0"
    }
}
