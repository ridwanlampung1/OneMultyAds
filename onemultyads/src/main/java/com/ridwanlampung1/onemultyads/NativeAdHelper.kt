package com.ridwanlampung1.onemultyads

import android.app.Activity
import android.os.Looper
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bytedance.sdk.openadsdk.api.nativeAd.PAGNativeAd
import com.bytedance.sdk.openadsdk.api.nativeAd.PAGNativeAdData
import com.bytedance.sdk.openadsdk.api.nativeAd.PAGNativeAdInteractionListener
import com.bytedance.sdk.openadsdk.api.nativeAd.PAGNativeAdLoadListener
import com.bytedance.sdk.openadsdk.api.nativeAd.PAGNativeRequest
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError
import com.google.android.libraries.ads.mobile.sdk.nativead.MediaView
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAd
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdEventCallback
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdLoader
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdLoaderCallback
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdRequest
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdView

interface NativeAdCallback {
    fun onAdLoaded(nativeAd: NativeAd?) {}
    fun onAdFailedToLoad(error: LoadAdError) {}
    fun onAdClicked() {}
    fun onAdImpression() {}
}

class NativeAdHelper(
    private val activity: Activity,
    private val lifecycleOwner: LifecycleOwner
) : DefaultLifecycleObserver {

    private val TAG = "NativeAdHelper"

    private var admobNativeAd: NativeAd? = null
    private var pangleNativeAd: PAGNativeAd? = null

    private var loadedNetwork: String? = null
    private var currentCallback: NativeAdCallback? = null

    val loadedAdNetwork: String?
        get() = loadedNetwork

    @Volatile
    private var isLoading = false

    @Volatile
    private var isReleased = false

    init {
        lifecycleOwner.lifecycle.addObserver(this)
    }

    fun loadAd(
        adUnitId: String = AdsConfig.MAIN_ADS_NATIVE,
        callback: NativeAdCallback? = null
    ) {
        if (isReleased || activity.isFinishing || activity.isDestroyed || isLoading) return

        if (!AdNetworkUtils.isNetworkAvailable(activity)) {
            callback?.onAdFailedToLoad(
                LoadAdError(LoadAdError.ErrorCode.NETWORK_ERROR, "No internet connection", null)
            )
            return
        }

        this.currentCallback = callback
        isLoading = true
        val mainNetwork = AdsConfig.SELECT_MAIN_ADS.trim().uppercase()
        val backupNetwork = AdsConfig.SELECT_BACKUP_ADS.trim().uppercase()
        val primaryUnitId = if (adUnitId == AdsConfig.MAIN_ADS_NATIVE && mainNetwork != "ADMOB") {
            resolveUnitIdForNetwork(mainNetwork)
        } else {
            adUnitId
        }

        if (!AdInitializer.isNetworkEnabled(mainNetwork)) {
            if (AdInitializer.isNetworkEnabled(backupNetwork)) {
                AdInitializer.ensureNetworkInitialized(activity, backupNetwork) {
                    if (isReleased || activity.isFinishing || activity.isDestroyed) {
                        isLoading = false
                        return@ensureNetworkInitialized
                    }
                    loadNetworkAd(
                        network = backupNetwork,
                        adUnitId = resolveUnitIdForNetwork(backupNetwork),
                        isBackup = true,
                        callback = callback
                    )
                }
            } else {
                isLoading = false
                callback?.onAdFailedToLoad(
                    LoadAdError(LoadAdError.ErrorCode.INTERNAL_ERROR, "All ad networks disabled", null)
                )
            }
            return
        }

        AdInitializer.initPrimaryThenWarmBackup(
            context = activity,
            mainAds = mainNetwork,
            backupAds = backupNetwork
        ) {
            if (isReleased || activity.isFinishing || activity.isDestroyed) {
                isLoading = false
                return@initPrimaryThenWarmBackup
            }

            loadNetworkAd(
                network = mainNetwork,
                adUnitId = primaryUnitId,
                isBackup = false,
                callback = callback
            )
        }
    }

    private fun loadNetworkAd(
        network: String,
        adUnitId: String,
        isBackup: Boolean,
        callback: NativeAdCallback?
    ) {
        if (isReleased || activity.isFinishing || activity.isDestroyed) {
            isLoading = false
            return
        }
        Log.d(TAG, "Attempting to load native ad for network: $network (isBackup=$isBackup)")

        when (network) {
            "ADMOB" -> loadAdMob(adUnitId, isBackup, callback)
            "PANGLE" -> loadPangle(adUnitId, isBackup, callback)
            else -> onLoadFailed(network, adUnitId, "Unknown network $network", isBackup, callback)
        }
    }

    private fun resolveUnitIdForNetwork(network: String): String {
        return when (network.uppercase()) {
            "ADMOB" -> AdsConfig.MAIN_ADS_NATIVE
            "PANGLE" -> AdsConfig.PANGLE_ADS_NATIVE
            else -> AdsConfig.MAIN_ADS_NATIVE
        }
    }

    private fun onLoadFailed(
        failedNetwork: String,
        failedUnitId: String,
        errorMessage: String?,
        isBackup: Boolean,
        callback: NativeAdCallback?
    ) {
        activity.runOnUiThread {
            if (isReleased || activity.isFinishing || activity.isDestroyed) {
                isLoading = false
                return@runOnUiThread
            }

            if (isBackup) {
                Log.e(TAG, "Backup native ad failed ($failedNetwork): $errorMessage")
            } else {
                Log.e(TAG, "Primary native ad failed ($failedNetwork): $errorMessage")
            }

            val backupNetwork = AdsConfig.SELECT_BACKUP_ADS.trim().uppercase()
            val backupUnitId = if (AdsConfig.BACKUP_ADS_NATIVE.isNotBlank()) {
                AdsConfig.BACKUP_ADS_NATIVE
            } else {
                resolveUnitIdForNetwork(backupNetwork)
            }

            val canFallback = AdPolicyHelper.canFallbackToBackup(
                isBackup = isBackup,
                failedNetwork = failedNetwork,
                failedUnitId = failedUnitId,
                backupNetwork = backupNetwork,
                backupUnitId = backupUnitId
            )

            if (canFallback) {
                Log.d(TAG, "Falling back to backup native network: $backupNetwork")
                AdInitializer.ensureNetworkInitialized(activity, backupNetwork) {
                    if (isReleased || activity.isFinishing || activity.isDestroyed) {
                        isLoading = false
                        return@ensureNetworkInitialized
                    }
                    loadNetworkAd(
                        network = backupNetwork,
                        adUnitId = backupUnitId,
                        isBackup = true,
                        callback = callback
                    )
                }
                return@runOnUiThread
            }

            isLoading = false
            clearAdResources()
            val loadError = LoadAdError(
                LoadAdError.ErrorCode.INTERNAL_ERROR,
                errorMessage ?: "Failed to load native ad",
                null
            )
            callback?.onAdFailedToLoad(loadError)
        }
    }

    // --- ADMOB (Supports Bidding & Waterfall Mediation with Pangle) ---
    private fun loadAdMob(adUnitId: String, isBackup: Boolean, callback: NativeAdCallback?) {
        val targetAdUnitId = AdPolicyHelper.resolveAdMobUnitId(
            requestedUnitId = adUnitId,
            defaultUnitId = AdsConfig.MAIN_ADS_NATIVE,
            isBackup = isBackup
        )

        if (!AdPolicyHelper.isValidAdMobUnitId(targetAdUnitId)) {
            onLoadFailed("ADMOB", targetAdUnitId, "Invalid AdMob native Ad Unit ID: $targetAdUnitId", isBackup, callback)
            return
        }

        val request = NativeAdRequest.Builder(
            targetAdUnitId,
            listOf(NativeAd.NativeAdType.NATIVE)
        ).build()

        NativeAdLoader.load(
            request,
            object : NativeAdLoaderCallback {
                override fun onNativeAdLoaded(nativeAd: NativeAd) {
                    val responseInfo = runCatching { nativeAd.getResponseInfo() }.getOrNull()
                    Log.d(TAG, "AdMob Native loaded (info=$responseInfo)")
                    activity.runOnUiThread {
                        if (isReleased || activity.isFinishing || activity.isDestroyed) {
                            runCatching { nativeAd.destroy() }
                            isLoading = false
                            return@runOnUiThread
                        }

                        clearAdResources()
                        isLoading = false
                        admobNativeAd = nativeAd
                        loadedNetwork = "ADMOB"

                        nativeAd.adEventCallback = object : NativeAdEventCallback {
                            override fun onAdClicked() {
                                activity.runOnUiThread { callback?.onAdClicked() }
                            }

                            override fun onAdImpression() {
                                activity.runOnUiThread { callback?.onAdImpression() }
                            }
                        }

                        callback?.onAdLoaded(nativeAd)
                    }
                }

                override fun onAdFailedToLoad(adError: LoadAdError) {
                    onLoadFailed("ADMOB", targetAdUnitId, "Code ${adError.code}: ${adError.message}", isBackup, callback)
                }
            }
        )
    }

    // --- PANGLE (Standalone & Backup Waterfall) ---
    private fun loadPangle(adUnitId: String, isBackup: Boolean, callback: NativeAdCallback?) {
        val targetSlotId = AdPolicyHelper.resolvePangleSlotId(
            requestedSlotId = adUnitId,
            backupSlotId = AdsConfig.BACKUP_ADS_NATIVE,
            defaultSlotId = AdsConfig.PANGLE_ADS_NATIVE
        )

        if (targetSlotId.isBlank() || targetSlotId.startsWith("ca-app-pub")) {
            onLoadFailed("PANGLE", targetSlotId, "Invalid Pangle Slot ID: $targetSlotId", isBackup, callback)
            return
        }

        Log.d(TAG, "Loading Pangle Native Ad with Slot ID: $targetSlotId (isBackup=$isBackup)")

        val request = PAGNativeRequest()
        PAGNativeAd.loadAd(
            targetSlotId,
            request,
            object : PAGNativeAdLoadListener {
                override fun onError(code: Int, message: String) {
                    pangleNativeAd = null
                    onLoadFailed("PANGLE", targetSlotId, "Code $code: $message", isBackup, callback)
                }

                override fun onAdLoaded(pagNativeAd: PAGNativeAd) {
                    activity.runOnUiThread {
                        if (isReleased || activity.isFinishing || activity.isDestroyed) {
                            isLoading = false
                            return@runOnUiThread
                        }

                        clearAdResources()
                        isLoading = false
                        pangleNativeAd = pagNativeAd
                        loadedNetwork = "PANGLE"

                        callback?.onAdLoaded(null)
                    }
                }
            }
        )
    }

    /**
     * Convenience helper: inflates the built-in small native ad layout into [container]
     * and binds the loaded ad.
     */
    fun showInSmallLayout(nativeAd: NativeAd?, container: ViewGroup) {
        activity.runOnUiThread {
            if (isReleased || activity.isFinishing || activity.isDestroyed) return@runOnUiThread
            container.removeAllViews()
            val card = LayoutInflater.from(activity)
                .inflate(R.layout.oma_layout_native_small, container, false)
            card.visibility = View.VISIBLE
            container.addView(card)
            container.visibility = View.VISIBLE

            val adView = card.findViewById<NativeAdView>(R.id.omaNativeAdView)
            populateNativeAdView(
                nativeAd = nativeAd,
                adView = adView,
                headlineView = card.findViewById(R.id.omaAdHeadline),
                bodyView = card.findViewById(R.id.omaAdBody),
                callToActionView = card.findViewById(R.id.omaAdCallToAction),
                iconView = card.findViewById(R.id.omaAdAppIcon),
                mediaView = null
            )
        }
    }

    /**
     * Convenience helper: inflates the built-in medium native ad layout (with MediaView)
     * into [container] and binds the loaded ad.
     */
    fun showInMediumLayout(nativeAd: NativeAd?, container: ViewGroup) {
        activity.runOnUiThread {
            if (isReleased || activity.isFinishing || activity.isDestroyed) return@runOnUiThread
            container.removeAllViews()
            val card = LayoutInflater.from(activity)
                .inflate(R.layout.oma_layout_native_medium, container, false)
            card.visibility = View.VISIBLE
            container.addView(card)
            container.visibility = View.VISIBLE

            val adView = card.findViewById<NativeAdView>(R.id.omaNativeAdView)
            populateNativeAdView(
                nativeAd = nativeAd,
                adView = adView,
                headlineView = card.findViewById(R.id.omaAdHeadline),
                bodyView = card.findViewById(R.id.omaAdBody),
                callToActionView = card.findViewById(R.id.omaAdCallToAction),
                iconView = card.findViewById(R.id.omaAdAppIcon),
                mediaView = card.findViewById(R.id.omaAdMedia)
            )
        }
    }

    fun populateNativeAdView(
        nativeAd: NativeAd?,
        adView: NativeAdView,
        headlineView: TextView? = null,
        bodyView: TextView? = null,
        callToActionView: Button? = null,
        iconView: ImageView? = null,
        mediaView: MediaView? = null
    ) {
        activity.runOnUiThread {
            if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread

            val targetNativeAd = nativeAd ?: admobNativeAd

            if (targetNativeAd != null) {
                headlineView?.let {
                    it.text = targetNativeAd.headline
                    adView.headlineView = it
                }

                bodyView?.let {
                    if (targetNativeAd.body.isNullOrEmpty()) {
                        it.visibility = View.GONE
                        adView.bodyView = null
                    } else {
                        it.visibility = View.VISIBLE
                        it.text = targetNativeAd.body
                        adView.bodyView = it
                    }
                }

                callToActionView?.let {
                    if (targetNativeAd.callToAction.isNullOrEmpty()) {
                        it.visibility = View.GONE
                        adView.callToActionView = null
                    } else {
                        it.visibility = View.VISIBLE
                        it.text = targetNativeAd.callToAction
                        adView.callToActionView = it
                    }
                }

                iconView?.let { img ->
                    val icon = targetNativeAd.icon
                    if (icon != null) {
                        img.setImageDrawable(icon.drawable)
                        img.visibility = View.VISIBLE
                        adView.iconView = img
                    } else {
                        img.visibility = View.GONE
                        adView.iconView = null
                    }
                }

                mediaView?.removeAllViews()
                adView.registerNativeAd(targetNativeAd, mediaView)
                adView.requestLayout()
                adView.invalidate()
            } else if (pangleNativeAd != null) {
                val ad = pangleNativeAd ?: return@runOnUiThread
                val adData: PAGNativeAdData? = ad.nativeAdData

                if (adData != null) {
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
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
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
                                activity.runOnUiThread { currentCallback?.onAdImpression() }
                            }

                            override fun onAdClicked() {
                                activity.runOnUiThread { currentCallback?.onAdClicked() }
                            }

                            override fun onAdDismissed() {}
                        }
                    )
                    adView.requestLayout()
                    adView.invalidate()
                }
            }
        }
    }

    private fun clearAdResources() {
        admobNativeAd?.destroy()
        admobNativeAd = null
        pangleNativeAd = null
        loadedNetwork = null
    }

    fun destroyAd() {
        isReleased = true
        isLoading = false
        currentCallback = null
        clearAdResources()
        if (Looper.myLooper() == Looper.getMainLooper()) {
            lifecycleOwner.lifecycle.removeObserver(this)
        } else {
            activity.runOnUiThread {
                lifecycleOwner.lifecycle.removeObserver(this)
            }
        }
    }

    override fun onDestroy(owner: LifecycleOwner) {
        isReleased = true
        isLoading = false
        currentCallback = null
        lifecycleOwner.lifecycle.removeObserver(this)
        clearAdResources()
    }
}
