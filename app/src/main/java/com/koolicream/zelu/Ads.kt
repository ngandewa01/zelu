package com.koolicream.zelu

import android.app.Activity
import android.content.Context
import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.google.ads.mediation.admob.AdMobAdapter
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration

/** Ads: one card at the very bottom of Home, Spend (may be a muted video), Payees and the Menu. Non-personalised only, and the ad library is never given
 *  any message, payee or amount. None in sample data, and none once "Remove ads" is bought. */
object Ads {
    const val PRODUCT = "remove_ads"
    private const val PREFS = "zelu_ads"
    var adFree by mutableStateOf(false)
        private set
    var price by mutableStateOf("₹99")
        private set
    private var started = false
    private var client: BillingClient? = null
    private var details: ProductDetails? = null

    fun load(context: Context) { adFree = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("free", false) }

    private fun setFree(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("free", true).apply()
        adFree = true
    }

    internal fun startAds(context: Context) {
        if (started) return
        started = true
        MobileAds.setRequestConfiguration(RequestConfiguration.Builder()
            .setMaxAdContentRating(RequestConfiguration.MAX_AD_CONTENT_RATING_PG).build())
        MobileAds.initialize(context.applicationContext) {}
    }

    // npa=1: non-personalised ads.
    internal fun request(): AdRequest = AdRequest.Builder()
        .addNetworkExtrasBundle(AdMobAdapter::class.java, Bundle().apply { putString("npa", "1") }).build()

    // ---- Remove ads: a one-time Play purchase. Checked at start, so it also comes back on a new phone. ----
    fun connect(context: Context) {
        val app = context.applicationContext
        val c = BillingClient.newBuilder(app)
            .setListener { result, purchases -> if (result.responseCode == BillingClient.BillingResponseCode.OK) purchases?.forEach { handle(app, it) } }
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .build()
        client = c
        c.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode != BillingClient.BillingResponseCode.OK) return
                c.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()) { r, list ->
                    if (r.responseCode == BillingClient.BillingResponseCode.OK) list.forEach { handle(app, it) }
                }
                val q = QueryProductDetailsParams.newBuilder().setProductList(listOf(QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(PRODUCT).setProductType(BillingClient.ProductType.INAPP).build())).build()
                c.queryProductDetailsAsync(q) { r, list ->
                    if (r.responseCode == BillingClient.BillingResponseCode.OK) list.firstOrNull()?.let { d ->
                        details = d; d.oneTimePurchaseOfferDetails?.formattedPrice?.let { price = it }
                    }
                }
            }
            override fun onBillingServiceDisconnected() {}
        })
    }

    private fun handle(context: Context, p: Purchase) {
        if (PRODUCT !in p.products || p.purchaseState != Purchase.PurchaseState.PURCHASED) return
        setFree(context)
        if (!p.isAcknowledged) client?.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) {}
    }

    /** Opens Play's purchase sheet. False when the product can't be offered yet (no connection, or not set up in Play). */
    fun buy(activity: Activity): Boolean {
        val c = client ?: return false
        val d = details ?: return false
        val params = BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(
            BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).build())).build()
        return c.launchBillingFlow(activity, params).responseCode == BillingClient.BillingResponseCode.OK
    }
}

/** One ad drawn in the shape of Zelu's cards: slate (never a bank's colour), a yellow "Ad" badge, the advertiser's icon,
 *  name, headline and button, and Google's AdChoices mark. video: room for the ad's image or muted video (Spend only).
 *  Nothing while ads are off, in sample data, or until an ad has loaded. */
@Composable internal fun AdCard(unitRes: Int, video: Boolean = false, modifier: Modifier = Modifier) {
    if (Ads.adFree || Demo.on) return
    val ctx = LocalContext.current
    // Debug builds always use Google's test units, so testing never counts as real (invalid) traffic.
    val unit = if (BuildConfig.DEBUG) (if (video) "ca-app-pub-3940256099942544/1044960115" else "ca-app-pub-3940256099942544/2247696110")
        else stringResource(unitRes)
    var ad by remember(unit) { mutableStateOf<com.google.android.gms.ads.nativead.NativeAd?>(null) }
    DisposableEffect(unit) {
        var alive = true
        try {
            Ads.startAds(ctx)
            com.google.android.gms.ads.AdLoader.Builder(ctx, unit)
                .forNativeAd { n -> if (alive) ad = n else n.destroy() }
                .withNativeAdOptions(com.google.android.gms.ads.nativead.NativeAdOptions.Builder()
                    .setAdChoicesPlacement(com.google.android.gms.ads.nativead.NativeAdOptions.ADCHOICES_TOP_RIGHT)
                    .setMediaAspectRatio(com.google.android.gms.ads.nativead.NativeAdOptions.NATIVE_MEDIA_ASPECT_RATIO_LANDSCAPE)
                    .setVideoOptions(com.google.android.gms.ads.VideoOptions.Builder().setStartMuted(true).build())
                    .build())
                .build().loadAd(Ads.request())
        } catch (e: Exception) { CrashLog.warn("Ads.load", e) }
        onDispose { alive = false; ad?.destroy(); ad = null }
    }
    val n = ad ?: return
    androidx.compose.foundation.layout.Box(modifier.fillMaxWidth().padding(top = 16.dp)) {
        AndroidView(factory = { c -> adCardView(c, video) }, update = { v -> bindAd(v, n, video) }, modifier = Modifier.fillMaxWidth())
    }
}

private fun dp(c: Context, v: Int) = (v * c.resources.displayMetrics.density).toInt()

/** The card, built as Android views because Google's native ads must sit in its NativeAdView. */
private fun adCardView(c: Context, video: Boolean): com.google.android.gms.ads.nativead.NativeAdView {
    val root = com.google.android.gms.ads.nativead.NativeAdView(c)
    val card = android.widget.LinearLayout(c).apply {
        orientation = android.widget.LinearLayout.VERTICAL
        setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 16))
        background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF334155.toInt(), 0xFF64748B.toInt())).apply { cornerRadius = dp(c, 20).toFloat() }
    }
    val badge = android.widget.TextView(c).apply {
        text = c.getString(R.string.ad_label); textSize = 10f; setTypeface(typeface, android.graphics.Typeface.BOLD)
        setTextColor(0xFF1D1A3A.toInt()); setPadding(dp(c, 6), dp(c, 1), dp(c, 6), dp(c, 1))
        background = android.graphics.drawable.GradientDrawable().apply { setColor(0xFFFACC15.toInt()); cornerRadius = dp(c, 5).toFloat() }
    }
    card.addView(badge, android.widget.LinearLayout.LayoutParams(-2, -2))
    val top = android.widget.LinearLayout(c).apply { orientation = android.widget.LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL }
    val icon = android.widget.ImageView(c).apply {
        id = android.view.View.generateViewId(); scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
        background = android.graphics.drawable.GradientDrawable().apply { setColor(0xFFFFFFFF.toInt()); cornerRadius = dp(c, 10).toFloat() }
        clipToOutline = true
    }
    top.addView(icon, android.widget.LinearLayout.LayoutParams(dp(c, 40), dp(c, 40)).apply { rightMargin = dp(c, 10) })
    val names = android.widget.LinearLayout(c).apply { orientation = android.widget.LinearLayout.VERTICAL }
    val adv = android.widget.TextView(c).apply { textSize = 15f; setTextColor(0xFFFFFFFF.toInt()); setTypeface(typeface, android.graphics.Typeface.BOLD); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
    val spon = android.widget.TextView(c).apply { textSize = 12f; setTextColor(0xD9FFFFFF.toInt()); text = c.getString(R.string.ad_sponsored) }
    names.addView(adv); names.addView(spon)
    top.addView(names, android.widget.LinearLayout.LayoutParams(0, -2, 1f))
    card.addView(top, android.widget.LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(c, 10) })
    val headline = android.widget.TextView(c).apply { textSize = 13.5f; setTextColor(0xEBFFFFFF.toInt()); maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END }
    card.addView(headline, android.widget.LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(c, 10) })
    if (video) {
        val media = com.google.android.gms.ads.nativead.MediaView(c)
        card.addView(media, android.widget.LinearLayout.LayoutParams(-1, dp(c, 170)).apply { topMargin = dp(c, 10) })
        root.mediaView = media
    }
    val cta = android.widget.Button(c).apply {
        isAllCaps = false; textSize = 13f; setTextColor(0xFF1D1A3A.toInt()); setTypeface(typeface, android.graphics.Typeface.BOLD)
        minHeight = 0; minimumHeight = 0; setPadding(dp(c, 16), dp(c, 8), dp(c, 16), dp(c, 8)); stateListAnimator = null
        background = android.graphics.drawable.GradientDrawable().apply { setColor(0xFFFFFFFF.toInt()); cornerRadius = dp(c, 18).toFloat() }
    }
    card.addView(cta, android.widget.LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(c, 12) })
    root.addView(card, android.widget.FrameLayout.LayoutParams(-1, -2))
    root.iconView = icon; root.advertiserView = adv; root.headlineView = headline; root.callToActionView = cta
    return root
}

private fun bindAd(v: com.google.android.gms.ads.nativead.NativeAdView, n: com.google.android.gms.ads.nativead.NativeAd, video: Boolean) {
    (v.headlineView as android.widget.TextView).text = n.headline
    (v.advertiserView as android.widget.TextView).text = n.advertiser ?: n.store ?: n.headline
    (v.iconView as android.widget.ImageView).apply { setImageDrawable(n.icon?.drawable); visibility = if (n.icon != null) android.view.View.VISIBLE else android.view.View.GONE }
    (v.callToActionView as android.widget.Button).apply { text = n.callToAction ?: ""; visibility = if (n.callToAction != null) android.view.View.VISIBLE else android.view.View.GONE }
    if (video) n.mediaContent?.let { v.mediaView?.mediaContent = it }
    v.setNativeAd(n)
}
