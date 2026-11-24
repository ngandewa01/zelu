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
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration

/** Ads: one small card at the end of Spend, Payees and the Menu. Non-personalised only, and the ad library is never given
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

/** One small ad, marked "Ad", in a card of its own at the end of a page. Nothing while ads are off. */
@Composable internal fun AdCard(unitRes: Int, modifier: Modifier = Modifier) {
    if (Ads.adFree || Demo.on) return
    val ctx = LocalContext.current
    val unit = stringResource(unitRes)
    val view = remember(unit) {
        AdView(ctx).apply { setAdSize(AdSize.BANNER); adUnitId = unit }
    }
    DisposableEffect(view) {
        try { Ads.startAds(ctx); view.loadAd(Ads.request()) } catch (e: Exception) { CrashLog.warn("Ads.load", e) }
        onDispose { view.destroy() }
    }
    Column(modifier.fillMaxWidth().padding(top = 16.dp).clip(RoundedCornerShape(16.dp)).background(ZColor.Card)
        .border(1.dp, ZColor.Line, RoundedCornerShape(16.dp)).padding(10.dp)) {
        Text(stringResource(R.string.ad_label), color = ZColor.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.border(1.dp, ZColor.Muted, RoundedCornerShape(4.dp)).padding(horizontal = 4.dp))
        Spacer(Modifier.height(6.dp))
        androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) {
            AndroidView(factory = { view }, modifier = Modifier.height(50.dp).width(320.dp))
        }
    }
}
