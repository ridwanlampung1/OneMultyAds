package com.ridwanlampung1.onemultyads

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
            nativeAdStartPosition = 2,
            nativeAdInterval = 8,
        )

        assertEquals("ADMOB", AdsConfig.SELECT_MAIN_ADS)
        assertEquals("PANGLE", AdsConfig.SELECT_BACKUP_ADS)
        assertEquals("9000001", AdsConfig.BACKUP_ADS_BANNER)
        assertEquals("9000002", AdsConfig.BACKUP_ADS_INTER)
        assertEquals("9000003", AdsConfig.BACKUP_ADS_NATIVE)
        assertEquals("9000004", AdsConfig.BACKUP_ADS_REWARD)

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
                  "select_backup_ads": "LIFTOFF",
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
        assertEquals(4, AdsConfig.NATIVE_AD_START_POSITION)
        assertEquals(10, AdsConfig.NATIVE_AD_INTERVAL)

        // Flat JSON using alternate keys
        val flat = JSONObject(
            """
            {
              "select_main_ads": "NONE",
              "select_backup_ads": "OFF",
              "main_ads_inter": "ca-app-pub-123/99",
              "pangle_ads_inter": "999",
              "native_ad_start_index": 2
            }
            """.trimIndent()
        )
        AdsConfig.updateFromAdsJson(flat)
        assertEquals("NONE", AdsConfig.SELECT_MAIN_ADS)
        assertEquals("OFF", AdsConfig.SELECT_BACKUP_ADS)
        assertEquals("ca-app-pub-123/99", AdsConfig.MAIN_ADS_INTER)
        assertEquals("999", AdsConfig.PANGLE_ADS_INTER)
        assertEquals(2, AdsConfig.NATIVE_AD_START_POSITION)
    }

    @Test
    fun testAdsConfigVersionIncrementsOnlyOnActualChange() {
        AdsConfig.configure(selectMainAds = "ADMOB")
        val startVersion = AdsConfig.adsConfigVersion

        AdsConfig.updateFromAdsJson(JSONObject("""{"select_main_ads": "ADMOB"}"""))
        assertEquals(startVersion, AdsConfig.adsConfigVersion)

        AdsConfig.updateFromAdsJson(JSONObject("""{"select_main_ads": "PANGLE"}"""))
        assertEquals(startVersion + 1, AdsConfig.adsConfigVersion)

        AdsConfig.updateFromAdsJson(JSONObject("""{"main_ads_native": "ca-app-pub-123/456"}"""))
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
                failedNetwork = "PANGLE",
                failedUnitId = "980099802",
                backupNetwork = "ADMOB",
                backupUnitId = "ca-app-pub-111/222",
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
