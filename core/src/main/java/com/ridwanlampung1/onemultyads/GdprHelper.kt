package com.ridwanlampung1.onemultyads

import android.app.Activity
import android.content.Context
import com.google.android.ump.ConsentDebugSettings
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.FormError
import com.google.android.ump.UserMessagingPlatform

class GdprHelper private constructor(context: Context) {

    private val consentInformation: ConsentInformation =
        UserMessagingPlatform.getConsentInformation(context)

    @Volatile
    private var consentFallbackAllowed: Boolean = false

    /**
     * Mengecek apakah aplikasi sudah boleh meminta (request/load) iklan
     * berdasarkan status izin dari pengguna.
     */
    val canRequestAds: Boolean
        get() = consentInformation.canRequestAds() || consentFallbackAllowed

    /**
     * Mengecek apakah tombol "Privacy Settings" wajib ditampilkan di menu aplikasi
     * (wajib untuk kepatuhan Google Play jika pengguna berada di wilayah EEA/UK).
     */
    val isPrivacyOptionsRequired: Boolean
        get() = consentInformation.privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    /**
     * Meminta informasi persetujuan (consent) ke server Google dan langsung menampilkan
     * formulir GDPR jika diwajibkan.
     *
     * @param activity Activity pemanggil (biasanya SplashActivity)
     * @param testDeviceId Optional: masukkan Hashed Device ID dari Logcat jika ingin menguji dialog GDPR
     * @param onComplete Callback saat proses selesai (baik berhasil ataupun error)
     */
    fun gatherConsent(
        activity: Activity,
        testDeviceId: String? = null,
        onComplete: (error: FormError?) -> Unit
    ) {
        val paramsBuilder = ConsentRequestParameters.Builder()

        val cleanTestDeviceId = testDeviceId?.trim().orEmpty()
        if (AdNetworkUtils.isHostAppDebuggable(activity) && cleanTestDeviceId.isNotEmpty()) {
            val debugSettings = ConsentDebugSettings.Builder(activity)
                .setDebugGeography(ConsentDebugSettings.DebugGeography.DEBUG_GEOGRAPHY_EEA)
                .addTestDeviceHashedId(cleanTestDeviceId)
                .build()
            paramsBuilder.setConsentDebugSettings(debugSettings)
        }

        val params = paramsBuilder.build()

        consentInformation.requestConsentInfoUpdate(
            activity,
            params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
                    if (consentInformation.canRequestAds()) {
                        consentFallbackAllowed = false
                    } else if (formError != null) {
                        consentFallbackAllowed = true
                    }
                    activity.runOnUiThread { onComplete(formError) }
                }
            },
            { requestConsentError ->
                consentFallbackAllowed = true
                activity.runOnUiThread { onComplete(requestConsentError) }
            }
        )
    }

    /**
     * Menampilkan kembali form pengaturan privasi jika pengguna ingin
     * mengubah izin yang sebelumnya sudah diberikan (biasanya dipanggil dari menu).
     */
    fun showPrivacyOptionsForm(
        activity: Activity,
        onDismiss: (error: FormError?) -> Unit
    ) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError ->
            activity.runOnUiThread { onDismiss(formError) }
        }
    }

    /**
     * Reset status consent (khusus keperluan debugging/testing).
     */
    fun resetConsent() {
        consentFallbackAllowed = false
        consentInformation.reset()
    }

    companion object {
        @Volatile
        private var instance: GdprHelper? = null

        fun getInstance(context: Context): GdprHelper =
            instance ?: synchronized(this) {
                instance ?: GdprHelper(context.applicationContext).also {
                    instance = it
                }
            }
    }
}
