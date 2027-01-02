package com.ridwanlampung1.onemultyads.inmobi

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
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.google.android.libraries.ads.mobile.sdk.nativead.MediaView
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdView
import com.inmobi.ads.AdMetaInfo
import com.inmobi.ads.InMobiAdRequestStatus
import com.inmobi.ads.InMobiBanner
import com.inmobi.ads.InMobiInterstitial
import com.inmobi.ads.InMobiNative
import com.inmobi.ads.listeners.BannerAdEventListener
import com.inmobi.ads.listeners.InterstitialAdEventListener
import com.inmobi.ads.listeners.NativeAdEventListener
import com.inmobi.media.ads.nativeAd.InMobiNativeViewData
import com.inmobi.sdk.InMobiSdk
import com.inmobi.sdk.SdkInitializationListener
import com.ridwanlampung1.onemultyads.AdNetworkUtils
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
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean

class InMobiAdNetworkProvider : AdNetworkProvider {

    override val networkName: String = "INMOBI"

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    override fun hasInitCredentials(): Boolean {
        return AdsConfig.INMOBI_ACCOUNT_ID.isNotBlank()
    }

    override fun isSdkInitialized(): Boolean {
        return runCatching { InMobiSdk.isSDKInitialized() }.getOrDefault(false)
    }

    override fun initialize(context: Context, onDone: (Boolean) -> Unit) {
        val appContext = context.applicationContext
        runOnMain {
            try {
                if (InMobiSdk.isSDKInitialized()) {
                    onDone(true)
                    return@runOnMain
                }

                val accountId = AdsConfig.INMOBI_ACCOUNT_ID.trim()
                if (accountId.isBlank()) {
                    Log.w(TAG, "InMobi Account ID kosong, lewati inisialisasi InMobi.")
                    onDone(false)
                    return@runOnMain
                }

                val logLevel = if (AdNetworkUtils.isHostAppDebuggable(appContext)) {
                    InMobiSdk.LogLevel.DEBUG
                } else {
                    InMobiSdk.LogLevel.NONE
                }
                InMobiSdk.setLogLevel(logLevel)

                val canRequestAds = runCatching {
                    GdprHelper.getInstance(appContext).canRequestAds
                }.getOrDefault(true)

                val consentObject = JSONObject().apply {
                    put(InMobiSdk.IM_GDPR_CONSENT_AVAILABLE, canRequestAds)
                }

                InMobiSdk.init(
                    appContext,
                    accountId,
                    consentObject,
                    object : SdkInitializationListener {
                        override fun onInitializationComplete(error: Error?) {
                            if (error != null) {
                                Log.e(TAG, "InMobi init failed: ${error.message}")
                                onDone(false)
                            } else {
                                Log.d(TAG, "InMobi SDK initialized successfully (Account ID: $accountId)")
                                onDone(true)
                            }
                        }
                    },
                )
            } catch (e: Exception) {
                Log.e(TAG, "InMobi init exception: ${e.message}", e)
                onDone(false)
            }
        }
    }

    override fun getBannerUnitId(): String = AdsConfig.INMOBI_ADS_BANNER

    override fun getInterstitialUnitId(): String = AdsConfig.INMOBI_ADS_INTER

    override fun getNativeUnitId(): String = AdsConfig.INMOBI_ADS_NATIVE

    override fun loadBanner(
        activity: Activity,
        adUnitId: String,
        isBackup: Boolean,
        listener: BannerLoadListener,
    ) {
        val placementId = AdPolicyHelper.resolveInMobiPlacementId(
            requestedPlacementId = adUnitId,
            backupPlacementId = AdsConfig.BACKUP_ADS_BANNER,
            defaultPlacementId = AdsConfig.INMOBI_ADS_BANNER,
        )

        if (placementId == null) {
            listener.onFailed("Invalid InMobi Banner Placement ID: $adUnitId")
            return
        }

        if (!isSdkInitialized()) {
            listener.onFailed("InMobi SDK is not initialized")
            return
        }

        runOnMain {
            try {
                val settled = AtomicBoolean(false)
                val density = activity.resources.displayMetrics.density
                val widthPx = (BANNER_WIDTH_DP * density).toInt()
                val heightPx = (BANNER_HEIGHT_DP * density).toInt()

                val banner = InMobiBanner(activity, placementId).apply {
                    layoutParams = ViewGroup.LayoutParams(widthPx, heightPx)
                    setEnableAutoRefresh(false)
                }

                banner.setListener(object : BannerAdEventListener() {
                    override fun onAdLoadSucceeded(ad: InMobiBanner, info: AdMetaInfo) {
                        if (settled.compareAndSet(false, true)) {
                            listener.onLoaded(
                                ad = object : LoadedBannerAd {
                                    override fun destroy() {
                                        runOnMain { runCatching { banner.destroy() } }
                                    }
                                },
                                bannerView = banner,
                            )
                        }
                    }

                    override fun onAdLoadFailed(ad: InMobiBanner, status: InMobiAdRequestStatus) {
                        if (settled.compareAndSet(false, true)) {
                            runCatching { banner.destroy() }
                            listener.onFailed("Code ${status.statusCode}: ${status.message}")
                        }
                    }

                    override fun onAdImpression(ad: InMobiBanner) {
                        listener.onImpression()
                    }

                    override fun onAdClicked(ad: InMobiBanner, params: Map<Any, Any>) {
                        listener.onClicked()
                    }
                })

                banner.load()
            } catch (e: Exception) {
                Log.e(TAG, "InMobi loadBanner exception: ${e.message}", e)
                listener.onFailed("InMobi banner exception: ${e.message}")
            }
        }
    }

    override fun loadInterstitial(
        context: Context,
        adUnitId: String,
        isBackup: Boolean,
        listener: InterstitialLoadListener,
    ) {
        val placementId = AdPolicyHelper.resolveInMobiPlacementId(
            requestedPlacementId = adUnitId,
            backupPlacementId = AdsConfig.BACKUP_ADS_INTER,
            defaultPlacementId = AdsConfig.INMOBI_ADS_INTER,
        )

        if (placementId == null) {
            listener.onFailed("Invalid InMobi Interstitial Placement ID: $adUnitId")
            return
        }

        if (!isSdkInitialized()) {
            listener.onFailed("InMobi SDK is not initialized")
            return
        }

        val appContext = context.applicationContext
        runOnMain {
            try {
                val loadSettled = AtomicBoolean(false)
                var activeCallback: InterstitialAdCallback? = null
                var dismissAction: (() -> Unit)? = null

                val eventListener = object : InterstitialAdEventListener() {
                    override fun onAdLoadSucceeded(ad: InMobiInterstitial, info: AdMetaInfo) {
                        if (loadSettled.compareAndSet(false, true)) {
                            Log.d(TAG, "InMobi Interstitial loaded (placement=$placementId, isBackup=$isBackup)")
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
                                                if (ad.isReady()) {
                                                    ad.show()
                                                } else {
                                                    callback?.onAdFailedToShow("InMobi interstitial not ready")
                                                    onDismissedOnce()
                                                }
                                            } catch (e: Exception) {
                                                Log.e(TAG, "Error showing InMobi interstitial: ${e.message}", e)
                                                callback?.onAdFailedToShow(e.message)
                                                onDismissedOnce()
                                            }
                                        }
                                    }
                                },
                            )
                        }
                    }

                    override fun onAdLoadFailed(ad: InMobiInterstitial, status: InMobiAdRequestStatus) {
                        if (loadSettled.compareAndSet(false, true)) {
                            listener.onFailed("Code ${status.statusCode}: ${status.message}")
                        }
                    }

                    override fun onAdDisplayed(ad: InMobiInterstitial, info: AdMetaInfo) {
                        activeCallback?.onAdShowed()
                    }

                    override fun onAdDisplayFailed(ad: InMobiInterstitial) {
                        activeCallback?.onAdFailedToShow("InMobi interstitial display failed")
                        dismissAction?.invoke()
                    }

                    override fun onAdClicked(ad: InMobiInterstitial, params: Map<Any, Any>) {
                        activeCallback?.onAdClicked()
                    }

                    override fun onAdDismissed(ad: InMobiInterstitial) {
                        dismissAction?.invoke()
                    }
                }

                val interstitial = InMobiInterstitial(appContext, placementId, eventListener)
                interstitial.load()
            } catch (e: Exception) {
                Log.e(TAG, "InMobi loadInterstitial exception: ${e.message}", e)
                listener.onFailed("InMobi interstitial exception: ${e.message}")
            }
        }
    }

    override fun loadNative(
        activity: Activity,
        adUnitId: String,
        isBackup: Boolean,
        listener: NativeLoadListener,
    ) {
        val placementId = AdPolicyHelper.resolveInMobiPlacementId(
            requestedPlacementId = adUnitId,
            backupPlacementId = AdsConfig.BACKUP_ADS_NATIVE,
            defaultPlacementId = AdsConfig.INMOBI_ADS_NATIVE,
        )

        if (placementId == null) {
            listener.onFailed("Invalid InMobi Native Placement ID: $adUnitId")
            return
        }

        if (!isSdkInitialized()) {
            listener.onFailed("InMobi SDK is not initialized")
            return
        }

        Log.d(TAG, "Loading InMobi Native Ad with Placement ID: $placementId (isBackup=$isBackup)")

        runOnMain {
            try {
                val loadSettled = AtomicBoolean(false)
                var activeCallback: NativeAdCallback? = null

                val eventListener = object : NativeAdEventListener() {
                    override fun onAdLoadSucceeded(ad: InMobiNative, info: AdMetaInfo) {
                        if (loadSettled.compareAndSet(false, true)) {
                            listener.onLoaded(
                                InMobiLoadedNativeAd(
                                    ad = ad,
                                    onCallbackAttached = { cb -> activeCallback = cb },
                                    runOnMain = ::runOnMain,
                                ),
                            )
                        }
                    }

                    override fun onAdLoadFailed(ad: InMobiNative, status: InMobiAdRequestStatus) {
                        if (loadSettled.compareAndSet(false, true)) {
                            runCatching { ad.destroy() }
                            listener.onFailed("Code ${status.statusCode}: ${status.message}")
                        }
                    }

                    override fun onAdImpression(ad: InMobiNative) {
                        runOnMain { activeCallback?.onAdImpression() }
                    }

                    override fun onAdClicked(ad: InMobiNative) {
                        runOnMain { activeCallback?.onAdClicked() }
                    }
                }

                val nativeAd = InMobiNative(activity, placementId, eventListener)
                nativeAd.load()
            } catch (e: Exception) {
                Log.e(TAG, "InMobi loadNative exception: ${e.message}", e)
                listener.onFailed("InMobi native exception: ${e.message}")
            }
        }
    }

    private class InMobiLoadedNativeAd(
        private val ad: InMobiNative,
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

            val viewDataBuilder = InMobiNativeViewData.Builder(adView)

            headlineView?.let {
                val title = ad.getAdTitle()
                it.text = title.orEmpty()
                it.visibility = if (title.isNullOrEmpty()) View.GONE else View.VISIBLE
                viewDataBuilder.setTitleView(it)
            }

            bodyView?.let {
                val description = ad.getAdDescription()
                if (description.isNullOrEmpty()) {
                    it.visibility = View.GONE
                } else {
                    it.visibility = View.VISIBLE
                    it.text = description
                    viewDataBuilder.setDescriptionView(it)
                }
            }

            callToActionView?.let {
                val cta = ad.getCtaText()
                if (cta.isNullOrEmpty()) {
                    it.visibility = View.GONE
                } else {
                    it.visibility = View.VISIBLE
                    it.text = cta
                    viewDataBuilder.setCTAView(it)
                }
            }

            iconView?.let { img ->
                val iconUrl = ad.getAdIcon()?.url
                if (!iconUrl.isNullOrEmpty()) {
                    img.visibility = View.VISIBLE
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        Glide.with(img.context)
                            .load(iconUrl)
                            .diskCacheStrategy(DiskCacheStrategy.DATA)
                            .into(img)
                    }
                    viewDataBuilder.setIconView(img)
                } else {
                    img.visibility = View.GONE
                }
            }

            mediaView?.let { container ->
                val inmobiMediaView = ad.getMediaView()
                if (inmobiMediaView != null) {
                    (inmobiMediaView.parent as? ViewGroup)?.removeView(inmobiMediaView)
                    container.removeAllViews()
                    container.addView(
                        inmobiMediaView,
                        ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        ),
                    )
                    container.visibility = View.VISIBLE
                } else {
                    container.visibility = View.GONE
                }
            }

            runCatching { ad.registerViewForTracking(viewDataBuilder.build()) }
            adView.requestLayout()
            adView.invalidate()
        }

        override fun destroy() {
            onCallbackAttached(null)
            runOnMain {
                runCatching { ad.unTrackViews() }
                runCatching { ad.destroy() }
            }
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
        const val TAG = "InMobiProvider"
        const val BANNER_WIDTH_DP = 320
        const val BANNER_HEIGHT_DP = 50
    }
}
