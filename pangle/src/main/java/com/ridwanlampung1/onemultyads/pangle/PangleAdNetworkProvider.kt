package com.ridwanlampung1.onemultyads.pangle

import android.app.Activity
import android.content.Context
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bytedance.sdk.openadsdk.api.banner.PAGBannerAd
import com.bytedance.sdk.openadsdk.api.banner.PAGBannerAdInteractionListener
import com.bytedance.sdk.openadsdk.api.banner.PAGBannerAdLoadListener
import com.bytedance.sdk.openadsdk.api.banner.PAGBannerRequest
import com.bytedance.sdk.openadsdk.api.banner.PAGBannerSize
import com.bytedance.sdk.openadsdk.api.init.PAGConfig
import com.bytedance.sdk.openadsdk.api.init.PAGSdk
import com.bytedance.sdk.openadsdk.api.interstitial.PAGInterstitialAd
import com.bytedance.sdk.openadsdk.api.interstitial.PAGInterstitialAdInteractionListener
import com.bytedance.sdk.openadsdk.api.interstitial.PAGInterstitialAdLoadListener
import com.bytedance.sdk.openadsdk.api.interstitial.PAGInterstitialRequest
import com.bytedance.sdk.openadsdk.api.nativeAd.PAGNativeAd
import com.bytedance.sdk.openadsdk.api.nativeAd.PAGNativeAdData
import com.bytedance.sdk.openadsdk.api.nativeAd.PAGNativeAdInteractionListener
import com.bytedance.sdk.openadsdk.api.nativeAd.PAGNativeAdLoadListener
import com.bytedance.sdk.openadsdk.api.nativeAd.PAGNativeRequest
import com.google.android.libraries.ads.mobile.sdk.nativead.MediaView
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdView
import com.ridwanlampung1.onemultyads.AdNetworkUtils
import com.ridwanlampung1.onemultyads.AdPolicyHelper
import com.ridwanlampung1.onemultyads.AdsConfig
import com.ridwanlampung1.onemultyads.InterstitialAdCallback
import com.ridwanlampung1.onemultyads.NativeAdCallback
import com.ridwanlampung1.onemultyads.spi.AdNetworkProvider
import com.ridwanlampung1.onemultyads.spi.BannerLoadListener
import com.ridwanlampung1.onemultyads.spi.InterstitialLoadListener
import com.ridwanlampung1.onemultyads.spi.LoadedBannerAd
import com.ridwanlampung1.onemultyads.spi.LoadedInterstitialAd
import com.ridwanlampung1.onemultyads.spi.LoadedNativeAdContent
import com.ridwanlampung1.onemultyads.spi.NativeLoadListener

class PangleAdNetworkProvider : AdNetworkProvider {

    override val networkName: String = "PANGLE"

    override fun hasInitCredentials(): Boolean {
        return AdsConfig.PANGLE_ADS_APP_ID.isNotBlank()
    }

    override fun isSdkInitialized(): Boolean {
        return runCatching { PAGSdk.isInitSuccess() }.getOrDefault(false)
    }

    override fun initialize(context: Context, onDone: (Boolean) -> Unit) {
        try {
            if (PAGSdk.isInitSuccess()) {
                onDone(true)
                return
            }

            val appId = AdsConfig.PANGLE_ADS_APP_ID.trim()
            if (appId.isBlank()) {
                Log.w(TAG, "Pangle App ID kosong, lewati inisialisasi Pangle.")
                onDone(false)
                return
            }

            val config = PAGConfig.Builder()
                .appId(appId)
                .debugLog(AdNetworkUtils.isHostAppDebuggable(context))
                .build()

            PAGSdk.init(context, config, object : PAGSdk.PAGInitCallback {
                override fun success() {
                    Log.d(TAG, "Pangle SDK initialized successfully (App ID: $appId)")
                    onDone(true)
                }

                override fun fail(code: Int, msg: String) {
                    Log.e(TAG, "Pangle init failed: code=$code, msg=$msg")
                    onDone(false)
                }
            })
        } catch (e: Exception) {
            Log.e(TAG, "Pangle init exception: ${e.message}", e)
            onDone(false)
        }
    }

    override fun getBannerUnitId(): String = AdsConfig.PANGLE_ADS_BANNER

    override fun getInterstitialUnitId(): String = AdsConfig.PANGLE_ADS_INTER

    override fun getNativeUnitId(): String = AdsConfig.PANGLE_ADS_NATIVE

    override fun loadBanner(
        activity: Activity,
        adUnitId: String,
        isBackup: Boolean,
        listener: BannerLoadListener,
    ) {
        val cleanSlotId = AdPolicyHelper.resolvePangleSlotId(
            requestedSlotId = adUnitId,
            backupSlotId = AdsConfig.BACKUP_ADS_BANNER,
            defaultSlotId = AdsConfig.PANGLE_ADS_BANNER,
        )

        if (cleanSlotId.isBlank() || cleanSlotId.startsWith("ca-app-pub")) {
            listener.onFailed("Invalid Pangle Slot ID: $cleanSlotId")
            return
        }

        val request = PAGBannerRequest(PAGBannerSize.BANNER_W_320_H_50)
        PAGBannerAd.loadAd(
            cleanSlotId,
            request,
            object : PAGBannerAdLoadListener {
                override fun onError(code: Int, message: String) {
                    listener.onFailed("Code $code: $message")
                }

                override fun onAdLoaded(pagBannerAd: PAGBannerAd) {
                    val bannerView = pagBannerAd.bannerView
                    if (bannerView == null) {
                        runCatching { pagBannerAd.destroy() }
                        listener.onFailed("Pangle bannerView is null")
                        return
                    }

                    pagBannerAd.setAdInteractionListener(object : PAGBannerAdInteractionListener {
                        override fun onAdShowed() {
                            listener.onImpression()
                        }

                        override fun onAdClicked() {
                            listener.onClicked()
                        }

                        override fun onAdDismissed() {}
                    })

                    listener.onLoaded(
                        ad = object : LoadedBannerAd {
                            override fun destroy() {
                                runCatching { pagBannerAd.destroy() }
                            }
                        },
                        bannerView = bannerView,
                    )
                }
            },
        )
    }

    override fun loadInterstitial(
        context: Context,
        adUnitId: String,
        isBackup: Boolean,
        listener: InterstitialLoadListener,
    ) {
        val cleanSlotId = AdPolicyHelper.resolvePangleSlotId(
            requestedSlotId = adUnitId,
            backupSlotId = AdsConfig.BACKUP_ADS_INTER,
            defaultSlotId = AdsConfig.PANGLE_ADS_INTER,
        )

        if (cleanSlotId.isBlank() || cleanSlotId.startsWith("ca-app-pub")) {
            listener.onFailed("Invalid Pangle Slot ID: $cleanSlotId")
            return
        }

        val request = PAGInterstitialRequest()
        PAGInterstitialAd.loadAd(
            cleanSlotId,
            request,
            object : PAGInterstitialAdLoadListener {
                override fun onError(code: Int, message: String) {
                    listener.onFailed("Code $code: $message")
                }

                override fun onAdLoaded(ad: PAGInterstitialAd) {
                    Log.d(TAG, "Pangle Interstitial loaded (slot=$cleanSlotId, isBackup=$isBackup)")
                    listener.onLoaded(
                        object : LoadedInterstitialAd {
                            override fun show(
                                activity: Activity,
                                callback: InterstitialAdCallback?,
                                onDismissedOnce: () -> Unit,
                            ) {
                                ad.setAdInteractionListener(object : PAGInterstitialAdInteractionListener {
                                    override fun onAdShowed() {
                                        callback?.onAdShowed()
                                    }

                                    override fun onAdClicked() {
                                        callback?.onAdClicked()
                                    }

                                    override fun onAdDismissed() {
                                        onDismissedOnce()
                                    }
                                })
                                try {
                                    ad.show(activity)
                                } catch (e: Exception) {
                                    Log.e(TAG, "Error showing Pangle interstitial: ${e.message}", e)
                                    callback?.onAdFailedToShow(e.message)
                                    onDismissedOnce()
                                }
                            }
                        },
                    )
                }
            },
        )
    }

    override fun loadNative(
        activity: Activity,
        adUnitId: String,
        isBackup: Boolean,
        listener: NativeLoadListener,
    ) {
        val targetSlotId = AdPolicyHelper.resolvePangleSlotId(
            requestedSlotId = adUnitId,
            backupSlotId = AdsConfig.BACKUP_ADS_NATIVE,
            defaultSlotId = AdsConfig.PANGLE_ADS_NATIVE,
        )

        if (targetSlotId.isBlank() || targetSlotId.startsWith("ca-app-pub")) {
            listener.onFailed("Invalid Pangle Slot ID: $targetSlotId")
            return
        }

        Log.d(TAG, "Loading Pangle Native Ad with Slot ID: $targetSlotId (isBackup=$isBackup)")

        val request = PAGNativeRequest()
        PAGNativeAd.loadAd(
            targetSlotId,
            request,
            object : PAGNativeAdLoadListener {
                override fun onError(code: Int, message: String) {
                    listener.onFailed("Code $code: $message")
                }

                override fun onAdLoaded(pagNativeAd: PAGNativeAd) {
                    listener.onLoaded(PangleLoadedNativeAd(pagNativeAd))
                }
            },
        )
    }

    private class PangleLoadedNativeAd(
        private val ad: PAGNativeAd,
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
            val adData: PAGNativeAdData = ad.nativeAdData ?: return
            val clickViews = mutableListOf<View>()
            val creativeViews = mutableListOf<View>()

            headlineView?.let {
                it.text = adData.title ?: ""
                it.visibility = if (adData.title.isNullOrEmpty()) View.GONE else View.VISIBLE
                clickViews.add(it)
            }

            bodyView?.let {
                if (adData.description.isNullOrEmpty()) {
                    it.visibility = View.GONE
                } else {
                    it.visibility = View.VISIBLE
                    it.text = adData.description
                    clickViews.add(it)
                }
            }

            callToActionView?.let {
                val ctaText = adData.buttonText
                if (ctaText.isNullOrEmpty()) {
                    it.visibility = View.GONE
                } else {
                    it.visibility = View.VISIBLE
                    it.text = ctaText
                    creativeViews.add(it)
                    clickViews.add(it)
                }
            }

            iconView?.let { img ->
                val iconItem = adData.icon
                if (iconItem != null && !iconItem.imageUrl.isNullOrEmpty()) {
                    img.visibility = View.VISIBLE
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        Glide.with(img.context)
                            .load(iconItem.imageUrl)
                            .diskCacheStrategy(DiskCacheStrategy.DATA)
                            .into(img)
                    }
                    clickViews.add(img)
                } else {
                    img.visibility = View.GONE
                }
            }

            mediaView?.let { container ->
                val pangleMediaView = adData.mediaView
                if (pangleMediaView != null) {
                    (pangleMediaView.parent as? ViewGroup)?.removeView(pangleMediaView)
                    container.removeAllViews()
                    container.addView(
                        pangleMediaView,
                        ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        ),
                    )
                    container.visibility = View.VISIBLE
                    creativeViews.add(pangleMediaView)
                } else {
                    container.visibility = View.GONE
                }
            }

            if (clickViews.isEmpty()) {
                clickViews.add(adView)
            }

            ad.registerViewForInteraction(
                adView,
                clickViews,
                creativeViews,
                null,
                object : PAGNativeAdInteractionListener {
                    override fun onAdShowed() {
                        activity.runOnUiThread { callback?.onAdImpression() }
                    }

                    override fun onAdClicked() {
                        activity.runOnUiThread { callback?.onAdClicked() }
                    }

                    override fun onAdDismissed() {}
                },
            )
            adView.requestLayout()
            adView.invalidate()
        }
    }

    private companion object {
        const val TAG = "PangleProvider"
    }
}
