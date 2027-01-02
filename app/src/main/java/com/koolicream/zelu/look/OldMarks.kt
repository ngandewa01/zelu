package com.koolicream.zelu

// Old Zelu's marks in the new look: a shop's or a bank's own mark on a small white square, as the Jan 1 page draws a bank's
// mark on an account card. A shop with no mark keeps its letters on the quiet square.

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp

/** The page's hairline round a white mark, so it keeps its edge on a white card. */
private val MarkEdge = Color(0x141B1C19)

/** Logos taken from each brand's own app icon (Jan 2): these fill the whole tile. */
private val FullMarks = setOf("bank_cbin", "bank_dbs", "bank_hsbc", "bank_kvbl", "bank_nsdlpb", "bank_punb", "bank_ucba", "bank_yesb", "pay_abcapital", "pay_adda", "pay_adidas", "pay_aha", "pay_airasia", "pay_airindia", "pay_airtel", "pay_ajio", "pay_amazon", "pay_apnacomplex", "pay_apollo", "pay_audible", "pay_bajaj", "pay_bajajelectricals", "pay_bhim", "pay_blinkit", "pay_bookmyshow", "pay_bsnl", "pay_burgerking", "pay_claude", "pay_countrydelight", "pay_cred", "pay_cultfit", "pay_decathlon", "pay_dell", "pay_dhl", "pay_digikhata", "pay_dmart", "pay_dominos", "pay_fampay", "pay_firstclub", "pay_firstcry", "pay_flipkart", "pay_goibibo", "pay_gpay", "pay_groww", "pay_hdfcergo", "pay_hp", "pay_ikea", "pay_indianrailways", "pay_indigo", "pay_jio", "pay_jockey", "pay_jupiter", "pay_kfc", "pay_kiwi", "pay_kukufm", "pay_makemytrip", "pay_max", "pay_medplus", "pay_meesho", "pay_mi", "pay_mobikwik", "pay_myntra", "pay_navi", "pay_nike", "pay_niva", "pay_niyo", "pay_nobroker", "pay_omnicard", "pay_oneplus", "pay_openai", "pay_pantaloons", "pay_paytm", "pay_phonepe", "pay_popupi", "pay_primevideo", "pay_puma", "pay_pureonatural", "pay_pvr", "pay_rapido", "pay_reliancedigital", "pay_samsung", "pay_samsungpay", "pay_slice", "pay_snabbit", "pay_starbucks", "pay_subway", "pay_supermoney", "pay_tacobell", "pay_tata1mg", "pay_tataneu", "pay_upstox", "pay_vijaysales", "pay_westside", "pay_whatsapp", "pay_zerodha")
private val fullCache = HashMap<Int, Boolean>()

/** A logo on a white square with rounded corners; the logo fills two thirds of it, or all of it for a brand's app icon. */
@Composable internal fun LogoTile(res: Int, size: Dp, corner: Dp, modifier: Modifier = Modifier) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val full = fullCache.getOrPut(res) { runCatching { ctx.resources.getResourceEntryName(res) in FullMarks }.getOrDefault(false) }
    Box(modifier.size(size).clip(RoundedCornerShape(corner)).background(Color.White).border(androidx.compose.ui.unit.Dp.Hairline, MarkEdge, RoundedCornerShape(corner))
        .clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        if (full) Image(painterResource(res), null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        else Image(painterResource(res), null, Modifier.size(size * 0.66f))
    }
}

/** A shop: its mark from old Zelu where there is one, else its letters. [letters] is the size of the letters, in sp. */
@Composable internal fun ShopMark(name: String, size: Dp, corner: Dp, letters: Float, modifier: Modifier = Modifier) {
    val logo = remember(name) { payLogoFor(name) }
    if (logo != null) { LogoTile(logo, size, corner, modifier); return }
    val c = Look.colors
    Box(modifier.size(size).background(c.chip, RoundedCornerShape(corner)).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        Text(tileLetters(name), color = c.ink, style = Look.text(letters, FontWeight.SemiBold, Look.fonts.figure), maxLines = 1, softWrap = false)
    }
}

/** A bank's mark from old Zelu, small, in front of an account's name; nothing where Zelu has no mark for it. */
@Composable internal fun BankDot(account: String, size: Dp, modifier: Modifier = Modifier) {
    val logo = remember(account) { bankLogoRes(account) } ?: return
    LogoTile(logo, size, size * 0.3f, modifier)
}
