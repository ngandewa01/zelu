package com.koolicream.zelu

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp


/** Loans as Home's Loans tab finds them: EMI payments to a "… Loan 1234" name, and accounts you marked as a loan. */
internal fun findLoans(context: Context, rows: List<Row>): Map<String, List<Row>> {
    return loansIn(rows, Storage.accountRegistry(context).mapValues { it.value.second })
}

// Part-payments you confirmed (and payments you said weren't), kept per payment id.
internal object LoanExtras {
    private fun p(c: Context) = c.getSharedPreferences("loan_terms", Context.MODE_PRIVATE)
    fun prepaid(c: Context): Set<String> = p(c).getStringSet("prepaid", emptySet()) ?: emptySet()
    fun dismissed(c: Context): Set<String> = p(c).getStringSet("prepay_no", emptySet()) ?: emptySet()
    fun notLoans(c: Context): Set<String> = p(c).getStringSet("not_loans", emptySet()) ?: emptySet()
    /** Auto-pay set-ups linked to a loan ("mandate key" to loan name), and ones you said are not a loan. */
    fun mandateLinks(c: Context): Map<String, String> = (p(c).getStringSet("mandate_links", emptySet()) ?: emptySet())
        .mapNotNull { e -> e.split("\t").takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
    fun linkMandate(c: Context, key: String, loan: String) = add(c, "mandate_links", key + "\t" + loan)
    fun unlinkMandate(c: Context, key: String) { p(c).edit().putStringSet("mandate_links", (p(c).getStringSet("mandate_links", emptySet()) ?: emptySet()).filterNot { it.startsWith(key + "\t") }.toSet()).apply() }
    fun setNotLoan(c: Context, name: String, on: Boolean) { val now = notLoans(c); p(c).edit().putStringSet("not_loans", if (on) now + name else now - name).apply() }
    fun add(c: Context, key: String, v: String) { p(c).edit().putStringSet(key, (p(c).getStringSet(key, emptySet()) ?: emptySet()) + v).apply() }
    /** Your answers about EMIs of a new amount, read into [EmiWord] so every EMI sum follows them. */
    fun loadEmiWord(c: Context) { EmiWord.yes = p(c).getStringSet("emi_yes", emptySet())?.toSet() ?: emptySet(); EmiWord.no = p(c).getStringSet("emi_no", emptySet())?.toSet() ?: emptySet() }
    /** [yes]: the payment [key] is the loan's new EMI (true), is not (false), or no answer (null, for Undo). */
    fun setNewEmi(c: Context, key: String, yes: Boolean?) {
        EmiWord.yes = if (yes == true) EmiWord.yes + key else EmiWord.yes - key; EmiWord.no = if (yes == false) EmiWord.no + key else EmiWord.no - key
        p(c).edit().putStringSet("emi_yes", EmiWord.yes).putStringSet("emi_no", EmiWord.no).apply()
    }
}

@Composable internal fun LoansPage(rows: List<Row>, onBack: () -> Unit, onOpenRows: (String, List<Row>) -> Unit) {
    val ctx = LocalContext.current
    var version by remember { mutableIntStateOf(0) }   // bumps after a save, so cards re-read loan details
    var notLoan by remember { mutableStateOf<String?>(null) }
    notLoan?.let { n -> ZDialog("Not a loan?", "$n will leave this page. You can bring it back from Menu.", "Remove", { LoanExtras.add(ctx, "not_loans", n); version++; notLoan = null }, stringResource(R.string.cancel), { notLoan = null }, danger = true) }
    val closed = remember { Storage.closedLoans(ctx) }
    val notLoans = remember(version) { LoanExtras.notLoans(ctx) }
    val loans = remember(rows, version) { findLoans(ctx, rows).filterKeys { it !in closed && it !in notLoans }.entries.sortedByDescending { e -> e.value.maxOf { it.date } } }
    val prepaid = remember(version) { LoanExtras.prepaid(ctx) }
    val dismissed = remember(version) { LoanExtras.dismissed(ctx) }
    val today = Dates.todayMonth()
    var formFor by remember { mutableStateOf<Pair<String, List<Row>>?>(null) }
    var emiCalc by remember { mutableStateOf(false) }
    var prepayCalc by remember { mutableStateOf(false) }
    // Auto-pay set-ups: one loan clearly matching the payee bank is linked quietly; otherwise asked once, below.
    var mandates by remember { mutableStateOf(emptyList<SmsReader.Mandate>()) }
    LaunchedEffect(Unit) { mandates = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { SmsReader.readMandates(ctx) } }
    val links = remember(version, mandates, loans) {
        val now = LoanExtras.mandateLinks(ctx)
        mandates.filter { it.key !in now }.forEach { m ->
            val word = m.to.lowercase().split(" ").firstOrNull { it.length >= 3 && it != "bank" && it != "the" } ?: return@forEach
            loans.map { it.key }.filter { it.lowercase().contains(word) }.singleOrNull()?.let { LoanExtras.linkMandate(ctx, m.key, it) }
        }
        LoanExtras.mandateLinks(ctx)
    }
    val mandateNo = remember(version) { ctx.getSharedPreferences("loan_terms", Context.MODE_PRIVATE).getStringSet("mandate_no", emptySet()) ?: emptySet() }
    val askMandate = mandates.firstOrNull { it.key !in links && it.key !in mandateNo }.takeIf { loans.isNotEmpty() }
    var lastLinked by remember { mutableStateOf<String?>(null) }

    // The EMI each loan usually takes, and the date the next one is due (a month after the last one).
    fun emiOf(rs: List<Row>) = usualEmiOf(rs)
    fun nextOf(rs: List<Row>): String = nextEmiDate(rs)
    // A one-off payment to a lender you already have: much bigger than the EMI. Asked as a part-payment.
    val partAsk = loans.firstNotNullOfOrNull { (name, rs) ->
        val emi = emiOf(rs); val key = name.lowercase().substringBefore(" loan").take(8)
        rows.filter { it.direction == Dir.DEBIT && it.id !in prepaid && it.id !in dismissed && it.amount > emi * 3 && emi > 0 &&
            (it.counterparty ?: "").lowercase().startsWith(key) && it.date >= Dates.shiftMonth(today, -12) }.maxByOrNull { it.date }?.let { Triple(name, emi, it) }
    }

    LazyColumn(Modifier.fillMaxSize().zPage().windowInsetsPadding(WindowInsets.systemBars), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 40.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TopIcon(stringResource(R.string.back), onClick = onBack) { ZGlyph("‹", color = ZColor.Ink, fontSize = 22.sp, modifier = Unspoken) }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(stringResource(R.string.loans), color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    MutedText(stringResource(R.string.loans_sub), 13)
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        if (loans.isNotEmpty()) item {
            val perMonth = loans.sumOf { emiOf(it.value) }
            val next = loans.minOf { nextOf(it.value) }
            val credits = (1..3).map { m -> val mm = Dates.shiftMonth(today, -m); rows.filter { it.kind == Kind.INCOME && it.date.startsWith(mm) }.sumOf { it.amount } }.average()
            Panel(soft = true) {
                Eyebrow(stringResource(R.string.your_emis))
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LoanFact(stringResource(R.string.emis_month), privateMoney(perMonth), Modifier.weight(1f))
                    LoanFact(stringResource(R.string.next_emi), prettyDay(next), Modifier.weight(1f))
                    if (credits > 0) {
                        val pct = Math.round(perMonth / credits * 100).toInt()
                        LoanFact(stringResource(R.string.of_your_credits), "$pct%", Modifier.weight(1f), if (pct > 30) ZColor.AmberInk else ZColor.Income)
                    }
                }
                Spacer(Modifier.height(8.dp))
                MutedText(stringResource(R.string.emi_comfort), 12)
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.padding(horizontal = 4.dp)) {
                Text(stringResource(R.string.your_loans), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                MutedText(stringResource(R.string.n_active, loans.size), 13)
            }
        }
        if (loans.isEmpty()) item { MutedText(stringResource(R.string.no_loans_yet), 14) }
        askMandate?.let { m -> item(key = "mandate") {
            Spacer(Modifier.height(10.dp))
            Column(Modifier.fillMaxWidth().clip(zRound(20.dp)).background(ZColor.Tile).padding(16.dp)) {
                Text("Auto-pay set up on " + prettyDay(ymdOf(m.date)), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                MutedText("${m.from} account → ${niceName(m.to)}. Is it for one of your loans?", 13)
                Spacer(Modifier.height(8.dp))
                loans.forEach { (n, rs) ->
                    Row(Modifier.padding(top = 6.dp).fillMaxWidth().heightIn(min = 48.dp).clip(zRound(14.dp)).background(ZColor.Card)
                        .border(1.5.dp, ZColor.Line, zRound(14.dp)).clickable { LoanExtras.linkMandate(ctx, m.key, n); lastLinked = m.key; version++ }
                        .padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(loanName(n), color = ZColor.Ink, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        MutedText(privateMoney(emiOf(rs)) + " EMI", 12)
                    }
                }
                Text("Not a loan", color = ZColor.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.padding(top = 6.dp).fillMaxWidth().clip(zRound(14.dp)).clickable { LoanExtras.add(ctx, "mandate_no", m.key); version++ }.heightIn(min = 48.dp).padding(14.dp))
            }
        } }
        lastLinked?.let { k -> item(key = "mandate_undo") {
            Row(Modifier.padding(top = 10.dp).fillMaxWidth().clip(zRound(14.dp)).background(ZColor.Ink).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Auto-pay linked", color = ZColor.Paper, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text(stringResource(R.string.undo), color = ZColor.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(zRound(10.dp)).clickable { LoanExtras.unlinkMandate(ctx, k); lastLinked = null; version++ }.padding(8.dp))
            }
        } }
        loans.forEach { (name, rs) ->
            item(key = name) {
                Spacer(Modifier.height(10.dp))
                val emi = emiOf(rs)
                val terms = remember(version) { LoanBook.get(ctx, name) }
                Panel(soft = true) {
                    Row(Modifier.fillMaxWidth().clip(zRound(12.dp)).clickable { onOpenRows(name, rs.sortedByDescending { it.date }) }, verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).zFill(zRound(13.dp), ZColor.Accent), contentAlignment = Alignment.Center) {
                            Text(loanName(name).take(1).uppercase(), color = ZColor.AccentInk, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(loanName(name), color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            MutedText(stringResource(R.string.loan_line, privateMoney(emi), prettyDay(nextOf(rs))) +
                                (name.filter { it.isDigit() }.takeLast(4).takeIf { it.length == 4 }?.let { " · •• $it" } ?: ""), 12, oneLine = true)
                        }
                        ZGlyph("›", color = ZColor.Muted, fontSize = 18.sp)
                    }
                    mandates.firstOrNull { links[it.key] == name }?.let { m ->
                        Text("✓ Auto-pay on · from ${m.from}, set up ${prettyDay(ymdOf(m.date))}", color = ZColor.Income, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 10.dp).clip(zRound(10.dp)).background(ZColor.Income.copy(alpha = 0.10f)).padding(horizontal = 10.dp, vertical = 6.dp))
                    }
                    if (terms != null) {
                        // Prepayments you confirmed come off what is left.
                        val extra = rows.filter { it.id in prepaid && (it.counterparty ?: "").lowercase().startsWith(name.lowercase().substringBefore(" loan").take(8)) }.sumOf { it.amount }
                        val left = (LoanBook.left(terms) - extra).coerceAtLeast(0.0)
                        val repaid = (terms.amount - left).coerceAtLeast(0.0)
                        val frac = (if (terms.amount > 0) repaid / terms.amount else 0.0).toFloat().coerceIn(0f, 1f)
                        Spacer(Modifier.height(12.dp))
                        Box(Modifier.fillMaxWidth().height(8.dp).clip(zRound(4.dp)).background(ZColor.Tile)) {
                            Box(Modifier.fillMaxWidth(frac).height(8.dp).clip(zRound(4.dp)).background(ZColor.Income))
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                            MutedText(stringResource(R.string.repaid_amt, privateMoney(repaid)), 12)
                            Spacer(Modifier.weight(1f))
                            MutedText(stringResource(R.string.left_ends, privateMoney(left), Dates.monthLong(LoanBook.endMonth(terms)).take(3) + " " + LoanBook.endMonth(terms).take(4)), 12)
                        }
                    } else {
                        Row(Modifier.fillMaxWidth().padding(top = 12.dp).clip(zRound(14.dp)).background(ZColor.Tile).clickable { formFor = name to rs }
                            .padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.add_terms_hint), color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            ZGlyph("›", color = ZColor.Accent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    // The last three months, then the next EMI. A month after the first EMI with no debit shows as missed.
                    val first = rs.minOf { it.date }.take(7)
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (3 downTo 1).map { Dates.shiftMonth(today, -it + 1) }.forEach { m ->
                            val paid = rs.any { it.date.startsWith(m) }
                            val name3 = Dates.monthLong(m).take(3)
                            val (t, bg, fg) = when {
                                paid -> Triple("$name3 ✓", ZColor.IncomeSoft, ZColor.Income)
                                m < first || m == today -> Triple(name3, ZColor.Tile, ZColor.Muted)
                                else -> Triple("$name3 ✕", ZColor.WarnSoft, ZColor.Warn)
                            }
                            Chip(t, bg, fg, Modifier.weight(1f))
                        }
                        val nx = nextOf(rs)
                        Chip(Dates.monthLong(nx.take(7)).take(3) + " · " + Dates.daysBetween(Dates.today(), nx).coerceAtLeast(0) + "d", ZColor.Tile, ZColor.Muted, Modifier.weight(1.3f))
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        MutedText(stringResource(R.string.found_emi_sms), 12)
                        Spacer(Modifier.weight(1f))
                        Text(stringResource(R.string.not_a_loan_q), color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(zRound(8.dp)).clickable { notLoan = name }.padding(horizontal = 8.dp, vertical = 14.dp))
                    }
                }
            }
        }
        partAsk?.let { (name, emi, r) ->
            item {
                Spacer(Modifier.height(12.dp))
                Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).border(1.5.dp, ZColor.AmberInk, zRound(20.dp)).padding(16.dp)) {
                    Eyebrow(stringResource(R.string.part_payment_q), ZColor.AmberInk)
                    Text(stringResource(R.string.part_payment_line, money(r.amount), loanName(name), prettyDay(r.date)), color = ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    MutedText(stringResource(R.string.part_payment_sub, money(emi)), 13)
                    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.not_loan_payment), color = ZColor.Ink, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, fontSize = 13.sp,
                            modifier = Modifier.weight(1f).clip(zRound(12.dp)).background(ZColor.Tile).clickable { LoanExtras.add(ctx, "prepay_no", r.id); version++ }.padding(11.dp))
                        Text(stringResource(R.string.yes_part_payment), color = ZColor.AccentInk, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, fontSize = 13.sp,
                            modifier = Modifier.weight(1.3f).zFill(zRound(24.dp), ZColor.Accent).clickable { LoanExtras.add(ctx, "prepaid", r.id); version++ }.padding(15.dp))
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(18.dp))
            Text(stringResource(R.string.calculators), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 4.dp))
            Spacer(Modifier.height(8.dp))
            CalcRow("%", stringResource(R.string.emi_calculator), stringResource(R.string.emi_calculator_sub)) { emiCalc = true }
            Spacer(Modifier.height(10.dp))
            val withTerms = loans.firstOrNull { LoanBook.get(ctx, it.key) != null }
            CalcRow("◎", stringResource(R.string.prepay_calculator),
                if (withTerms != null) stringResource(R.string.prepay_sub_ready, loanName(withTerms.key))
                else stringResource(R.string.prepay_sub_need, loans.firstOrNull()?.key?.let { loanName(it) } ?: stringResource(R.string.a_loan))) {
                if (withTerms != null) prepayCalc = true else loans.firstOrNull()?.let { formFor = it.key to it.value }
            }
        }
    }
    formFor?.let { (name, rs) -> LoanForm(name, name, emiOf(rs), rows) { formFor = null; version++ } }
    if (emiCalc) EmiCalculator { emiCalc = false }
    if (prepayCalc) loans.firstOrNull { LoanBook.get(ctx, it.key) != null }?.let { PrepayCalculator(LoanBook.get(ctx, it.key)!!, loanName(it.key)) { prepayCalc = false } }
}

private fun loanName(n: String): String {
    val m = Regex("(.*)\\bLoan (\\d{3,4})$").find(n)
    return fullBankName(niceName(m?.groupValues?.get(1)?.trim()?.ifBlank { null } ?: n))
}

@Composable private fun LoanFact(k: String, v: String, modifier: Modifier, tone: Color? = null) {
    Column(modifier.clip(zRound(14.dp)).background(if (tone == ZColor.AmberInk) ZColor.AmberSoft else ZColor.Tile).padding(10.dp)) {
        Text(k, color = tone ?: ZColor.Muted, fontSize = 12.sp, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(v, color = tone ?: ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable private fun Chip(t: String, bg: Color, fg: Color, modifier: Modifier) {
    Text(t, color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1,
        modifier = modifier.clip(zRound(10.dp)).background(bg).padding(vertical = 6.dp))
}

@Composable private fun CalcRow(icon: String, title: String, sub: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().zCard(zRound(20.dp), outline = true)
        .clickable { onClick() }.testTag("calc-$icon").padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(zRound(12.dp)).background(ZColor.Tile), contentAlignment = Alignment.Center) {
            Text(icon, color = ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            MutedText(sub, 12)
        }
        ZGlyph("›", color = ZColor.Muted, fontSize = 18.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun EmiCalculator(onDismiss: () -> Unit) {
    var amount by remember { mutableStateOf("500000") }
    var rate by remember { mutableStateOf("14") }
    var months by remember { mutableStateOf("48") }
    ZSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 24.dp)) {
            Text(stringResource(R.string.emi_calculator), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            CalcField(stringResource(R.string.loan_amount), amount) { amount = it.filter { c -> c.isDigit() } }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) { CalcField(stringResource(R.string.rate_pct), rate, KeyboardType.Decimal) { rate = it.filter { c -> c.isDigit() || c == '.' } } }
                Box(Modifier.weight(1f)) { CalcField(stringResource(R.string.tenure_months), months) { months = it.filter { c -> c.isDigit() }.take(3) } }
            }
            val a = amount.toDoubleOrNull(); val r = rate.toDoubleOrNull(); val n = months.toIntOrNull()
            if (a != null && r != null && n != null && n > 0) {
                val e = LoanBook.emiFor(a, r, n)
                Column(Modifier.fillMaxWidth().padding(top = 14.dp).clip(zRound(14.dp)).background(ZColor.Tile).padding(14.dp)) {
                    MutedText(stringResource(R.string.your_emi), 12)
                    Text(money(e), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                    MutedText(stringResource(R.string.total_interest, money(e * n - a)), 12)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun PrepayCalculator(t: LoanBook.Terms, name: String, onDismiss: () -> Unit) {
    val left = LoanBook.left(t)
    var pay by remember { mutableFloatStateOf((25000.0.coerceAtMost(left)).toFloat()) }
    ZSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 24.dp)) {
            Text(stringResource(R.string.prepay_on, name), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            MutedText(stringResource(R.string.left_to_repay) + " " + money(left), 13)
            Spacer(Modifier.height(10.dp))
            Text(money(pay.toDouble()), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
            Slider(pay, { pay = (Math.round(it / 1000f) * 1000f) }, valueRange = 0f..left.toFloat().coerceAtLeast(1000f))
            // Same EMI, smaller balance: count the months it takes now, and the interest that leaves.
            val r = t.rate / 1200
            fun monthsFor(p: Double): Int {
                if (t.emi <= p * r) return t.months
                return Math.ceil(-Math.log(1 - p * r / t.emi) / Math.log(1 + r)).toInt()
            }
            val before = monthsFor(left); val after = monthsFor((left - pay).coerceAtLeast(0.0))
            val saved = (before * t.emi - left) - (after * t.emi - (left - pay))
            Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(zRound(14.dp)).background(ZColor.IncomeSoft).padding(14.dp)) {
                Text(stringResource(R.string.prepay_result, money(saved.coerceAtLeast(0.0)), before - after), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable private fun CalcField(label: String, v: String, kb: KeyboardType = KeyboardType.Number, onChange: (String) -> Unit) {
    Column {
        Text(label, color = ZColor.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
        OutlinedTextField(v, onChange, singleLine = true, shape = zRound(14.dp), modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = kb))
    }
}


/** Lenders you pay an EMI to by mandate ("deducted ... towards ASHA FINANCE UMRN ..."): an EMI-category
 *  payee seen in at least two different months, at amounts within 15% of each other, counts as a loan. */
internal fun emiLenders(rows: Collection<Row>): Set<String> =
    rows.filter { it.category == "EMI" && it.direction == Dir.DEBIT && !(it.counterparty ?: "").isBlank() }.groupBy { it.counterparty!! }
        .filter { (_, rs) -> rs.map { it.date.take(7) }.distinct().size >= 2 &&
            rs.map { it.amount }.sorted().let { a -> a[a.size / 2].let { m -> a.all { kotlin.math.abs(it - m) <= m * 0.15 } } } }.keys

private fun ymdOf(ms: Long): String = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(ms))
