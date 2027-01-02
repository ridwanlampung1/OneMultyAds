package com.ridwanlampung1.onemultyads

import android.app.Activity
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.google.android.libraries.ads.mobile.sdk.banner.AdSize
import com.google.android.libraries.ads.mobile.sdk.banner.AdView
import com.google.android.libraries.ads.mobile.sdk.banner.BannerAd
import com.google.android.libraries.ads.mobile.sdk.banner.BannerAdEventCallback
import com.google.android.libraries.ads.mobile.sdk.banner.BannerAdRequest
import com.google.android.libraries.ads.mobile.sdk.common.AdLoadCallback
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError
import com.ridwanlampung1.onemultyads.spi.AdNetworkRegistry
import com.ridwanlampung1.onemultyads.spi.BannerLoadListener
import com.ridwanlampung1.onemultyads.spi.LoadedBannerAd

interface BannerAdCallback {
    fun onAdLoaded() {}
    fun onAdFailedToLoad(error: LoadAdError) {}
    fun onAdClicked() {}
    fun onAdImpression() {}
}

class BannerAdHelper(
    private val activity: Activity,
    private val lifecycleOwner: LifecycleOwner
) : DefaultLifecycleObserver {

    private val TAG = "BannerAdHelper"

    private var admobBannerAd: BannerAd? = null
    private var admobAdView: AdView? = null
    private var pendingAdmobAdView: AdView? = null
    private var externalBannerAd: LoadedBannerAd? = null

    private var loadedNetwork: String? = null
    private var currentCallback: BannerAdCallback? = null

    val loadedAdNetwork: String?
        get() = loadedNetwork

    @Volatile
    private var isLoading = false

    @Volatile
    private var isReleased = false

    init {
        lifecycleOwner.lifecycle.addObserver(this)
    }

    fun loadBanner(
        container: ViewGroup,
        adUnitId: String = AdsConfig.MAIN_ADS_BANNER,
        callback: BannerAdCallback? = null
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
        val primaryUnitId = if (adUnitId == AdsConfig.MAIN_ADS_BANNER && mainNetwork != "ADMOB") {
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
                        container = container,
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
                container = container,
                adUnitId = primaryUnitId,
                isBackup = false,
                callback = callback
            )
        }
    }

    private fun loadNetworkAd(
        network: String,
        container: ViewGroup,
        adUnitId: String,
        isBackup: Boolean,
        callback: BannerAdCallback?
    ) {
        if (isReleased || activity.isFinishing || activity.isDestroyed) {
            isLoading = false
            return
        }
        Log.d(TAG, "Attempting to load banner ad for network: $network (isBackup=$isBackup)")

        if (network == "ADMOB") {
            loadAdMob(container, adUnitId, isBackup, callback)
            return
        }

        val provider = AdNetworkRegistry.getProvider(network)
        if (provider == null) {
            onLoadFailed(
                failedNetwork = network,
                failedUnitId = adUnitId,
                errorMessage = "Ad network provider '$network' is not installed in this build",
                container = container,
                isBackup = isBackup,
                callback = callback
            )
            return
        }

        provider.loadBanner(
            activity = activity,
            adUnitId = adUnitId,
            isBackup = isBackup,
            listener = object : BannerLoadListener {
                override fun onLoaded(ad: LoadedBannerAd, bannerView: View) {
                    activity.runOnUiThread {
                        if (isReleased || activity.isFinishing || activity.isDestroyed) {
                            runCatching { ad.destroy() }
                            isLoading = false
                            return@runOnUiThread
                        }

                        destroyAd()
                        isLoading = false
                        externalBannerAd = ad
                        loadedNetwork = network
                        attachBannerView(container, bannerView)
                        callback?.onAdLoaded()
                    }
                }

                override fun onFailed(errorMessage: String) {
                    onLoadFailed(network, adUnitId, errorMessage, container, isBackup, callback)
                }

                override fun onImpression() {
                    activity.runOnUiThread {
                        if (isReleased || activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                        callback?.onAdImpression()
                    }
                }

                override fun onClicked() {
                    activity.runOnUiThread {
                        if (isReleased || activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                        callback?.onAdClicked()
                    }
                }
            }
        )
    }

    private fun resolveUnitIdForNetwork(network: String): String {
        val normalized = AdNetworkRegistry.canonicalNetworkName(network)
        return when (normalized) {
            "ADMOB" -> AdsConfig.MAIN_ADS_BANNER
            "PANGLE" -> AdsConfig.PANGLE_ADS_BANNER
            "INMOBI" -> AdsConfig.INMOBI_ADS_BANNER
            "VUNGLE" -> AdsConfig.VUNGLE_ADS_BANNER
            else -> AdNetworkRegistry.getProvider(normalized)?.getBannerUnitId() ?: AdsConfig.MAIN_ADS_BANNER
        }
    }

    private fun attachBannerView(container: ViewGroup, bannerView: View) {
        (bannerView.parent as? ViewGroup)?.removeView(bannerView)
        container.removeAllViews()
        val width = bannerView.layoutParams?.width ?: ViewGroup.LayoutParams.WRAP_CONTENT
        val height = bannerView.layoutParams?.height ?: ViewGroup.LayoutParams.WRAP_CONTENT
        when (container) {
            is FrameLayout -> {
                val params = FrameLayout.LayoutParams(
                    width,
                    height,
                    Gravity.CENTER
                )
                container.addView(bannerView, params)
            }

            is LinearLayout -> {
                val params = LinearLayout.LayoutParams(
                    width,
                    height
                ).apply {
                    gravity = Gravity.CENTER
                }
                container.addView(bannerView, params)
            }

            else -> {
                container.addView(bannerView)
            }
        }
        container.visibility = View.VISIBLE
    }

    private fun onLoadFailed(
        failedNetwork: String,
        failedUnitId: String,
        errorMessage: String?,
        container: ViewGroup,
        isBackup: Boolean,
        callback: BannerAdCallback?
    ) {
        activity.runOnUiThread {
            if (isReleased || activity.isFinishing || activity.isDestroyed) {
                isLoading = false
                return@runOnUiThread
            }

            if (isBackup) {
                Log.e(TAG, "Backup banner ad failed ($failedNetwork): $errorMessage")
            } else {
                Log.e(TAG, "Primary banner ad failed ($failedNetwork): $errorMessage")
            }

            val backupNetwork = AdsConfig.SELECT_BACKUP_ADS.trim().uppercase()
            val backupUnitId = if (AdsConfig.BACKUP_ADS_BANNER.isNotBlank()) {
                AdsConfig.BACKUP_ADS_BANNER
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
                Log.d(TAG, "Falling back to backup banner network: $backupNetwork")
                AdInitializer.ensureNetworkInitialized(activity, backupNetwork) {
                    if (isReleased || activity.isFinishing || activity.isDestroyed) {
                        isLoading = false
                        return@ensureNetworkInitialized
                    }
                    loadNetworkAd(
                        network = backupNetwork,
                        container = container,
                        adUnitId = backupUnitId,
                        isBackup = true,
                        callback = callback
                    )
                }
                return@runOnUiThread
            }

            isLoading = false
            destroyAd()
            val loadError = LoadAdError(
                LoadAdError.ErrorCode.INTERNAL_ERROR,
                errorMessage ?: "Failed to load banner ad",
                null
            )
            callback?.onAdFailedToLoad(loadError)
        }
    }

    // --- ADMOB (Supports Bidding & Waterfall Mediation) ---
    private fun loadAdMob(
        container: ViewGroup,
        adUnitId: String,
        isBackup: Boolean,
        callback: BannerAdCallback?
    ) {
        val targetAdUnitId = AdPolicyHelper.resolveAdMobUnitId(
            requestedUnitId = adUnitId,
            defaultUnitId = AdsConfig.MAIN_ADS_BANNER,
            isBackup = isBackup
        )

        if (!AdPolicyHelper.isValidAdMobUnitId(targetAdUnitId)) {
            onLoadFailed("ADMOB", targetAdUnitId, "Invalid AdMob banner Ad Unit ID: $targetAdUnitId", container, isBackup, callback)
            return
        }

        container.post {
            if (isReleased || activity.isFinishing || activity.isDestroyed) {
                isLoading = false
                return@post
            }

            val adaptiveSize = getAdaptiveAdSize(container)
            val request = BannerAdRequest.Builder(targetAdUnitId, adaptiveSize).build()

            val adView = AdView(activity)
            pendingAdmobAdView = adView

            adView.loadAd(
                request,
                object : AdLoadCallback<BannerAd> {
                    override fun onAdLoaded(ad: BannerAd) {
                        val responseInfo = runCatching { ad.getResponseInfo() }.getOrNull()
                        Log.d(TAG, "AdMob Banner loaded (info=$responseInfo)")
                        activity.runOnUiThread {
                            if (isReleased || activity.isFinishing || activity.isDestroyed) {
                                if (pendingAdmobAdView === adView) {
                                    pendingAdmobAdView = null
                                }
                                runCatching { adView.destroy() }
                                runCatching { ad.destroy() }
                                isLoading = false
                                return@runOnUiThread
                            }

                            if (pendingAdmobAdView === adView) {
                                pendingAdmobAdView = null
                            }
                            destroyAd()
                            isLoading = false
                            admobBannerAd = ad
                            admobAdView = adView
                            loadedNetwork = "ADMOB"

                            ad.adEventCallback = object : BannerAdEventCallback {
                                override fun onAdClicked() {
                                    activity.runOnUiThread {
                                        if (isReleased || activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                                        callback?.onAdClicked()
                                    }
                                }

                                override fun onAdImpression() {
                                    activity.runOnUiThread {
                                        if (isReleased || activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                                        callback?.onAdImpression()
                                    }
                                }
                            }

                            if (adView.getBannerAd() !== ad) {
                                adView.registerBannerAd(ad, activity)
                            }

                            attachBannerView(container, adView)
                            callback?.onAdLoaded()
                        }
                    }

                    override fun onAdFailedToLoad(adError: LoadAdError) {
                        activity.runOnUiThread {
                            if (pendingAdmobAdView === adView) {
                                pendingAdmobAdView = null
                            }
                            runCatching { adView.destroy() }
                        }
                        onLoadFailed("ADMOB", targetAdUnitId, "Code ${adError.code}: ${adError.message}", container, isBackup, callback)
                    }
                }
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun getAdaptiveAdSize(container: ViewGroup): AdSize {
        val displayMetrics = activity.resources.displayMetrics
        val density = displayMetrics.density

        val containerWidth = if (container.width > 0) {
            (container.width / density).toInt()
        } else {
            (displayMetrics.widthPixels / density).toInt()
        }

        return AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(activity, containerWidth)
    }

    fun destroyAd() {
        isLoading = false

        pendingAdmobAdView?.let { adView ->
            runCatching { adView.destroy() }
            pendingAdmobAdView = null
        }

        admobAdView?.let { adView ->
            runCatching { adView.unregisterBannerAd() }
            runCatching { adView.destroy() }
            (adView.parent as? ViewGroup)?.removeView(adView)
            admobAdView = null
        }

        admobBannerAd?.let { ad ->
            runCatching { ad.destroy() }
            admobBannerAd = null
        }

        externalBannerAd?.let { ad ->
            runCatching { ad.destroy() }
            externalBannerAd = null
        }

        loadedNetwork = null
    }

    override fun onDestroy(owner: LifecycleOwner) {
        isReleased = true
        currentCallback = null
        lifecycleOwner.lifecycle.removeObserver(this)
        destroyAd()
    }
}
