package com.ridwanlampung1.onemultyads.spi

import android.app.Activity
import android.content.Context
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import com.google.android.libraries.ads.mobile.sdk.nativead.MediaView
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdView
import com.ridwanlampung1.onemultyads.InterstitialAdCallback
import com.ridwanlampung1.onemultyads.NativeAdCallback

interface LoadedBannerAd {
    fun destroy()
}

interface LoadedInterstitialAd {
    fun show(
        activity: Activity,
        callback: InterstitialAdCallback?,
        onDismissedOnce: () -> Unit,
    )

    fun destroy() {}
}

interface LoadedNativeAdContent {
    fun bind(
        activity: Activity,
        adView: NativeAdView,
        headlineView: TextView?,
        bodyView: TextView?,
        callToActionView: Button?,
        iconView: ImageView?,
        mediaView: MediaView?,
        callback: NativeAdCallback?,
    )

    fun destroy() {}
}

interface BannerLoadListener {
    fun onLoaded(ad: LoadedBannerAd, bannerView: View)
    fun onFailed(errorMessage: String)
    fun onImpression()
    fun onClicked()
}

interface InterstitialLoadListener {
    fun onLoaded(ad: LoadedInterstitialAd)
    fun onFailed(errorMessage: String)
}

interface NativeLoadListener {
    fun onLoaded(ad: LoadedNativeAdContent)
    fun onFailed(errorMessage: String)
}

interface AdNetworkProvider {
    val networkName: String

    fun hasInitCredentials(): Boolean

    fun isSdkInitialized(): Boolean

    fun initialize(context: Context, onDone: (Boolean) -> Unit)

    fun getBannerUnitId(): String

    fun getInterstitialUnitId(): String

    fun getNativeUnitId(): String

    fun loadBanner(
        activity: Activity,
        adUnitId: String,
        isBackup: Boolean,
        listener: BannerLoadListener,
    )

    fun loadInterstitial(
        context: Context,
        adUnitId: String,
        isBackup: Boolean,
        listener: InterstitialLoadListener,
    )

    fun loadNative(
        activity: Activity,
        adUnitId: String,
        isBackup: Boolean,
        listener: NativeLoadListener,
    )
}
