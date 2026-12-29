package com.ridwanlampung1.onemultyads

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.bytedance.sdk.openadsdk.api.init.PAGConfig
import com.bytedance.sdk.openadsdk.api.init.PAGSdk
import com.google.android.libraries.ads.mobile.sdk.MobileAds
import com.google.android.libraries.ads.mobile.sdk.initialization.InitializationConfig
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

    fun isInitialized(network: String): Boolean {
        val normalized = network.trim().uppercase()
        return initializedNetworks.contains(normalized) || when (normalized) {
            "ADMOB" -> runCatching { MobileAds.isInitialized }.getOrDefault(false)
            "PANGLE" -> runCatching { PAGSdk.isInitSuccess() }.getOrDefault(false)
            else -> false
        }
    }

    fun initSelectedAds(
        context: Context,
        mainAds: String = AdsConfig.SELECT_MAIN_ADS,
        backupAds: String = AdsConfig.SELECT_BACKUP_ADS,
        onComplete: (() -> Unit)? = null
    ) {
        val appContext = context.applicationContext
        val networksToInit = listOf(mainAds.trim().uppercase(), backupAds.trim().uppercase())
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
        val primary = mainAds.trim().uppercase()
        val backup = backupAds.trim().uppercase()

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
        val normalized = network.trim().uppercase()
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

        when (normalized) {
            "ADMOB" -> initAdMobWithMediation(appContext) { success -> finishInit(success) }
            "PANGLE" -> initPangleSdk(appContext) { success -> finishInit(success) }
            else -> {
                Log.w(TAG, "Unknown ad network: $normalized")
                finishInit(false)
            }
        }
    }

    private fun initAdMobWithMediation(context: Context, onDone: (Boolean) -> Unit) {
        try {
            // Pre-initialize Pangle SDK secara paralel agar AdMob Bidding & Waterfall Mediation siap
            if (AdsConfig.PANGLE_ADS_APP_ID.isNotBlank()) {
                ensureNetworkInitialized(context, "PANGLE") {}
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

    private fun initPangleSdk(context: Context, onDone: (Boolean) -> Unit) {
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

    private fun postOnMain(action: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action()
        } else {
            mainHandler.post(action)
        }
    }
}
