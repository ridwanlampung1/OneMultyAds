package com.ridwanlampung1.onemultyads

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.android.libraries.ads.mobile.sdk.MobileAds
import com.google.android.libraries.ads.mobile.sdk.initialization.InitializationConfig
import com.ridwanlampung1.onemultyads.spi.AdNetworkRegistry
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

object AdInitializer {

    private const val TAG = "AdInitializer"
    private const val INIT_TIMEOUT_MS = 6000L

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val initializedNetworks = Collections.synchronizedSet(HashSet<String>())
    private val initializingNetworks = Collections.synchronizedSet(HashSet<String>())
    private val pendingCallbacks = ConcurrentHashMap<String, MutableList<() -> Unit>>()
    private val executor = Executors.newSingleThreadExecutor()

    fun isNetworkEnabled(network: String?): Boolean {
        val normalized = network?.trim()?.uppercase().orEmpty()
        return normalized.isNotBlank() && normalized != "NONE" && normalized != "OFF"
    }

    fun isNetworkInstalled(network: String?): Boolean {
        return AdNetworkRegistry.isAvailable(network)
    }

    fun isInitialized(network: String): Boolean {
        val normalized = AdNetworkRegistry.canonicalNetworkName(network)
        return initializedNetworks.contains(normalized) || when (normalized) {
            "ADMOB" -> runCatching { MobileAds.isInitialized }.getOrDefault(false)
            else -> AdNetworkRegistry.getProvider(normalized)?.isSdkInitialized() ?: false
        }
    }

    fun initSelectedAds(
        context: Context,
        mainAds: String = AdsConfig.SELECT_MAIN_ADS,
        backupAds: String = AdsConfig.SELECT_BACKUP_ADS,
        onComplete: (() -> Unit)? = null
    ) {
        val appContext = context.applicationContext
        val networksToInit = listOf(
            AdNetworkRegistry.canonicalNetworkName(mainAds),
            AdNetworkRegistry.canonicalNetworkName(backupAds),
        )
            .filter { isNetworkEnabled(it) }
            .distinct()

        if (networksToInit.isEmpty()) {
            postOnMain { onComplete?.invoke() }
            return
        }

        val pendingCount = AtomicInteger(networksToInit.size)
        for (network in networksToInit) {
            ensureNetworkInitialized(appContext, network) {
                if (pendingCount.decrementAndGet() <= 0) {
                    postOnMain { onComplete?.invoke() }
                }
            }
        }
    }

    /**
     * Memulai inisialisasi jaringan utama dan langsung memanggil [onPrimaryReady] setelah
     * jaringan utama siap, sementara jaringan backup dipanaskan secara paralel di background.
     */
    fun initPrimaryThenWarmBackup(
        context: Context,
        mainAds: String = AdsConfig.SELECT_MAIN_ADS,
        backupAds: String = AdsConfig.SELECT_BACKUP_ADS,
        onPrimaryReady: () -> Unit
    ) {
        val appContext = context.applicationContext
        val primary = AdNetworkRegistry.canonicalNetworkName(mainAds)
        val backup = AdNetworkRegistry.canonicalNetworkName(backupAds)

        if (isNetworkEnabled(backup) && backup != primary) {
            ensureNetworkInitialized(appContext, backup) {}
        }

        if (isNetworkEnabled(primary)) {
            ensureNetworkInitialized(appContext, primary) {
                postOnMain(onPrimaryReady)
            }
        } else {
            postOnMain(onPrimaryReady)
        }
    }

    /**
     * Memastikan jaringan tertentu sudah terinisialisasi (deduplikasi request paralel + timeout aman).
     */
    fun ensureNetworkInitialized(
        context: Context,
        network: String,
        onReady: () -> Unit
    ) {
        val appContext = context.applicationContext
        val normalized = AdNetworkRegistry.canonicalNetworkName(network)
        if (!isNetworkEnabled(normalized)) {
            postOnMain(onReady)
            return
        }

        if (initializedNetworks.contains(normalized)) {
            postOnMain(onReady)
            return
        }

        val shouldStartInit = synchronized(initializingNetworks) {
            if (initializedNetworks.contains(normalized)) {
                postOnMain(onReady)
                return
            }
            val list = pendingCallbacks.getOrPut(normalized) { mutableListOf() }
            list.add(onReady)
            initializingNetworks.add(normalized)
        }

        if (!shouldStartInit) {
            return
        }

        val finished = AtomicBoolean(false)
        var timeoutRunnable: Runnable? = null
        val finishInit = { markInitialized: Boolean ->
            if (markInitialized) {
                initializedNetworks.add(normalized)
            }
            if (finished.compareAndSet(false, true)) {
                timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
                val callbacksToRun = synchronized(initializingNetworks) {
                    initializingNetworks.remove(normalized)
                    pendingCallbacks.remove(normalized)?.toList() ?: emptyList()
                }
                postOnMain {
                    callbacksToRun.forEach { it.invoke() }
                }
            }
        }

        timeoutRunnable = Runnable {
            if (!finished.get()) {
                Log.w(TAG, "Timeout inisialisasi $normalized (${INIT_TIMEOUT_MS}ms), lanjutkan request iklan.")
                finishInit(false)
            }
        }.also { mainHandler.postDelayed(it, INIT_TIMEOUT_MS) }

        if (normalized == "ADMOB") {
            initAdMobWithMediation(appContext) { success -> finishInit(success) }
        } else {
            val provider = AdNetworkRegistry.getProvider(normalized)
            if (provider != null) {
                try {
                    provider.initialize(appContext) { success -> finishInit(success) }
                } catch (e: Exception) {
                    Log.e(TAG, "$normalized init exception: ${e.message}", e)
                    finishInit(false)
                }
            } else {
                Log.w(TAG, "Ad network provider '$normalized' is not installed in this build.")
                finishInit(false)
            }
        }
    }

    private fun initAdMobWithMediation(context: Context, onDone: (Boolean) -> Unit) {
        try {
            // Pre-initialize all installed adapter SDKs that have credentials configured
            // so AdMob Bidding & Waterfall Mediation are ready in parallel.
            for (provider in AdNetworkRegistry.getRegisteredProviders()) {
                if (provider.hasInitCredentials()) {
                    ensureNetworkInitialized(context, provider.networkName) {}
                }
            }

            if (!MobileAds.isInitialized) {
                val appId = AdNetworkUtils.resolveAdMobAppId(context)
                if (appId.isBlank()) {
                    Log.w(
                        TAG,
                        "AdMob App ID kosong. Set AdsConfig.ADMOB_APP_ID atau meta-data com.google.android.gms.ads.APPLICATION_ID di AndroidManifest.xml."
                    )
                    onDone(false)
                    return
                }

                val config = InitializationConfig.Builder(appId).build()

                executor.execute {
                    try {
                        MobileAds.initialize(context, config) { status ->
                            Log.d(TAG, "AdMob & Mediation initialized: ${status.adapterStatusMap}")
                            status.adapterStatusMap.forEach { (adapterClass, adapterStatus) ->
                                Log.d(
                                    TAG,
                                    "Adapter [$adapterClass] -> ${adapterStatus.initializationState} (${adapterStatus.description})"
                                )
                            }
                            onDone(true)
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "AdMob initialize exception: ${e.message}", e)
                        onDone(false)
                    }
                }
            } else {
                onDone(true)
            }
        } catch (e: Exception) {
            Log.e(TAG, "AdMob init error: ${e.message}", e)
            onDone(false)
        }
    }

    private fun postOnMain(action: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action()
        } else {
            mainHandler.post(action)
        }
    }
}
