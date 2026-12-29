package com.ridwanlampung1.onemultyads

import org.json.JSONObject

object AdsConfig {
    @Volatile
    var SELECT_MAIN_ADS: String = "ADMOB"

    @Volatile
    var SELECT_BACKUP_ADS: String = "PANGLE"

    // AdMob (optional override; if blank, AdInitializer reads com.google.android.gms.ads.APPLICATION_ID from manifest)
    @Volatile
    var ADMOB_APP_ID: String = ""

    @Volatile
    var MAIN_ADS_BANNER: String = ""

    @Volatile
    var MAIN_ADS_INTER: String = ""

    @Volatile
    var MAIN_ADS_NATIVE: String = ""

    @Volatile
    var MAIN_ADS_REWARD: String = ""

    // Pangle
    @Volatile
    var PANGLE_ADS_APP_ID: String = ""

    @Volatile
    var PANGLE_ADS_BANNER: String = ""

    @Volatile
    var PANGLE_ADS_INTER: String = ""

    @Volatile
    var PANGLE_ADS_NATIVE: String = ""

    @Volatile
    var PANGLE_ADS_REWARD: String = ""

    // Native ad feed spacing
    @Volatile
    var NATIVE_AD_START_POSITION: Int = 3

    @Volatile
    var NATIVE_AD_INTERVAL: Int = 15

    // Optional explicit debug flag (in addition to host app FLAG_DEBUGGABLE)
    @Volatile
    var DEBUG_MODE: Boolean = false

    @Volatile
    var adsConfigVersion: Int = 0

    // Dynamic backup ad unit IDs based on SELECT_BACKUP_ADS
    val BACKUP_ADS_BANNER: String
        get() = when (SELECT_BACKUP_ADS.uppercase()) {
            "ADMOB" -> MAIN_ADS_BANNER
            "PANGLE" -> PANGLE_ADS_BANNER
            else -> MAIN_ADS_BANNER
        }

    val BACKUP_ADS_INTER: String
        get() = when (SELECT_BACKUP_ADS.uppercase()) {
            "ADMOB" -> MAIN_ADS_INTER
            "PANGLE" -> PANGLE_ADS_INTER
            else -> MAIN_ADS_INTER
        }

    val BACKUP_ADS_NATIVE: String
        get() = when (SELECT_BACKUP_ADS.uppercase()) {
            "ADMOB" -> MAIN_ADS_NATIVE
            "PANGLE" -> PANGLE_ADS_NATIVE
            else -> MAIN_ADS_NATIVE
        }

    val BACKUP_ADS_REWARD: String
        get() = when (SELECT_BACKUP_ADS.uppercase()) {
            "ADMOB" -> MAIN_ADS_REWARD
            "PANGLE" -> PANGLE_ADS_REWARD
            else -> MAIN_ADS_REWARD
        }

    private fun normalizeAdNetwork(raw: String?, fallback: String): String {
        val normalized = raw?.trim()?.uppercase().orEmpty()
        return when (normalized) {
            "ADMOB", "PANGLE", "NONE", "OFF" -> normalized
            else -> fallback
        }
    }

    private fun captureState(): List<Any> = listOf(
        SELECT_MAIN_ADS,
        SELECT_BACKUP_ADS,
        ADMOB_APP_ID,
        MAIN_ADS_BANNER,
        MAIN_ADS_INTER,
        MAIN_ADS_NATIVE,
        MAIN_ADS_REWARD,
        PANGLE_ADS_APP_ID,
        PANGLE_ADS_BANNER,
        PANGLE_ADS_INTER,
        PANGLE_ADS_NATIVE,
        PANGLE_ADS_REWARD,
        NATIVE_AD_START_POSITION,
        NATIVE_AD_INTERVAL,
    )

    fun configure(
        selectMainAds: String? = null,
        selectBackupAds: String? = null,
        admobAppId: String? = null,
        admobBannerId: String? = null,
        admobInterId: String? = null,
        admobNativeId: String? = null,
        admobRewardId: String? = null,
        pangleAppId: String? = null,
        pangleBannerId: String? = null,
        pangleInterId: String? = null,
        pangleNativeId: String? = null,
        pangleRewardId: String? = null,
        nativeAdStartPosition: Int? = null,
        nativeAdInterval: Int? = null,
        debugMode: Boolean? = null,
    ) {
        val prevState = captureState()

        if (selectMainAds != null) {
            SELECT_MAIN_ADS = normalizeAdNetwork(selectMainAds, fallback = "ADMOB")
        }
        if (selectBackupAds != null) {
            SELECT_BACKUP_ADS = normalizeAdNetwork(selectBackupAds, fallback = "PANGLE")
        }
        if (admobAppId != null) ADMOB_APP_ID = admobAppId.trim()
        if (admobBannerId != null) MAIN_ADS_BANNER = admobBannerId.trim()
        if (admobInterId != null) MAIN_ADS_INTER = admobInterId.trim()
        if (admobNativeId != null) MAIN_ADS_NATIVE = admobNativeId.trim()
        if (admobRewardId != null) MAIN_ADS_REWARD = admobRewardId.trim()
        if (pangleAppId != null) PANGLE_ADS_APP_ID = pangleAppId.trim()
        if (pangleBannerId != null) PANGLE_ADS_BANNER = pangleBannerId.trim()
        if (pangleInterId != null) PANGLE_ADS_INTER = pangleInterId.trim()
        if (pangleNativeId != null) PANGLE_ADS_NATIVE = pangleNativeId.trim()
        if (pangleRewardId != null) PANGLE_ADS_REWARD = pangleRewardId.trim()
        if (nativeAdStartPosition != null) NATIVE_AD_START_POSITION = maxOf(1, nativeAdStartPosition)
        if (nativeAdInterval != null) NATIVE_AD_INTERVAL = maxOf(1, nativeAdInterval)
        if (debugMode != null) DEBUG_MODE = debugMode

        if (prevState != captureState()) {
            adsConfigVersion++
        }
    }

    /**
     * Updates configuration from a JSONObject.
     * Supports either a flat config object or a wrapper object containing an `"Ads"` array
     * (reads the first element of `"Ads"` if present).
     */
    fun updateFromAdsJson(json: JSONObject) {
        val adsObj = json.optJSONArray("Ads")?.optJSONObject(0) ?: json
        val prevState = captureState()

        if (adsObj.has("select_main_ads")) {
            SELECT_MAIN_ADS = normalizeAdNetwork(
                adsObj.optString("select_main_ads", SELECT_MAIN_ADS),
                fallback = "ADMOB",
            )
        }
        if (adsObj.has("select_backup_ads")) {
            SELECT_BACKUP_ADS = normalizeAdNetwork(
                adsObj.optString("select_backup_ads", SELECT_BACKUP_ADS),
                fallback = "PANGLE",
            )
        }

        // AdMob Ads
        if (adsObj.has("admob_app_id")) {
            ADMOB_APP_ID = adsObj.optString("admob_app_id", ADMOB_APP_ID).trim()
        }
        if (adsObj.has("main_ads_banner")) {
            MAIN_ADS_BANNER = adsObj.optString("main_ads_banner", MAIN_ADS_BANNER).trim()
        }
        if (adsObj.has("main_ads_native")) {
            MAIN_ADS_NATIVE = adsObj.optString("main_ads_native", MAIN_ADS_NATIVE).trim()
        }
        if (adsObj.has("main_ads_intertitial")) {
            MAIN_ADS_INTER = adsObj.optString("main_ads_intertitial", MAIN_ADS_INTER).trim()
        } else if (adsObj.has("main_ads_inter")) {
            MAIN_ADS_INTER = adsObj.optString("main_ads_inter", MAIN_ADS_INTER).trim()
        }
        if (adsObj.has("main_ads_reward")) {
            MAIN_ADS_REWARD = adsObj.optString("main_ads_reward", MAIN_ADS_REWARD).trim()
        }

        if (adsObj.has("native_ad_start_position")) {
            NATIVE_AD_START_POSITION = maxOf(
                1,
                adsObj.optInt("native_ad_start_position", NATIVE_AD_START_POSITION),
            )
        } else if (adsObj.has("native_ad_start_index")) {
            NATIVE_AD_START_POSITION = maxOf(
                1,
                adsObj.optInt("native_ad_start_index", NATIVE_AD_START_POSITION),
            )
        }

        if (adsObj.has("native_ad_interval")) {
            NATIVE_AD_INTERVAL = maxOf(
                1,
                adsObj.optInt("native_ad_interval", NATIVE_AD_INTERVAL),
            )
        }

        // Pangle Ads
        if (adsObj.has("pangle_ads_app_id")) {
            PANGLE_ADS_APP_ID = adsObj.optString("pangle_ads_app_id", PANGLE_ADS_APP_ID).trim()
        }
        if (adsObj.has("pangle_ads_banner")) {
            PANGLE_ADS_BANNER = adsObj.optString("pangle_ads_banner", PANGLE_ADS_BANNER).trim()
        }
        if (adsObj.has("pangle_ads_native")) {
            PANGLE_ADS_NATIVE = adsObj.optString("pangle_ads_native", PANGLE_ADS_NATIVE).trim()
        }
        if (adsObj.has("pangle_ads_intertitial")) {
            PANGLE_ADS_INTER = adsObj.optString("pangle_ads_intertitial", PANGLE_ADS_INTER).trim()
        } else if (adsObj.has("pangle_ads_inter")) {
            PANGLE_ADS_INTER = adsObj.optString("pangle_ads_inter", PANGLE_ADS_INTER).trim()
        }
        if (adsObj.has("pangle_ads_reward")) {
            PANGLE_ADS_REWARD = adsObj.optString("pangle_ads_reward", PANGLE_ADS_REWARD).trim()
        }

        if (prevState != captureState()) {
            adsConfigVersion++
        }
    }

    fun notifyConfigChanged() {
        adsConfigVersion++
    }

    fun reset() {
        val prevState = captureState()
        SELECT_MAIN_ADS = "ADMOB"
        SELECT_BACKUP_ADS = "PANGLE"
        ADMOB_APP_ID = ""
        MAIN_ADS_BANNER = ""
        MAIN_ADS_INTER = ""
        MAIN_ADS_NATIVE = ""
        MAIN_ADS_REWARD = ""
        PANGLE_ADS_APP_ID = ""
        PANGLE_ADS_BANNER = ""
        PANGLE_ADS_INTER = ""
        PANGLE_ADS_NATIVE = ""
        PANGLE_ADS_REWARD = ""
        NATIVE_AD_START_POSITION = 3
        NATIVE_AD_INTERVAL = 15
        DEBUG_MODE = false
        if (prevState != captureState()) {
            adsConfigVersion++
        }
    }
}
