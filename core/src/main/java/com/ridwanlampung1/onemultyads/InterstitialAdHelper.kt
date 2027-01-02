package com.ridwanlampung1.onemultyads

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.google.android.libraries.ads.mobile.sdk.common.AdLoadCallback
import com.google.android.libraries.ads.mobile.sdk.common.AdRequest
import com.google.android.libraries.ads.mobile.sdk.common.FullScreenContentError
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError
import com.google.android.libraries.ads.mobile.sdk.interstitial.InterstitialAd as AdMobInterstitialAd
import com.google.android.libraries.ads.mobile.sdk.interstitial.InterstitialAdEventCallback
import com.ridwanlampung1.onemultyads.spi.AdNetworkRegistry
import com.ridwanlampung1.onemultyads.spi.InterstitialLoadListener
import com.ridwanlampung1.onemultyads.spi.LoadedInterstitialAd
import java.util.concurrent.atomic.AtomicBoolean

interface InterstitialAdCallback {
    fun onAdLoaded() {}
    fun onAdFailedToLoad(error: String?) {}
    fun onAdFailedToShow(error: String?) {}
    fun onAdShowed() {}
    fun onAdClicked() {}
    fun onAdDismissed() {}
}

class InterstitialAdHelper(
    private val activity: Activity,
    private val lifecycleOwner: LifecycleOwner
) : DefaultLifecycleObserver {

    private val instanceCallbacks = mutableListOf<InterstitialAdCallback>()

    @Volatile
    private var pendingTimeoutRunnable: Runnable? = null

    init {
        lifecycleOwner.lifecycle.addObserver(this)
    }

    val isAdReady: Boolean
        get() = hasValidCachedAd()

    val loadedAdNetwork: String?
        get() = synchronized(cacheLock) { cachedNetwork }

    @JvmName("isAdReadyFunc")
    fun isAdReady(): Boolean = isAdReady

    fun loadSelectedAd(callback: InterstitialAdCallback? = null) {
        loadAd(AdsConfig.MAIN_ADS_INTER, callback)
    }

    fun loadSelectedAd(
        adUnitId: String = AdsConfig.MAIN_ADS_INTER,
        callback: InterstitialAdCallback? = null
    ) {
        loadAd(adUnitId, callback)
    }

    fun loadAd(callback: InterstitialAdCallback? = null) {
        loadAd(AdsConfig.MAIN_ADS_INTER, callback)
    }

    fun loadAd(
        adUnitId: String = AdsConfig.MAIN_ADS_INTER,
        callback: InterstitialAdCallback? = null
    ) {
        if (activity.isFinishing || activity.isDestroyed) return

        if (hasValidCachedAd()) {
            Log.d(TAG, "Interstitial already available in shared cache ($cachedNetwork).")
            mainHandler.post {
                if (!activity.isFinishing && !activity.isDestroyed) {
                    callback?.onAdLoaded()
                }
            }
            return
        }

        if (callback != null) {
            synchronized(cacheLock) {
                globalCallbacks.add(callback)
                instanceCallbacks.add(callback)
            }
        }

        val appContext = activity.applicationContext
        if (!AdNetworkUtils.isNetworkAvailable(appContext)) {
            Log.d(TAG, "No internet connection, skipping interstitial request.")
            notifyAdFailedToLoad("No internet connection")
            return
        }

        val shouldStartLoad: Boolean
        val blockedByCooldown: Boolean
        synchronized(cacheLock) {
            if (isGlobalLoading) {
                shouldStartLoad = false
                blockedByCooldown = false
            } else if (isInFailureCooldownLocked()) {
                shouldStartLoad = false
                blockedByCooldown = true
            } else {
                isGlobalLoading = true
                shouldStartLoad = true
                blockedByCooldown = false
            }
        }

        if (blockedByCooldown) {
            Log.d(TAG, "Interstitial retry cooldown active after previous failure.")
            notifyAdFailedToLoad("Interstitial retry cooldown active")
            return
        }

        if (!shouldStartLoad) {
            Log.d(TAG, "Interstitial is already loading, callback registered.")
            return
        }

        val mainNetwork = AdsConfig.SELECT_MAIN_ADS.trim().uppercase()
        val backupNetwork = AdsConfig.SELECT_BACKUP_ADS.trim().uppercase()
        val primaryUnitId = if (adUnitId == AdsConfig.MAIN_ADS_INTER && mainNetwork != "ADMOB") {
            resolveUnitIdForNetwork(mainNetwork)
        } else {
            adUnitId
        }

        if (!AdInitializer.isNetworkEnabled(mainNetwork)) {
            if (AdInitializer.isNetworkEnabled(backupNetwork)) {
                AdInitializer.ensureNetworkInitialized(appContext, backupNetwork) {
                    loadNetworkAd(
                        network = backupNetwork,
                        adUnitId = resolveUnitIdForNetwork(backupNetwork),
                        isBackup = true
                    )
                }
            } else {
                synchronized(cacheLock) {
                    isGlobalLoading = false
                }
                notifyAdFailedToLoad("All ad networks disabled")
            }
            return
        }

        AdInitializer.initPrimaryThenWarmBackup(
            context = appContext,
            mainAds = mainNetwork,
            backupAds = backupNetwork
        ) {
            loadNetworkAd(
                network = mainNetwork,
                adUnitId = primaryUnitId,
                isBackup = false
            )
        }
    }

    private fun loadNetworkAd(
        network: String,
        adUnitId: String,
        isBackup: Boolean
    ) {
        Log.d(TAG, "Loading interstitial: $network (isBackup=$isBackup)")

        if (network == "ADMOB") {
            loadAdMob(adUnitId, isBackup)
            return
        }

        val provider = AdNetworkRegistry.getProvider(network)
        if (provider == null) {
            onLoadFailed(
                failedNetwork = network,
                failedUnitId = adUnitId,
                errorMessage = "Ad network provider '$network' is not installed in this build",
                isBackup = isBackup
            )
            return
        }

        provider.loadInterstitial(
            context = activity.applicationContext,
            adUnitId = adUnitId,
            isBackup = isBackup,
            listener = object : InterstitialLoadListener {
                override fun onLoaded(ad: LoadedInterstitialAd) {
                    mainHandler.post {
                        synchronized(cacheLock) {
                            clearCachedAdLocked()
                            cachedExternalAd = ad
                            cachedNetwork = network
                            loadedTimestampMs = System.currentTimeMillis()
                            lastFullFailureTimestampMs = 0L
                            isGlobalLoading = false
                        }
                        notifyAdLoaded()
                    }
                }

                override fun onFailed(errorMessage: String) {
                    onLoadFailed(network, adUnitId, errorMessage, isBackup)
                }
            }
        )
    }

    private fun resolveUnitIdForNetwork(network: String): String {
        val normalized = AdNetworkRegistry.canonicalNetworkName(network)
        return when (normalized) {
            "ADMOB" -> AdsConfig.MAIN_ADS_INTER
            "PANGLE" -> AdsConfig.PANGLE_ADS_INTER
            "INMOBI" -> AdsConfig.INMOBI_ADS_INTER
            "VUNGLE" -> AdsConfig.VUNGLE_ADS_INTER
            else -> AdNetworkRegistry.getProvider(normalized)?.getInterstitialUnitId() ?: AdsConfig.MAIN_ADS_INTER
        }
    }

    private fun notifyAdLoaded() {
        val callbacksToNotify = synchronized(cacheLock) {
            val list = ArrayList(globalCallbacks)
            globalCallbacks.clear()
            instanceCallbacks.clear()
            list
        }
        mainHandler.post {
            callbacksToNotify.forEach { it.onAdLoaded() }
        }
    }

    private fun notifyAdFailedToLoad(error: String?) {
        val callbacksToNotify = synchronized(cacheLock) {
            val list = ArrayList(globalCallbacks)
            globalCallbacks.clear()
            instanceCallbacks.clear()
            list
        }
        mainHandler.post {
            callbacksToNotify.forEach { it.onAdFailedToLoad(error) }
        }
    }

    private fun onLoadFailed(
        failedNetwork: String,
        failedUnitId: String,
        errorMessage: String?,
        isBackup: Boolean
    ) {
        mainHandler.post {
            if (isBackup) {
                Log.e(TAG, "Backup interstitial ad failed ($failedNetwork): $errorMessage")
            } else {
                Log.e(TAG, "Primary interstitial ad failed ($failedNetwork): $errorMessage")
            }

            val backupNetwork = AdsConfig.SELECT_BACKUP_ADS.trim().uppercase()
            val backupUnitId = if (AdsConfig.BACKUP_ADS_INTER.isNotBlank()) {
                AdsConfig.BACKUP_ADS_INTER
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
                Log.d(TAG, "Falling back to backup interstitial network: $backupNetwork")
                AdInitializer.ensureNetworkInitialized(activity.applicationContext, backupNetwork) {
                    loadNetworkAd(
                        network = backupNetwork,
                        adUnitId = backupUnitId,
                        isBackup = true
                    )
                }
                return@post
            }

            synchronized(cacheLock) {
                lastFullFailureTimestampMs = System.currentTimeMillis()
                lastFullFailureConfigVersion = AdsConfig.adsConfigVersion
                isGlobalLoading = false
                clearCachedAdLocked()
            }
            notifyAdFailedToLoad(errorMessage ?: "Failed to load interstitial")
        }
    }

    // --- ADMOB (Supports Bidding & Waterfall Mediation) ---
    private fun loadAdMob(adUnitId: String, isBackup: Boolean) {
        val targetAdUnitId = AdPolicyHelper.resolveAdMobUnitId(
            requestedUnitId = adUnitId,
            defaultUnitId = AdsConfig.MAIN_ADS_INTER,
            isBackup = isBackup
        )

        if (!AdPolicyHelper.isValidAdMobUnitId(targetAdUnitId)) {
            onLoadFailed("ADMOB", targetAdUnitId, "Invalid AdMob Ad Unit ID: $targetAdUnitId", isBackup)
            return
        }

        val request = AdRequest.Builder(targetAdUnitId).build()
        AdMobInterstitialAd.load(
            request,
            object : AdLoadCallback<AdMobInterstitialAd> {
                override fun onAdLoaded(ad: AdMobInterstitialAd) {
                    val responseInfo = runCatching { ad.getResponseInfo() }.getOrNull()
                    Log.d(TAG, "AdMob Interstitial loaded (info=$responseInfo)")
                    mainHandler.post {
                        synchronized(cacheLock) {
                            clearCachedAdLocked()
                            cachedAdmobAd = ad
                            cachedNetwork = "ADMOB"
                            loadedTimestampMs = System.currentTimeMillis()
                            lastFullFailureTimestampMs = 0L
                            isGlobalLoading = false
                        }
                        notifyAdLoaded()
                    }
                }

                override fun onAdFailedToLoad(adError: LoadAdError) {
                    onLoadFailed("ADMOB", targetAdUnitId, "Code ${adError.code}: ${adError.message}", isBackup)
                }
            }
        )
    }

    fun show(callback: InterstitialAdCallback? = null): Boolean {
        return showAd(callback)
    }

    fun showAd(callback: InterstitialAdCallback? = null): Boolean {
        if (activity.isFinishing || activity.isDestroyed) return false
        if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            Log.d(TAG, "Activity not STARTED, keeping cached interstitial for later.")
            return false
        }

        val admobAd: AdMobInterstitialAd?
        val externalAd: LoadedInterstitialAd?
        val network: String?

        synchronized(cacheLock) {
            if (!hasValidCachedAdLocked()) {
                return false
            }
            admobAd = cachedAdmobAd
            externalAd = cachedExternalAd
            network = cachedNetwork
            cachedAdmobAd = null
            cachedExternalAd = null
            cachedNetwork = null
            loadedTimestampMs = 0L
        }

        val dismissedOnce = AtomicBoolean(false)
        val notifyDismissedOnce = {
            if (dismissedOnce.compareAndSet(false, true)) {
                callback?.onAdDismissed()
            }
        }

        activity.runOnUiThread {
            if (activity.isFinishing || activity.isDestroyed) {
                runCatching { externalAd?.destroy() }
                notifyDismissedOnce()
                return@runOnUiThread
            }

            if (network == "ADMOB") {
                if (admobAd != null) {
                    admobAd.adEventCallback = object : InterstitialAdEventCallback {
                        override fun onAdShowedFullScreenContent() {
                            callback?.onAdShowed()
                        }

                        override fun onAdImpression() {
                            Log.d(TAG, "AdMob Interstitial impression recorded")
                        }

                        override fun onAdClicked() {
                            callback?.onAdClicked()
                        }

                        override fun onAdDismissedFullScreenContent() {
                            notifyDismissedOnce()
                        }

                        override fun onAdFailedToShowFullScreenContent(fullScreenContentError: FullScreenContentError) {
                            callback?.onAdFailedToShow(fullScreenContentError.message)
                            notifyDismissedOnce()
                        }
                    }
                    try {
                        admobAd.show(activity)
                    } catch (e: Exception) {
                        Log.e(TAG, "Error showing AdMob interstitial: ${e.message}", e)
                        callback?.onAdFailedToShow(e.message)
                        notifyDismissedOnce()
                    }
                } else {
                    notifyDismissedOnce()
                }
            } else if (externalAd != null) {
                externalAd.show(activity, callback, notifyDismissedOnce)
            } else {
                Log.w(TAG, "No interstitial ad ready to show.")
                notifyDismissedOnce()
            }
        }
        return true
    }

    /**
     * Menampilkan interstitial jika sudah siap di cache, atau memuat lalu menampilkan dalam batas [timeoutMs].
     * Menjamin [onComplete] dipanggil tepat satu kali di UI thread.
     */
    fun showOrLoadAndShow(
        timeoutMs: Long = 5000L,
        preloadNext: Boolean = false,
        onComplete: () -> Unit
    ) {
        val completed = AtomicBoolean(false)
        val completeOnce = {
            if (completed.compareAndSet(false, true)) {
                pendingTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
                pendingTimeoutRunnable = null
                if (preloadNext && !activity.isFinishing && !activity.isDestroyed) {
                    loadSelectedAd()
                }
                mainHandler.post {
                    if (!activity.isDestroyed) {
                        onComplete()
                    }
                }
            }
        }

        if (activity.isFinishing || activity.isDestroyed) {
            completeOnce()
            return
        }

        if (isAdReady) {
            val shown = showAd(object : InterstitialAdCallback {
                override fun onAdDismissed() {
                    completeOnce()
                }

                override fun onAdFailedToShow(error: String?) {
                    completeOnce()
                }
            })
            if (!shown) {
                completeOnce()
            }
            return
        }

        val timeoutRunnable = Runnable {
            Log.w(TAG, "Interstitial wait timeout (${timeoutMs}ms), continuing without blocking UI.")
            completeOnce()
        }
        pendingTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingTimeoutRunnable = timeoutRunnable
        mainHandler.postDelayed(timeoutRunnable, timeoutMs)

        loadSelectedAd(object : InterstitialAdCallback {
            override fun onAdLoaded() {
                mainHandler.removeCallbacks(timeoutRunnable)
                if (pendingTimeoutRunnable === timeoutRunnable) {
                    pendingTimeoutRunnable = null
                }
                if (completed.get() || activity.isFinishing || activity.isDestroyed) {
                    completeOnce()
                    return
                }
                val shown = showAd(object : InterstitialAdCallback {
                    override fun onAdDismissed() {
                        completeOnce()
                    }

                    override fun onAdFailedToShow(error: String?) {
                        completeOnce()
                    }
                })
                if (!shown) {
                    completeOnce()
                }
            }

            override fun onAdFailedToLoad(error: String?) {
                mainHandler.removeCallbacks(timeoutRunnable)
                if (pendingTimeoutRunnable === timeoutRunnable) {
                    pendingTimeoutRunnable = null
                }
                completeOnce()
            }
        })
    }

    fun destroyAd() {
        clearCachedAd()
    }

    override fun onDestroy(owner: LifecycleOwner) {
        lifecycleOwner.lifecycle.removeObserver(this)
        pendingTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingTimeoutRunnable = null
        synchronized(cacheLock) {
            globalCallbacks.removeAll(instanceCallbacks)
            instanceCallbacks.clear()
        }
    }

    companion object {
        private const val TAG = "InterstitialAdHelper"
        private const val AD_EXPIRY_MS = 50L * 60L * 1000L
        private const val FAILED_RETRY_COOLDOWN_MS = 15_000L

        private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
        private val cacheLock = Any()

        private var cachedAdmobAd: AdMobInterstitialAd? = null
        private var cachedExternalAd: LoadedInterstitialAd? = null
        private var cachedNetwork: String? = null
        private var loadedTimestampMs: Long = 0L
        private var lastFullFailureTimestampMs: Long = 0L
        private var lastFullFailureConfigVersion: Int = -1
        private var isGlobalLoading: Boolean = false
        private val globalCallbacks = mutableListOf<InterstitialAdCallback>()

        private fun isInFailureCooldownLocked(): Boolean {
            if (lastFullFailureTimestampMs <= 0L) return false
            if (lastFullFailureConfigVersion != AdsConfig.adsConfigVersion) {
                lastFullFailureTimestampMs = 0L
                return false
            }
            return (System.currentTimeMillis() - lastFullFailureTimestampMs) < FAILED_RETRY_COOLDOWN_MS
        }

        private fun hasValidCachedAd(): Boolean = synchronized(cacheLock) {
            hasValidCachedAdLocked()
        }

        private fun hasValidCachedAdLocked(): Boolean {
            val hasInstance = cachedAdmobAd != null || cachedExternalAd != null
            if (!hasInstance) return false
            val age = System.currentTimeMillis() - loadedTimestampMs
            if (age >= AD_EXPIRY_MS) {
                clearCachedAdLocked()
                return false
            }
            return true
        }

        fun clearAllCachedAds() {
            clearCachedAd()
        }

        private fun clearCachedAd() {
            synchronized(cacheLock) {
                clearCachedAdLocked()
            }
        }

        private fun clearCachedAdLocked() {
            cachedAdmobAd = null
            cachedExternalAd?.let { ad ->
                runCatching { ad.destroy() }
            }
            cachedExternalAd = null
            cachedNetwork = null
            loadedTimestampMs = 0L
        }
    }
}
