package com.ridwanlampung1.onemultyads.sample

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdView
import com.ridwanlampung1.onemultyads.AdInitializer
import com.ridwanlampung1.onemultyads.AdsConfig
import com.ridwanlampung1.onemultyads.FeedItemWithAds
import com.ridwanlampung1.onemultyads.NativeAdSlotPool
import com.ridwanlampung1.onemultyads.sample.R as AppR
import com.ridwanlampung1.onemultyads.computeContentIndexForDisplayPosition
import com.ridwanlampung1.onemultyads.mergeContentWithLoadedAds

class NativeFeedTestActivity : AppCompatActivity() {

    private lateinit var adapter: SampleFeedAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(AppR.layout.activity_native_feed_test)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(AppR.id.rootFeed)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        findViewById<View>(AppR.id.btnBackFeed).setOnClickListener { finish() }

        val items = (1..25).map { idx -> "Sample Item #$idx" to "Konten contoh baris ke-$idx" }
        val recyclerView = findViewById<RecyclerView>(AppR.id.rvFeed)
        recyclerView.layoutManager = LinearLayoutManager(this)
        adapter = SampleFeedAdapter(this, items)
        recyclerView.adapter = adapter
    }

    override fun onDestroy() {
        if (::adapter.isInitialized) {
            adapter.destroy()
        }
        super.onDestroy()
    }

    private class SampleFeedAdapter(
        activity: AppCompatActivity,
        private val items: List<Pair<String, String>>,
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        private var displayItems: List<FeedItemWithAds<Pair<String, String>>> = emptyList()

        private val adSlotPool = NativeAdSlotPool(
            context = activity,
            lookaheadContentCount = 2,
            onAdsChanged = { rebuildDisplayItems() },
        )

        init {
            rebuildDisplayItems()
            adSlotPool.ensureSlotsLoaded(items.size)
        }

        private fun rebuildDisplayItems() {
            val adsEnabled = AdInitializer.isNetworkEnabled(AdsConfig.SELECT_MAIN_ADS) ||
                AdInitializer.isNetworkEnabled(AdsConfig.SELECT_BACKUP_ADS)
            displayItems = mergeContentWithLoadedAds(
                items = items,
                loadedSlotIndices = adSlotPool.getLoadedSlotIndices(),
                adsEnabled = adsEnabled,
                startPosition = AdsConfig.NATIVE_AD_START_POSITION,
                interval = AdsConfig.NATIVE_AD_INTERVAL,
            )
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = displayItems.size

        override fun getItemViewType(position: Int): Int {
            return when (displayItems[position]) {
                is FeedItemWithAds.Content -> TYPE_CONTENT
                is FeedItemWithAds.NativeAdSlot -> TYPE_AD
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return if (viewType == TYPE_AD) {
                val view = inflater.inflate(com.ridwanlampung1.onemultyads.R.layout.oma_layout_native_small, parent, false)
                AdViewHolder(view)
            } else {
                val view = inflater.inflate(AppR.layout.item_feed_content, parent, false)
                ContentViewHolder(view)
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (val entry = displayItems[position]) {
                is FeedItemWithAds.Content -> {
                    val contentIndex = computeContentIndexForDisplayPosition(displayItems, position)
                    if (contentIndex >= 0) {
                        adSlotPool.onContentBound(contentIndex, items.size)
                    }
                    (holder as ContentViewHolder).bind(entry.data)
                }

                is FeedItemWithAds.NativeAdSlot -> {
                    val loaded = adSlotPool.getLoadedAd(entry.slotIndex)
                    (holder as AdViewHolder).bind(loaded)
                }
            }
        }

        fun destroy() {
            adSlotPool.destroyAll()
        }

        private class ContentViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val tvTitle: TextView = itemView.findViewById(AppR.id.tvItemTitle)
            private val tvSubtitle: TextView = itemView.findViewById(AppR.id.tvItemSubtitle)

            fun bind(data: Pair<String, String>) {
                tvTitle.text = data.first
                tvSubtitle.text = data.second
            }
        }

        private class AdViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            fun bind(loaded: com.ridwanlampung1.onemultyads.LoadedNativeAd?) {
                if (loaded == null) {
                    itemView.visibility = View.GONE
                    return
                }
                itemView.visibility = View.VISIBLE
                val adView = itemView.findViewById<NativeAdView>(com.ridwanlampung1.onemultyads.R.id.omaNativeAdView)
                loaded.helper.populateNativeAdView(
                    nativeAd = loaded.nativeAd,
                    adView = adView,
                    headlineView = itemView.findViewById(com.ridwanlampung1.onemultyads.R.id.omaAdHeadline),
                    bodyView = itemView.findViewById(com.ridwanlampung1.onemultyads.R.id.omaAdBody),
                    callToActionView = itemView.findViewById(com.ridwanlampung1.onemultyads.R.id.omaAdCallToAction),
                    iconView = itemView.findViewById(com.ridwanlampung1.onemultyads.R.id.omaAdAppIcon),
                    mediaView = null,
                )
            }
        }

        companion object {
            private const val TYPE_CONTENT = 0
            private const val TYPE_AD = 1
        }
    }
}
