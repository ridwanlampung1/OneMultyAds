package com.ridwanlampung1.onemultyads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.LifecycleOwner
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAd

sealed interface FeedItemWithAds<out T> {
    data class Content<T>(val data: T) : FeedItemWithAds<T>
    data class NativeAdSlot(val slotIndex: Int) : FeedItemWithAds<Nothing>
}

fun computeNativeAdSlotIndices(
    itemCount: Int,
    startPosition: Int = AdsConfig.NATIVE_AD_START_POSITION,
    interval: Int = AdsConfig.NATIVE_AD_INTERVAL,
): List<Int> {
    if (itemCount <= 0) return emptyList()
    val safeStart = maxOf(1, startPosition)
    if (itemCount < safeStart) return emptyList()
    val safeInterval = maxOf(1, interval)
    val slots = mutableListOf<Int>()
    var count = safeStart
    while (count <= itemCount) {
        val slotIndex = if (count == safeStart) 0 else (count - safeStart) / safeInterval
        slots.add(slotIndex)
        count += safeInterval
    }
    return slots
}

fun computeViewportNativeAdSlotIndices(
    itemCount: Int,
    currentContentIndex: Int,
    lookaheadContentCount: Int = 2,
    lookbehindContentCount: Int = 2,
    startPosition: Int = AdsConfig.NATIVE_AD_START_POSITION,
    interval: Int = AdsConfig.NATIVE_AD_INTERVAL,
): List<Int> {
    if (itemCount <= 0 || currentContentIndex < 0) return emptyList()
    val safeStart = maxOf(1, startPosition)
    val safeInterval = maxOf(1, interval)
    val minTrigger = currentContentIndex - maxOf(0, lookbehindContentCount)
    val maxTrigger = currentContentIndex + maxOf(0, lookaheadContentCount)

    return computeNativeAdSlotIndices(
        itemCount = itemCount,
        startPosition = safeStart,
        interval = safeInterval,
    ).filter { slotIndex ->
        val triggerIndex = safeStart + slotIndex * safeInterval - 1
        triggerIndex in minTrigger..maxTrigger
    }
}

fun computeContentIndexForDisplayPosition(
    displayItems: List<FeedItemWithAds<*>>,
    position: Int,
): Int {
    if (position !in displayItems.indices) return -1
    if (displayItems[position] !is FeedItemWithAds.Content) return -1
    var contentIndex = 0
    for (i in 0 until position) {
        if (displayItems[i] is FeedItemWithAds.Content) {
            contentIndex++
        }
    }
    return contentIndex
}

fun <T> mergeContentWithLoadedAds(
    items: List<T>,
    loadedSlotIndices: Set<Int>,
    adsEnabled: Boolean,
    startPosition: Int = AdsConfig.NATIVE_AD_START_POSITION,
    interval: Int = AdsConfig.NATIVE_AD_INTERVAL,
): List<FeedItemWithAds<T>> {
    if (items.isEmpty()) return emptyList()
    if (!adsEnabled || loadedSlotIndices.isEmpty()) {
        return items.map { FeedItemWithAds.Content(it) }
    }

    val safeStart = maxOf(1, startPosition)
    val safeInterval = maxOf(1, interval)
    val merged = ArrayList<FeedItemWithAds<T>>(items.size + loadedSlotIndices.size)

    for (i in items.indices) {
        merged.add(FeedItemWithAds.Content(items[i]))
        val count = i + 1
        if (count == safeStart || (count > safeStart && (count - safeStart) % safeInterval == 0)) {
            val slotIndex = if (count == safeStart) 0 else (count - safeStart) / safeInterval
            if (loadedSlotIndices.contains(slotIndex)) {
                merged.add(FeedItemWithAds.NativeAdSlot(slotIndex))
            }
        }
    }
    return merged
}

class LoadedNativeAd(
    val slotIndex: Int,
    val helper: NativeAdHelper,
    val nativeAd: NativeAd?,
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

class NativeAdSlotPool(
    private val context: Context,
    private val lookaheadContentCount: Int = 2,
    private val onAdsChanged: () -> Unit,
) {
    private val loadedAds = HashMap<Int, LoadedNativeAd>()
    private val activeHelpers = HashMap<Int, NativeAdHelper>()
    private val failedSlotTimestamps = HashMap<Int, Long>()
    private var failedConfigVersion: Int = AdsConfig.adsConfigVersion
    private val mainHandler = Handler(Looper.getMainLooper())
    private var isDestroyed = false

    fun onContentBound(contentIndex: Int, itemCount: Int) {
        if (isDestroyed || itemCount <= 0 || contentIndex < 0) return
        if (!AdInitializer.isNetworkEnabled(AdsConfig.SELECT_MAIN_ADS) &&
            !AdInitializer.isNetworkEnabled(AdsConfig.SELECT_BACKUP_ADS)
        ) {
            return
        }

        val activity = context.findActivity() ?: return
        val lifecycleOwner = activity as? LifecycleOwner ?: return
        if (activity.isFinishing || activity.isDestroyed) return
        if (!AdNetworkUtils.isNetworkAvailable(activity)) return

        val currentConfigVersion = AdsConfig.adsConfigVersion
        if (failedConfigVersion != currentConfigVersion) {
            failedConfigVersion = currentConfigVersion
            failedSlotTimestamps.clear()
        }

        val targetSlots = computeViewportNativeAdSlotIndices(
            itemCount = itemCount,
            currentContentIndex = contentIndex,
            lookaheadContentCount = lookaheadContentCount,
            lookbehindContentCount = LOOKBEHIND_CONTENT_COUNT,
            startPosition = AdsConfig.NATIVE_AD_START_POSITION,
            interval = AdsConfig.NATIVE_AD_INTERVAL,
        )
        if (targetSlots.isEmpty()) return

        var inFlightCount = activeHelpers.keys.count { !loadedAds.containsKey(it) }
        val now = System.currentTimeMillis()

        for (slotIndex in targetSlots) {
            if (inFlightCount >= MAX_CONCURRENT_LOADS) break
            if (activeHelpers.containsKey(slotIndex) || loadedAds.containsKey(slotIndex)) {
                continue
            }
            val failedAt = failedSlotTimestamps[slotIndex]
            if (failedAt != null && (now - failedAt) < FAILED_RETRY_COOLDOWN_MS) {
                continue
            }

            val helper = NativeAdHelper(activity, lifecycleOwner)
            activeHelpers[slotIndex] = helper
            inFlightCount++

            helper.loadAd(
                adUnitId = AdsConfig.MAIN_ADS_NATIVE,
                callback = object : NativeAdCallback {
                    override fun onAdLoaded(nativeAd: NativeAd?) {
                        mainHandler.post {
                            if (isDestroyed ||
                                activity.isFinishing ||
                                activity.isDestroyed ||
                                activeHelpers[slotIndex] !== helper
                            ) {
                                helper.destroyAd()
                                return@post
                            }
                            failedSlotTimestamps.remove(slotIndex)
                            loadedAds[slotIndex] = LoadedNativeAd(
                                slotIndex = slotIndex,
                                helper = helper,
                                nativeAd = nativeAd,
                            )
                            onAdsChanged()
                        }
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        mainHandler.post {
                            if (activeHelpers[slotIndex] === helper) {
                                activeHelpers.remove(slotIndex)
                                loadedAds.remove(slotIndex)
                                failedSlotTimestamps[slotIndex] = System.currentTimeMillis()
                            }
                        }
                    }
                },
            )
        }
    }

    fun ensureSlotsLoaded(itemCount: Int) {
        onContentBound(contentIndex = 0, itemCount = itemCount)
    }

    fun getLoadedAd(slotIndex: Int): LoadedNativeAd? = loadedAds[slotIndex]

    fun getLoadedSlotIndices(): Set<Int> = loadedAds.keys.toSet()

    fun hasLoadedAds(): Boolean = loadedAds.isNotEmpty()

    fun destroyAll() {
        isDestroyed = true
        mainHandler.removeCallbacksAndMessages(null)
        for (helper in activeHelpers.values) {
            try {
                helper.destroyAd()
            } catch (_: Exception) {
            }
        }
        activeHelpers.clear()
        loadedAds.clear()
        failedSlotTimestamps.clear()
    }

    private companion object {
        const val MAX_CONCURRENT_LOADS = 2
        const val FAILED_RETRY_COOLDOWN_MS = 60_000L
        const val LOOKBEHIND_CONTENT_COUNT = 2
    }
}
