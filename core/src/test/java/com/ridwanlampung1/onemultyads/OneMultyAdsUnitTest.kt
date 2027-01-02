package com.ridwanlampung1.onemultyads

import android.app.Activity
import android.content.Context
import com.ridwanlampung1.onemultyads.spi.AdNetworkProvider
import com.ridwanlampung1.onemultyads.spi.AdNetworkRegistry
import com.ridwanlampung1.onemultyads.spi.BannerLoadListener
import com.ridwanlampung1.onemultyads.spi.InterstitialLoadListener
import com.ridwanlampung1.onemultyads.spi.NativeLoadListener
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class OneMultyAdsUnitTest {

    @Before
    fun setUp() {
        AdsConfig.reset()
    }

    @After
    fun tearDown() {
        AdsConfig.reset()
        AdNetworkRegistry.unregister("CUSTOM_TEST")
    }

    @Test
    fun testConfigureAndDynamicBackupGetters() {
        AdsConfig.configure(
            selectMainAds = "ADMOB",
            selectBackupAds = "PANGLE",
            admobAppId = "ca-app-pub-111~222",
            admobBannerId = "ca-app-pub-111/100",
            admobInterId = "ca-app-pub-111/200",
            admobNativeId = "ca-app-pub-111/300",
            admobRewardId = "ca-app-pub-111/400",
            pangleAppId = "8000001",
            pangleBannerId = "9000001",
            pangleInterId = "9000002",
            pangleNativeId = "9000003",
            pangleRewardId = "9000004",
            inmobiAccountId = "inmobi_acc_123",
            inmobiBannerId = "10000000001",
            inmobiInterId = "10000000002",
            inmobiNativeId = "10000000003",
            inmobiRewardId = "10000000004",
            vungleAppId = "vungle_app_abc",
            vungleBannerId = "BANNER_001",
            vungleInterId = "INTER_001",
            vungleNativeId = "NATIVE_001",
            vungleRewardId = "REWARD_001",
            nativeAdStartPosition = 2,
            nativeAdInterval = 8,
        )

        assertEquals("ADMOB", AdsConfig.SELECT_MAIN_ADS)
        assertEquals("PANGLE", AdsConfig.SELECT_BACKUP_ADS)
        assertEquals("9000001", AdsConfig.BACKUP_ADS_BANNER)
        assertEquals("9000002", AdsConfig.BACKUP_ADS_INTER)
        assertEquals("9000003", AdsConfig.BACKUP_ADS_NATIVE)
        assertEquals("9000004", AdsConfig.BACKUP_ADS_REWARD)

        AdsConfig.configure(selectMainAds = "ADMOB", selectBackupAds = "INMOBI")
        assertEquals("INMOBI", AdsConfig.SELECT_BACKUP_ADS)
        assertEquals("10000000001", AdsConfig.BACKUP_ADS_BANNER)
        assertEquals("10000000002", AdsConfig.BACKUP_ADS_INTER)
        assertEquals("10000000003", AdsConfig.BACKUP_ADS_NATIVE)
        assertEquals("10000000004", AdsConfig.BACKUP_ADS_REWARD)

        AdsConfig.configure(selectMainAds = "ADMOB", selectBackupAds = "LIFTOFF")
        assertEquals("VUNGLE", AdsConfig.SELECT_BACKUP_ADS)
        assertEquals("BANNER_001", AdsConfig.BACKUP_ADS_BANNER)
        assertEquals("INTER_001", AdsConfig.BACKUP_ADS_INTER)
        assertEquals("NATIVE_001", AdsConfig.BACKUP_ADS_NATIVE)
        assertEquals("REWARD_001", AdsConfig.BACKUP_ADS_REWARD)

        AdsConfig.configure(selectMainAds = "PANGLE", selectBackupAds = "ADMOB")
        assertEquals("ca-app-pub-111/100", AdsConfig.BACKUP_ADS_BANNER)
        assertEquals("ca-app-pub-111/200", AdsConfig.BACKUP_ADS_INTER)
        assertEquals("ca-app-pub-111/300", AdsConfig.BACKUP_ADS_NATIVE)
        assertEquals("ca-app-pub-111/400", AdsConfig.BACKUP_ADS_REWARD)
    }

    @Test
    fun testUpdateFromAdsJsonNormalizesNetworksAndHandlesWrapper() {
        val wrapper = JSONObject(
            """
            {
              "Ads": [
                {
                  "select_main_ads": "META",
                  "select_backup_ads": "UNKNOWN_NET",
                  "admob_app_id": "ca-app-pub-123~456",
                  "main_ads_banner": "ca-app-pub-123/1",
                  "main_ads_intertitial": "ca-app-pub-123/2",
                  "main_ads_native": "ca-app-pub-123/3",
                  "main_ads_reward": "ca-app-pub-123/4",
                  "pangle_ads_app_id": "801",
                  "pangle_ads_banner": "901",
                  "pangle_ads_intertitial": "902",
                  "pangle_ads_native": "903",
                  "pangle_ads_reward": "904",
                  "inmobi_account_id": "acc_999",
                  "inmobi_ads_banner": "1700000000001",
                  "inmobi_ads_intertitial": "1700000000002",
                  "inmobi_ads_native": "1700000000003",
                  "inmobi_ads_reward": "1700000000004",
                  "vungle_app_id": "vungle_777",
                  "vungle_ads_banner": "V_BANNER",
                  "vungle_ads_intertitial": "V_INTER",
                  "vungle_ads_native": "V_NATIVE",
                  "vungle_ads_reward": "V_REWARD",
                  "native_ad_start_position": 4,
                  "native_ad_interval": 10
                }
              ]
            }
            """.trimIndent()
        )
        AdsConfig.updateFromAdsJson(wrapper)
        assertEquals("ADMOB", AdsConfig.SELECT_MAIN_ADS)
        assertEquals("PANGLE", AdsConfig.SELECT_BACKUP_ADS)
        assertEquals("ca-app-pub-123~456", AdsConfig.ADMOB_APP_ID)
        assertEquals("ca-app-pub-123/2", AdsConfig.MAIN_ADS_INTER)
        assertEquals("902", AdsConfig.PANGLE_ADS_INTER)
        assertEquals("acc_999", AdsConfig.INMOBI_ACCOUNT_ID)
        assertEquals("1700000000001", AdsConfig.INMOBI_ADS_BANNER)
        assertEquals("1700000000002", AdsConfig.INMOBI_ADS_INTER)
        assertEquals("1700000000003", AdsConfig.INMOBI_ADS_NATIVE)
        assertEquals("1700000000004", AdsConfig.INMOBI_ADS_REWARD)
        assertEquals("vungle_777", AdsConfig.VUNGLE_APP_ID)
        assertEquals("V_BANNER", AdsConfig.VUNGLE_ADS_BANNER)
        assertEquals("V_INTER", AdsConfig.VUNGLE_ADS_INTER)
        assertEquals("V_NATIVE", AdsConfig.VUNGLE_ADS_NATIVE)
        assertEquals("V_REWARD", AdsConfig.VUNGLE_ADS_REWARD)
        assertEquals(4, AdsConfig.NATIVE_AD_START_POSITION)
        assertEquals(10, AdsConfig.NATIVE_AD_INTERVAL)

        // Flat JSON using alternate keys
        val flat = JSONObject(
            """
            {
              "select_main_ads": "INMOBI",
              "select_backup_ads": "OFF",
              "main_ads_inter": "ca-app-pub-123/99",
              "pangle_ads_inter": "999",
              "inmobi_ads_inter": "1700000000099",
              "native_ad_start_index": 2
            }
            """.trimIndent()
        )
        AdsConfig.updateFromAdsJson(flat)
        assertEquals("INMOBI", AdsConfig.SELECT_MAIN_ADS)
        assertEquals("OFF", AdsConfig.SELECT_BACKUP_ADS)
        assertEquals("ca-app-pub-123/99", AdsConfig.MAIN_ADS_INTER)
        assertEquals("999", AdsConfig.PANGLE_ADS_INTER)
        assertEquals("1700000000099", AdsConfig.INMOBI_ADS_INTER)
        assertEquals(2, AdsConfig.NATIVE_AD_START_POSITION)

        // Liftoff alias JSON keys normalize to VUNGLE
        val liftoffJson = JSONObject(
            """
            {
              "select_main_ads": "LIFTOFF",
              "select_backup_ads": "VUNGLE",
              "liftoff_app_id": "liftoff_app_888",
              "liftoff_banner": "L_BANNER",
              "liftoff_inter": "L_INTER",
              "liftoff_native": "L_NATIVE",
              "liftoff_reward": "L_REWARD"
            }
            """.trimIndent()
        )
        AdsConfig.updateFromAdsJson(liftoffJson)
        assertEquals("VUNGLE", AdsConfig.SELECT_MAIN_ADS)
        assertEquals("VUNGLE", AdsConfig.SELECT_BACKUP_ADS)
        assertEquals("liftoff_app_888", AdsConfig.VUNGLE_APP_ID)
        assertEquals("L_BANNER", AdsConfig.VUNGLE_ADS_BANNER)
        assertEquals("L_INTER", AdsConfig.VUNGLE_ADS_INTER)
        assertEquals("L_NATIVE", AdsConfig.VUNGLE_ADS_NATIVE)
        assertEquals("L_REWARD", AdsConfig.VUNGLE_ADS_REWARD)
    }

    @Test
    fun testAdsConfigVersionIncrementsOnlyOnActualChange() {
        AdsConfig.configure(selectMainAds = "ADMOB")
        val startVersion = AdsConfig.adsConfigVersion

        AdsConfig.updateFromAdsJson(JSONObject("""{"select_main_ads": "ADMOB"}"""))
        assertEquals(startVersion, AdsConfig.adsConfigVersion)

        AdsConfig.updateFromAdsJson(JSONObject("""{"select_main_ads": "INMOBI"}"""))
        assertEquals(startVersion + 1, AdsConfig.adsConfigVersion)

        AdsConfig.updateFromAdsJson(JSONObject("""{"inmobi_ads_banner": "1700000000010"}"""))
        assertEquals(startVersion + 2, AdsConfig.adsConfigVersion)
    }

    @Test
    fun testAdPolicyHelperValidationAndFallbackRules() {
        assertTrue(AdPolicyHelper.isValidAdMobUnitId("ca-app-pub-3940256099942544/9214589741"))
        assertFalse(AdPolicyHelper.isValidAdMobUnitId("ca-app-pub-3940256099942544/9214589741x"))
        assertFalse(AdPolicyHelper.isValidAdMobUnitId("980099802"))
        assertFalse(AdPolicyHelper.isValidAdMobUnitId(""))

        // Primary keeps trailing 'x' so it fails fast locally into backup
        val primaryInvalid = AdPolicyHelper.resolveAdMobUnitId(
            requestedUnitId = "ca-app-pub-3940256099942544/9214589741x",
            defaultUnitId = "ca-app-pub-3940256099942544/9214589741x",
            isBackup = false,
        )
        assertEquals("ca-app-pub-3940256099942544/9214589741x", primaryInvalid)
        assertFalse(AdPolicyHelper.isValidAdMobUnitId(primaryInvalid))

        // Backup strips trailing 'x' and validates cleanly
        val backupValid = AdPolicyHelper.resolveAdMobUnitId(
            requestedUnitId = "ca-app-pub-3940256099942544/9214589741x",
            defaultUnitId = "ca-app-pub-3940256099942544/9214589741x",
            isBackup = true,
        )
        assertEquals("ca-app-pub-3940256099942544/9214589741", backupValid)
        assertTrue(AdPolicyHelper.isValidAdMobUnitId(backupValid))

        // Pangle slot skips AdMob IDs and strips trailing 'x'
        assertEquals(
            "980088188",
            AdPolicyHelper.resolvePangleSlotId(
                requestedSlotId = "ca-app-pub-3940256099942544/1033173712",
                backupSlotId = "980088188x",
                defaultSlotId = "980099802",
            ),
        )

        // InMobi placement parsing (valid Long, skips AdMob ID, strips trailing 'x', rejects invalid/negative)
        assertEquals(
            1700000000001L,
            AdPolicyHelper.resolveInMobiPlacementId(
                requestedPlacementId = "ca-app-pub-3940256099942544/1033173712",
                backupPlacementId = "1700000000001x",
                defaultPlacementId = "1700000000002",
            ),
        )
        assertEquals(
            1700000000002L,
            AdPolicyHelper.resolveInMobiPlacementId(
                requestedPlacementId = "",
                backupPlacementId = "",
                defaultPlacementId = "1700000000002",
            ),
        )
        assertNull(
            AdPolicyHelper.resolveInMobiPlacementId(
                requestedPlacementId = "not-a-number",
                backupPlacementId = "1700000000001",
                defaultPlacementId = "1700000000002",
            ),
        )
        assertNull(
            AdPolicyHelper.resolveInMobiPlacementId(
                requestedPlacementId = "-5",
                backupPlacementId = "",
                defaultPlacementId = "",
            ),
        )
        assertNull(
            AdPolicyHelper.resolveInMobiPlacementId(
                requestedPlacementId = "0",
                backupPlacementId = "",
                defaultPlacementId = "",
            ),
        )

        // Vungle placement ID skips AdMob IDs and strips trailing 'x'
        assertEquals(
            "VUNGLE_BANNER_01",
            AdPolicyHelper.resolveVunglePlacementId(
                requestedPlacementId = "ca-app-pub-3940256099942544/1033173712",
                backupPlacementId = "VUNGLE_BANNER_01x",
                defaultPlacementId = "VUNGLE_DEFAULT",
            ),
        )

        assertTrue(
            AdPolicyHelper.canFallbackToBackup(
                isBackup = false,
                failedNetwork = "ADMOB",
                failedUnitId = "ca-app-pub-111/222",
                backupNetwork = "VUNGLE",
                backupUnitId = "VUNGLE_BANNER_01",
            )
        )
        assertFalse(
            AdPolicyHelper.canFallbackToBackup(
                isBackup = false,
                failedNetwork = "VUNGLE",
                failedUnitId = "VUNGLE_BANNER_01",
                backupNetwork = "VUNGLE",
                backupUnitId = "VUNGLE_BANNER_01x",
            )
        )

        assertTrue(
            AdPolicyHelper.canFallbackToBackup(
                isBackup = false,
                failedNetwork = "ADMOB",
                failedUnitId = "ca-app-pub-111/222",
                backupNetwork = "PANGLE",
                backupUnitId = "980099802",
            )
        )
        assertTrue(
            AdPolicyHelper.canFallbackToBackup(
                isBackup = false,
                failedNetwork = "ADMOB",
                failedUnitId = "ca-app-pub-111/222",
                backupNetwork = "INMOBI",
                backupUnitId = "1700000000001",
            )
        )
        assertTrue(
            AdPolicyHelper.canFallbackToBackup(
                isBackup = false,
                failedNetwork = "INMOBI",
                failedUnitId = "1700000000001",
                backupNetwork = "ADMOB",
                backupUnitId = "ca-app-pub-111/222",
            )
        )
        assertFalse(
            AdPolicyHelper.canFallbackToBackup(
                isBackup = false,
                failedNetwork = "INMOBI",
                failedUnitId = "1700000000001",
                backupNetwork = "INMOBI",
                backupUnitId = "1700000000001x",
            )
        )
        assertFalse(
            AdPolicyHelper.canFallbackToBackup(
                isBackup = false,
                failedNetwork = "PANGLE",
                failedUnitId = "980099802",
                backupNetwork = "PANGLE",
                backupUnitId = "980099802",
            )
        )
        assertFalse(
            AdPolicyHelper.canFallbackToBackup(
                isBackup = false,
                failedNetwork = "ADMOB",
                failedUnitId = "ca-app-pub-111/222",
                backupNetwork = "NONE",
                backupUnitId = "980099802",
            )
        )
        assertFalse(
            AdPolicyHelper.canFallbackToBackup(
                isBackup = true,
                failedNetwork = "ADMOB",
                failedUnitId = "ca-app-pub-111/222",
                backupNetwork = "PANGLE",
                backupUnitId = "980099802",
            )
        )
    }

    @Test
    fun testAdNetworkRegistryAvailabilityAndManualRegistration() {
        assertTrue(AdNetworkRegistry.isAvailable("ADMOB"))
        assertTrue(AdNetworkRegistry.isAvailable("admob"))
        assertEquals("VUNGLE", AdNetworkRegistry.canonicalNetworkName("LIFTOFF"))
        assertEquals("VUNGLE", AdNetworkRegistry.canonicalNetworkName("liftoff_monetize"))
        assertEquals("VUNGLE", AdNetworkRegistry.canonicalNetworkName("liftoff_vungle"))
        assertEquals("VUNGLE", AdNetworkRegistry.canonicalNetworkName("vungle"))
        assertFalse(AdNetworkRegistry.isAvailable("NONE"))
        assertFalse(AdNetworkRegistry.isAvailable("OFF"))
        assertFalse(AdNetworkRegistry.isAvailable("UNKNOWN_NET"))
        assertNull(AdNetworkRegistry.getProvider("UNKNOWN_NET"))

        val fakeProvider = object : AdNetworkProvider {
            override val networkName: String = "CUSTOM_TEST"
            override fun hasInitCredentials(): Boolean = true
            override fun isSdkInitialized(): Boolean = true
            override fun initialize(context: Context, onDone: (Boolean) -> Unit) = onDone(true)
            override fun getBannerUnitId(): String = "banner_1"
            override fun getInterstitialUnitId(): String = "inter_1"
            override fun getNativeUnitId(): String = "native_1"
            override fun loadBanner(activity: Activity, adUnitId: String, isBackup: Boolean, listener: BannerLoadListener) {}
            override fun loadInterstitial(context: Context, adUnitId: String, isBackup: Boolean, listener: InterstitialLoadListener) {}
            override fun loadNative(activity: Activity, adUnitId: String, isBackup: Boolean, listener: NativeLoadListener) {}
        }

        AdNetworkRegistry.register(fakeProvider)
        assertTrue(AdNetworkRegistry.isAvailable("custom_test"))
        assertNotNull(AdNetworkRegistry.getProvider("CUSTOM_TEST"))
        assertEquals("banner_1", AdNetworkRegistry.getProvider("CUSTOM_TEST")?.getBannerUnitId())

        AdNetworkRegistry.unregister("CUSTOM_TEST")
        assertFalse(AdNetworkRegistry.isAvailable("CUSTOM_TEST"))
    }

    @Test
    fun testNativeAdSlotCalculationViewportAndMerge() {
        assertEquals(listOf(0, 1, 2), computeNativeAdSlotIndices(itemCount = 25, startPosition = 2, interval = 10))
        assertEquals(emptyList<Int>(), computeNativeAdSlotIndices(itemCount = 1, startPosition = 2, interval = 10))

        assertEquals(
            listOf(0),
            computeViewportNativeAdSlotIndices(
                itemCount = 50,
                currentContentIndex = 0,
                lookaheadContentCount = 2,
                lookbehindContentCount = 2,
                startPosition = 2,
                interval = 10,
            )
        )
        assertEquals(
            listOf(1),
            computeViewportNativeAdSlotIndices(
                itemCount = 50,
                currentContentIndex = 8,
                lookaheadContentCount = 4,
                lookbehindContentCount = 2,
                startPosition = 2,
                interval = 10,
            )
        )

        val items = (1..25).toList()
        val mergedLoaded = mergeContentWithLoadedAds(
            items = items,
            loadedSlotIndices = setOf(0, 1, 2),
            adsEnabled = true,
            startPosition = 2,
            interval = 10,
        )
        assertEquals(28, mergedLoaded.size)
        assertEquals(FeedItemWithAds.Content(1), mergedLoaded[0])
        assertEquals(FeedItemWithAds.Content(2), mergedLoaded[1])
        assertEquals(FeedItemWithAds.NativeAdSlot(0), mergedLoaded[2])
        assertEquals(0, computeContentIndexForDisplayPosition(mergedLoaded, 0))
        assertEquals(1, computeContentIndexForDisplayPosition(mergedLoaded, 1))
        assertEquals(-1, computeContentIndexForDisplayPosition(mergedLoaded, 2))
        assertEquals(2, computeContentIndexForDisplayPosition(mergedLoaded, 3))

        val mergedDisabled = mergeContentWithLoadedAds(
            items = items,
            loadedSlotIndices = setOf(0, 1, 2),
            adsEnabled = false,
            startPosition = 2,
            interval = 10,
        )
        assertEquals(25, mergedDisabled.size)
        assertTrue(mergedDisabled.all { it is FeedItemWithAds.Content })
    }
}
