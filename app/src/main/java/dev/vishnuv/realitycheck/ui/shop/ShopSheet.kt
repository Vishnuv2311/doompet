package dev.vishnuv.realitycheck.ui.shop

import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.ui.components.rcPressScale
import dev.vishnuv.realitycheck.ui.components.rememberRcPress
import dev.vishnuv.realitycheck.util.text
import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import dev.vishnuv.realitycheck.stats.ShopSource
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import dev.vishnuv.realitycheck.ui.components.RcAccentButton
import dev.vishnuv.realitycheck.ui.components.RcPrimaryButton
import dev.vishnuv.realitycheck.ui.components.RollingNumber
import dev.vishnuv.realitycheck.util.plural
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import dev.vishnuv.realitycheck.cloud.Pack
import dev.vishnuv.realitycheck.cloud.PackPrice
import dev.vishnuv.realitycheck.cloud.ShopNote
import dev.vishnuv.realitycheck.ui.components.ProblemLine
import dev.vishnuv.realitycheck.cloud.bestValueIndex
import dev.vishnuv.realitycheck.cloud.rateText
import dev.vishnuv.realitycheck.ui.components.findActivity
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.rcButton
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme

// What one pack row shows. rate is null when there's no honest price a credit; best is set on one row at most.
internal data class PackLine(val productId: String, val credits: Int, val price: String, val rate: String?, val best: Boolean)

/** What the screen under the sheet starts once a purchase covers its price, with that screen's own words ("Make scene · 2 credits"). */
data class ShopGo(val label: String, val onGo: () -> Unit)

// The app's one packs sheet. With a price (need) it is the "not enough credits" sheet over the composer and Fix;
// with need = null it is Settings' "Buy credits". Nothing is pre-selected, and "Best value" goes only on the
// lowest rate a credit, when it is clearly lower than every other (bestValueIndex). After a purchase it says so
// itself (shopView): a spinner on the pack while the server adds the credits, then the balance rolling up, a tick and
// one button. It never closes by itself.
@Composable
fun ShopSheet(
    need: Int?,
    have: Int?,
    source: ShopSource,
    routes: List<FreeRoute>,
    onRoute: (FreeRoute) -> Unit,
    onDismiss: () -> Unit,
    go: ShopGo? = null,
    model: ShopViewModel = hiltViewModel(),
) {
    val packs by model.packs.collectAsState()
    val loaded by model.packsLoaded.collectAsState()
    val message by model.message.collectAsState()
    val view = shopView(need, have, message, canGo = go != null)
    // Shows the balance before this purchase for one frame, then the new one, which RollingNumber rolls to
    var shown by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(view.bigBalance, view.balance) {
        if (!view.bigBalance) {
            shown = null
            return@LaunchedEffect
        }
        if (shown == null) withFrameNanos { }
        shown = view.balance
    }
    val balance = if (view.bigBalance) shown ?: view.from else view.balance ?: have
    // Something happened: credits arrived
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(message) { if (message is ShopNote.Added) haptics.performHapticFeedback(HapticFeedbackType.Confirm) }
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val lines = remember(packs, locale) {
        val best = bestValueIndex(packs.map { PackPrice(it.credits, it.priceMicros) })
        packs.mapIndexed { i, p ->
            PackLine(p.productId, p.credits, p.price, rateText(p.priceMicros, p.credits, p.currencyCode, locale), i == best)
        }
    }
    LaunchedEffect(Unit) { model.open() }
    // Counted once per showing: kept through a rotation, which runs the effect again
    var counted by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!counted) {
            counted = true
            model.opened(source)
        }
    }
    // A message about a purchase belongs to this sheet while it's open; it doesn't wait behind the scrim for Settings
    DisposableEffect(Unit) {
        model.sheetShown()
        onDispose {
            model.sheetGone()
            model.sheetClosed()
        }
    }
    ShopSheetContent(
        need = need,
        have = have,
        lines = lines,
        loaded = loaded,
        note = message,
        view = view,
        balance = balance,
        go = go,
        routes = routes,
        onBuy = { line ->
            val pack: Pack? = packs.firstOrNull { it.productId == line.productId }
            val activity = context.findActivity()
            if (pack != null && activity != null) model.buy(activity, pack)
        },
        onRoute = onRoute,
        onDismiss = onDismiss,
        onRetry = model::open,
        onNoteAction = { action ->
            when (action) {
                ShopNoteAction.SIGN_IN -> model.signIn(context)
                ShopNoteAction.BUY_AGAIN -> context.findActivity()?.let(model::buyAgain)
            }
        },
        canSignIn = model.signInReady,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShopSheetContent(
    need: Int?,
    have: Int?,
    lines: List<PackLine>,
    loaded: Boolean,
    note: ShopNote?,
    view: ShopView,
    balance: Int?,
    go: ShopGo?,
    routes: List<FreeRoute>,
    onBuy: (PackLine) -> Unit,
    onRoute: (FreeRoute) -> Unit,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onNoteAction: (ShopNoteAction) -> Unit,
    canSignIn: Boolean,
) {
    val c = RcTheme.colors
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    // Done and the screen's own button slide the sheet away first, then act
    val closeThen: (() -> Unit) -> Unit = { after -> scope.launch { state.hide() }.invokeOnCompletion { after() } }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = c.sheet) {
        ShopBody(
            need, have, lines, loaded, note, view, balance, routes, onBuy, onRoute, onRetry, onNoteAction, canSignIn,
            onDone = { closeThen(onDismiss) },
            go = go?.let { g -> ShopGo(g.label) { closeThen(g.onGo) } },
        )
    }
}

// The sheet's content. Scrolls in landscape and at large fonts, so the last row is always reachable.
@Composable
private fun ShopBody(
    need: Int?,
    have: Int?,
    lines: List<PackLine>,
    loaded: Boolean,
    note: ShopNote?,
    view: ShopView,
    balance: Int?,
    routes: List<FreeRoute>,
    onBuy: (PackLine) -> Unit,
    onRoute: (FreeRoute) -> Unit,
    onRetry: () -> Unit,
    onNoteAction: (ShopNoteAction) -> Unit,
    canSignIn: Boolean,
    onDone: () -> Unit,
    go: ShopGo?,
) {
    val c = RcTheme.colors
    // Credits just arrived: the balance is the title and the note ("Added 5 credits") is the line under it
    val big = view.bigBalance && balance != null
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = RcDimens.ScreenPadding)
            .padding(bottom = 16.dp),
    ) {
        val titleStyle = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum")
        if (big) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RollingNumber(balance, style = titleStyle, color = c.textPrimary, format = { str(plural(R.plurals.shop_credits, it)) })
                view.chip?.let { AddedChip(it) }
            }
        } else {
            Text(text(shopTitle(need, balance)), style = titleStyle, color = c.textPrimary)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text(if (big && note != null) shopNoteText(note) else shopLine(need, balance)),
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = c.textSecondary,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Spacer(Modifier.height(16.dp))
        when {
            !loaded -> Box(Modifier.fillMaxWidth().heightIn(min = 72.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp).semantics { contentDescription = str(R.string.shop_loading_packs) },
                    color = c.textSecondary,
                    strokeWidth = 2.5.dp,
                )
            }
            lines.isEmpty() -> ProblemLine(
                stringResource(R.string.shop_didnt_load),
                Modifier.padding(bottom = 4.dp),
                action = stringResource(R.string.problem_try_again),
                onAction = onRetry,
            )
            else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                lines.forEach {
                    PackRow(it, onBuy, spinner = it.productId == view.spinnerOn, tick = it.productId == view.tickOn, enabled = view.pricesOn)
                }
            }
        }
        // What a purchase is doing or did ("Adding your credits…", "Added 5 credits"), in plain words, unless the
        // title already says it
        if (note != null && !isProblem(note) && !big) {
            Text(
                text(shopNoteText(note)),
                style = MaterialTheme.typography.bodyMedium,
                color = c.textPrimary,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        // Why a tap did nothing, under the packs, with what to do next
        val problem = note?.takeIf(::isProblem)
        val action = problem?.let(::shopNoteAction)?.takeIf { it != ShopNoteAction.SIGN_IN || canSignIn }
        ProblemLine(
            problem?.let { text(shopNoteText(it)) },
            Modifier.padding(top = 4.dp),
            action = when (action) {
                ShopNoteAction.SIGN_IN -> stringResource(R.string.shop_sign_in)
                ShopNoteAction.BUY_AGAIN -> stringResource(R.string.problem_try_again)
                null -> null
            },
            onAction = action?.let { { onNoteAction(it) } },
        )
        // After a purchase: Done, or what the screen under the sheet was about to do, with its price
        view.button?.let { button ->
            Spacer(Modifier.height(16.dp))
            if (button == ShopButton.GO && go != null) {
                RcAccentButton(go.label, go.onGo, Modifier.fillMaxWidth())
            } else {
                RcPrimaryButton(stringResource(R.string.background_done), onDone, Modifier.fillMaxWidth())
            }
        }
        // Ways around buying stop mattering once a purchase covered the price
        if (routes.isNotEmpty() && showsRoutes(view)) {
            Spacer(Modifier.height(20.dp))
            Text(stringResource(R.string.shop_or_without_buying), style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
            Spacer(Modifier.height(6.dp))
            routes.forEachIndexed { i, route ->
                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
                RouteRow(route, onRoute)
            }
        }
    }
}

// The "+5" by the new balance
@Composable
private fun AddedChip(credits: Int) {
    val c = RcTheme.colors
    Box(
        Modifier.clip(CircleShape).background(c.live.copy(alpha = 0.15f)).padding(horizontal = 10.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(R.string.shop_added_chip, credits),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            color = c.live,
            maxLines = 1,
        )
    }
}

// spinner: the server is adding this pack's credits. tick: they arrived. enabled = false: no price takes a tap.
@Composable
private fun PackRow(line: PackLine, onBuy: (PackLine) -> Unit, spinner: Boolean = false, tick: Boolean = false, enabled: Boolean = true) {
    val c = RcTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(c.card)
            .padding(start = 16.dp, top = 12.dp, end = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.shop_credits, line.credits),
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                color = c.textPrimary,
            )
            // No rate line when there's no usable price; a best-value pill only on the one clear winner
            if (line.rate != null || line.best) {
                Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (line.rate != null) {
                        Text(line.rate, style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), color = c.textSecondary)
                    }
                    if (line.best) {
                        Box(
                            Modifier.heightIn(min = 20.dp).clip(CircleShape).background(c.ink).padding(horizontal = 8.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(stringResource(R.string.shop_best_value), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.onInk, maxLines = 1)
                        }
                    }
                }
            }
        }
        if (tick) {
            Box(
                Modifier.minimumInteractiveComponentSize().size(44.dp).clip(CircleShape).background(c.badge),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = c.onBadge, modifier = Modifier.size(22.dp))
            }
            return@Row
        }
        val press = rememberRcPress()
        Box(
            // 44 dp to look at; minimumInteractiveComponentSize makes the touch target 48 dp
            Modifier
                .minimumInteractiveComponentSize()
                .rcPressScale(press)
                .heightIn(min = 44.dp)
                .defaultMinSize(minWidth = 92.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(c.ink)
                .rcButton(stringResource(R.string.shop_buy_credits_for, line.credits, line.price), enabled = enabled, press = press) { onBuy(line) }
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (spinner) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp).semantics { contentDescription = str(R.string.shop_adding_credits) },
                    color = c.onInk,
                    strokeWidth = 2.dp,
                )
            } else {
                Text(line.price, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"), color = c.onInk, maxLines = 1)
            }
        }
    }
}

@Composable
private fun RouteRow(route: FreeRoute, onRoute: (FreeRoute) -> Unit) {
    val c = RcTheme.colors
    val (titleTxt, subTxt) = routeText(route)
    val title = text(titleTxt)
    val sub = text(subTxt)
    val icon: ImageVector = if (route is FreeRoute.YourAi) Icons.Rounded.AutoFixHigh else Icons.Rounded.Layers
    val press = rememberRcPress()
    Row(
        Modifier
            .rcPressScale(press)
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .rcButton("$title. $sub", press = press) { onRoute(route) }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(c.card), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = c.textPrimary, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
            Text(sub, style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), color = c.textSecondary)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(20.dp))
    }
}

private val PREVIEW_LINES = listOf(
    PackLine("credits_5", 5, "₹149.00", "₹30 a credit", false),
    PackLine("credits_15", 15, "₹349.00", "₹23 a credit", false),
    PackLine("credits_40", 40, "₹799.00", "₹20 a credit", true),
)
private val PREVIEW_ROUTES = listOf(FreeRoute.FewerFrames(10, 1), FreeRoute.YourAi)

@Composable
private fun PreviewSheet(
    dark: Boolean,
    need: Int?,
    have: Int?,
    lines: List<PackLine>,
    loaded: Boolean = true,
    message: ShopNote? = null,
    routes: List<FreeRoute>,
    go: ShopGo? = null,
) = DoomPetTheme(darkTheme = dark) {
    Box(Modifier.background(RcTheme.colors.sheet).fillMaxWidth().padding(top = 16.dp)) {
        val view = shopView(need, have, message, canGo = go != null)
        ShopBody(
            need, have, lines, loaded, message, view, balance = have, routes, onBuy = {}, onRoute = {}, onRetry = {}, onNoteAction = {},
            canSignIn = true, onDone = {}, go = go,
        )
    }
}

@Preview(name = "Adding, light", widthDp = 390)
@Composable
private fun AddingLight() = PreviewSheet(false, null, 9, PREVIEW_LINES, message = ShopNote.Adding("credits_5"), routes = emptyList())

@Preview(name = "Added, light", widthDp = 390)
@Composable
private fun AddedLight() = PreviewSheet(false, null, 14, PREVIEW_LINES, message = ShopNote.Added(5, "credits_5"), routes = emptyList())

@Preview(name = "Added, dark", widthDp = 390)
@Composable
private fun AddedDark() = PreviewSheet(true, null, 14, PREVIEW_LINES, message = ShopNote.Added(5, "credits_5"), routes = emptyList())

@Preview(name = "Added from Make, light", widthDp = 390)
@Composable
private fun AddedFromMakeLight() = PreviewSheet(
    false, 2, 6, PREVIEW_LINES, message = ShopNote.Added(5, "credits_5"), routes = PREVIEW_ROUTES, go = ShopGo("Make scene · 2 credits") {},
)

@Preview(name = "Not enough, light", widthDp = 390)
@Composable
private fun NotEnoughLight() = PreviewSheet(false, 2, 1, PREVIEW_LINES, routes = PREVIEW_ROUTES)

@Preview(name = "Not enough, dark", widthDp = 390)
@Composable
private fun NotEnoughDark() = PreviewSheet(true, 2, 1, PREVIEW_LINES, routes = PREVIEW_ROUTES)

@Preview(name = "Settings, light", widthDp = 390)
@Composable
private fun SettingsLight() = PreviewSheet(false, null, 9, PREVIEW_LINES, routes = emptyList())

@Preview(name = "Settings, dark", widthDp = 390)
@Composable
private fun SettingsDark() = PreviewSheet(true, null, 1, PREVIEW_LINES, routes = emptyList())

@Preview(name = "No packs, light", widthDp = 390)
@Composable
private fun NoPacksLight() = PreviewSheet(false, 2, 1, emptyList(), routes = PREVIEW_ROUTES)

@Preview(name = "No packs, dark", widthDp = 390)
@Composable
private fun NoPacksDark() = PreviewSheet(true, null, null, emptyList(), routes = emptyList())

@Preview(name = "Loading, dark", widthDp = 390)
@Composable
private fun LoadingDark() = PreviewSheet(true, 2, 1, emptyList(), loaded = false, routes = PREVIEW_ROUTES)

@Preview(name = "Message, light", widthDp = 390)
@Composable
private fun MessageLight() = PreviewSheet(false, 2, 1, PREVIEW_LINES, message = ShopNote.SignIn, routes = PREVIEW_ROUTES)
