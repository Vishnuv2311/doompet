package dev.vishnuv.realitycheck.ui.limits

import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.ui.components.rcClickable
import dev.vishnuv.realitycheck.ui.components.rcPressScale
import dev.vishnuv.realitycheck.ui.components.rememberRcPress
import dev.vishnuv.realitycheck.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vishnuv.realitycheck.limits.Access
import dev.vishnuv.realitycheck.limits.DEFAULT_LIMIT_MIN
import dev.vishnuv.realitycheck.limits.missingAccess
import dev.vishnuv.realitycheck.ui.blockscreen.BlockPreviewScreen
import dev.vishnuv.realitycheck.ui.components.findActivity
import dev.vishnuv.realitycheck.ui.components.RcCheckBadge
import dev.vishnuv.realitycheck.ui.components.RcDimens
import dev.vishnuv.realitycheck.ui.components.RcIconButton
import dev.vishnuv.realitycheck.ui.components.RcIconCircle
import dev.vishnuv.realitycheck.ui.components.RcLargeTitle
import dev.vishnuv.realitycheck.ui.components.RcListRow
import dev.vishnuv.realitycheck.ui.components.RcRadio
import dev.vishnuv.realitycheck.ui.components.RcRowShape
import dev.vishnuv.realitycheck.ui.components.RcSearchField
import dev.vishnuv.realitycheck.ui.components.RcSectionLabel
import dev.vishnuv.realitycheck.ui.components.rcButton
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import dev.vishnuv.realitycheck.ui.theme.RcTheme
import dev.vishnuv.realitycheck.ui.components.rcEdge

private fun Boolean?.orFalse(): Boolean = this ?: false

private val TNUM = TextStyle(fontFeatureSettings = "tnum")
private val CardRadius = RoundedCornerShape(24.dp)

// The apps with a daily limit as cards, then every other app. Tapping one opens its limit. Permissions are
// asked only here, when a limit is saved and something it needs is still off.
// [openApp]: a package to open the limit of once (the block screen's "Change the limit", or back from the editor);
// with [askAccess] (the editor saved its limit) the same access check as Save runs then too. [onOpenAppConsumed]
// tells the caller both were handled. [onOpenEditor] opens the block screen editor for an app.
@Composable
fun LimitsScreen(
    accessibilityOn: Boolean,
    openApp: String?,
    askAccess: Boolean,
    onOpenAppConsumed: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onTurnOnAccessibility: () -> Unit,
    onOpenEditor: (packageName: String, limitToSave: Int?, shared: Boolean) -> Unit,
    onBack: () -> Unit,
    model: LimitsViewModel = hiltViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(Sort.TIME) }
    var sheetFor by rememberSaveable { mutableStateOf<String?>(null) }
    var accessFor by rememberSaveable { mutableStateOf<Access?>(null) }
    var accessApp by rememberSaveable { mutableStateOf("") }

    // Access may have changed in Settings, and apps and times move on. A rotation resumes too, but the
    // view model still holds the answer, so only the first resume of a screen the user opened again and a
    // resume after a pause load again. The view model outlives the screen, so it is told when the screen is
    // left for good (a rotation doesn't count).
    var paused by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        if (paused) model.refresh() else model.refreshIfStale()
        paused = false
        onPauseOrDispose { paused = true }
    }
    val context = LocalContext.current
    DisposableEffect(Unit) {
        onDispose { if (!context.findActivity()?.isChangingConfigurations.orFalse()) model.markStale() }
    }

    // Opens the app's sheet once the list is there. An app that has no row (not installed, exempt) is dropped.
    // A limit the editor saved asks for what it still needs, over the reopened sheet, as Save does.
    LaunchedEffect(openApp, state != null) {
        val s = state
        if (openApp != null && s != null) {
            val row = s.rows.firstOrNull { it.packageName == openApp }
            if (row != null) sheetFor = openApp
            if (askAccess) {
                missingAccess(s.usageGranted, accessibilityOn).firstOrNull()?.let {
                    accessApp = row?.label ?: "your apps"
                    accessFor = it
                }
            }
            onOpenAppConsumed()
        }
    }

    LimitsContent(
        state = state,
        accessibilityOn = accessibilityOn,
        query = query,
        onQuery = { query = it },
        sort = sort,
        onSort = { sort = it },
        iconOf = model::icon,
        onOpenApp = { sheetFor = it.packageName },
        // Usage access gets its explanation first, as when a limit is saved
        onFix = {
            if (it == Access.USAGE) {
                accessApp = "your apps"
                accessFor = it
            } else {
                onTurnOnAccessibility()
            }
        },
        onBack = onBack,
    )

    // The open sheet's block screen card; it reads again after each save or removal of a design
    LaunchedEffect(sheetFor) { model.previewFor(sheetFor) }
    val preview by model.preview.collectAsStateWithLifecycle()

    val s = state
    val row = s?.rows?.firstOrNull { it.packageName == sheetFor }
    if (s != null && row != null) {
        val block = preview?.takeIf { it.packageName == row.packageName }
        // The block screen shows the saved limit; a new one starts where the sheet does
        val limit = row.limitMinutes ?: DEFAULT_LIMIT_MIN
        AppLimitSheet(
            app = row.label,
            icon = model.icon(row.packageName),
            current = row.limitMinutes,
            usedMs = row.usedMs,
            shown = block?.shown,
            sharedExists = block?.sharedExists == true,
            petName = block?.petName.orEmpty(),
            preview = { m ->
                if (block != null) BlockPreviewScreen(row.label, limit, block.design, block.photo, block.petStill, block.dead, m)
            },
            onSave = { minutes ->
                model.setLimit(row.packageName, minutes)
                sheetFor = null
                missingAccess(s.usageGranted, accessibilityOn).firstOrNull()?.let {
                    accessApp = row.label
                    accessFor = it
                }
            },
            onRemove = {
                model.removeLimit(row.packageName)
                sheetFor = null
            },
            // The sheet is closed by then; the editor opens it again when it is done
            onMake = { limitToSave ->
                sheetFor = null
                onOpenEditor(row.packageName, limitToSave, false)
            },
            onEdit = { shared, limitToSave ->
                sheetFor = null
                onOpenEditor(row.packageName, limitToSave, shared)
            },
            onUsePet = { model.useThePet(row.packageName) },
            onPreview = {
                context.startActivity(BlockActivity.intent(context, row.packageName, limit * 60_000L, limit, preview = true))
            },
            onDismiss = { sheetFor = null },
        )
    }
    accessFor?.let { access ->
        AccessSheet(
            access = access,
            app = accessApp,
            onGo = {
                accessFor = null
                if (access == Access.USAGE) onOpenUsageAccess() else onTurnOnAccessibility()
            },
            onDismiss = { accessFor = null },
        )
    }
}

// Stateless, so the previews can drive it with a fake state
@Composable
internal fun LimitsContent(
    state: LimitsState?,
    accessibilityOn: Boolean,
    query: String,
    onQuery: (String) -> Unit,
    sort: Sort,
    onSort: (Sort) -> Unit,
    iconOf: (String) -> ImageBitmap?,
    onOpenApp: (AppRow) -> Unit,
    onFix: (Access) -> Unit,
    onBack: () -> Unit,
) {
    val c = RcTheme.colors
    val rows = state?.rows.orEmpty()
    val arranged = remember(rows, query, sort) { arrange(rows, query, sort) }
    val pairs = remember(arranged) { arranged.limited.chunked(2) }
    val usageKnown = rows.any { it.usedMs != null }
    val anyLimit = rows.any { it.limitMinutes != null }
    val missing = if (state != null && anyLimit) missingAccess(state.usageGranted, accessibilityOn) else emptyList()

    Column(
        Modifier.fillMaxSize().background(c.background).safeDrawingPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier
                .widthIn(max = RcDimens.MaxContentWidth)
                .fillMaxWidth()
                .padding(horizontal = RcDimens.ScreenPadding, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RcIconButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back), onBack, Modifier.minimumInteractiveComponentSize())
            SortMenu(sort, onSort)
        }
        ProvideTextStyle(TNUM) {
            LazyColumn(Modifier.widthIn(max = RcDimens.MaxContentWidth).fillMaxWidth().weight(1f)) {
                item(key = "title") { RcLargeTitle(stringResource(R.string.limits_app_limits), Modifier.padding(top = 4.dp)) }
                item(key = "search") {
                    RcSearchField(
                        query, onQuery, stringResource(R.string.limits_search_apps),
                        Modifier.padding(horizontal = RcDimens.ScreenPadding).padding(top = 16.dp),
                    )
                }
                if (missing.isNotEmpty()) {
                    item(key = "paused") { PausedBanner(missing.first(), onFix) }
                }
                if (state == null) {
                    item(key = "loading") {
                        Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = c.textSecondary)
                        }
                    }
                } else {
                    if (arranged.limited.isNotEmpty()) {
                        item(key = "limited") {
                            RcSectionLabel(
                                stringResource(R.string.limits_limited),
                                Modifier.padding(top = 24.dp, bottom = 12.dp).semantics { heading() },
                                trailing = { Text("${arranged.limited.size}", style = MaterialTheme.typography.labelMedium, color = c.textSecondary) },
                            )
                        }
                        items(pairs, key = { "L:" + it.first().packageName }) { pair ->
                            Row(
                                Modifier
                                    .padding(horizontal = RcDimens.ScreenPadding)
                                    .padding(bottom = 12.dp)
                                    .height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                pair.forEach { app ->
                                    LimitCard(app, iconOf(app.packageName), Modifier.weight(1f).fillMaxHeight()) { onOpenApp(app) }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    if (arranged.others.isNotEmpty()) {
                        item(key = "all") {
                            RcSectionLabel(
                                stringResource(R.string.limits_all_apps),
                                Modifier.padding(top = 12.dp, bottom = 12.dp).semantics { heading() },
                                trailing = { Text(sortLabel(sort, usageKnown), style = MaterialTheme.typography.labelMedium, color = c.textSecondary) },
                            )
                        }
                        items(arranged.others, key = { it.packageName }) { app ->
                            RcListRow(
                                title = app.label,
                                subtitle = rowLine(app.usedMs),
                                leading = { RcIconCircle { AppIconContent(iconOf(app.packageName), app.label, iconSize = 26.dp) } },
                                modifier = Modifier
                                    .padding(horizontal = RcDimens.ScreenPadding)
                                    .padding(bottom = 8.dp)
                                    .heightIn(min = 64.dp),
                                onClick = { onOpenApp(app) },
                            )
                        }
                    } else if (arranged.limited.isEmpty()) {
                        item(key = "none") {
                            Text(
                                if (query.isBlank()) stringResource(R.string.limits_no_apps_to_show) else stringResource(R.string.limits_no_apps_match, query),
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.textSecondary,
                                modifier = Modifier.padding(horizontal = RcDimens.ScreenPadding).padding(top = 24.dp),
                            )
                        }
                    }
                }
                item(key = "end") { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun SortMenu(sort: Sort, onSort: (Sort) -> Unit) {
    val c = RcTheme.colors
    var open by remember { mutableStateOf(false) }
    Box {
        RcIconButton(Icons.AutoMirrored.Rounded.Sort, stringResource(R.string.limits_sort), { open = true }, Modifier.minimumInteractiveComponentSize())
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = c.sheet) {
            listOf(Sort.TIME to stringResource(R.string.limits_time_today), Sort.NAME to stringResource(R.string.limits_name)).forEach { (option, label) ->
                val on = option == sort
                DropdownMenuItem(
                    text = { Text(label, style = MaterialTheme.typography.bodyLarge) },
                    trailingIcon = { RcRadio(on) },
                    colors = MenuDefaults.itemColors(textColor = c.textPrimary),
                    onClick = {
                        open = false
                        onSort(option)
                    },
                    modifier = Modifier.semantics { selected = on },
                )
            }
        }
    }
}

// Why the limits do nothing right now, with the way to fix the first thing. Only the Settings route turns
// Accessibility on, so [onFix] is what the caller wires to its disclosure.
@Composable
private fun PausedBanner(reason: Access, onFix: (Access) -> Unit) {
    val c = RcTheme.colors
    Row(
        Modifier
            .padding(horizontal = RcDimens.ScreenPadding)
            .padding(top = 16.dp)
            .fillMaxWidth()
            .clip(RcRowShape)
            .background(c.card)
            .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(pausedLine(reason), style = MaterialTheme.typography.bodyMedium, color = c.textPrimary, modifier = Modifier.weight(1f))
        val label = if (reason == Access.USAGE) stringResource(R.string.limits_turn_on_usage_access) else stringResource(R.string.limits_turn_on_accessibility)
        val press = rememberRcPress()
        Box(
            Modifier
                .rcPressScale(press)
                .height(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(c.ink)
                .rcButton(label, press = press) { onFix(reason) }
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(R.string.access_turn_on), style = MaterialTheme.typography.labelLarge, color = c.onInk, maxLines = 1)
        }
    }
}

// Ink in light; in dark a card with the warm hairline, an orange bar and badge
@Composable
private fun LimitCard(app: AppRow, icon: ImageBitmap?, modifier: Modifier, onClick: () -> Unit) {
    val c = RcTheme.colors
    val limit = app.limitMinutes ?: return
    val fill = if (c.isDark) c.card else c.ink
    val title = if (c.isDark) c.textPrimary else c.onInk
    val line = if (c.isDark) c.textSecondary else c.onInkSecondary
    val circle = if (c.isDark) c.cardRaised else c.inkRaised
    val progress = app.usedMs?.let { (it.toDouble() / (limit * 60_000.0)).toFloat() } ?: 0f
    val press = rememberRcPress()
    Column(
        modifier
            .rcPressScale(press)
            .clip(CardRadius)
            .background(fill)
            .rcEdge(c, CardRadius)
            .rcClickable(press, onClickLabel = stringResource(R.string.block_editor_change_the_limit), onClick = onClick)
            .heightIn(min = 168.dp)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(circle), contentAlignment = Alignment.Center) {
                AppIconContent(icon, app.label, iconSize = 26.dp, letterColor = title)
            }
            LimitBadge()
        }
        Column {
            Text(
                app.label,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(cardLine(app.usedMs, limit), style = MaterialTheme.typography.bodySmall, color = line, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(12.dp))
            LimitBar(progress, if (c.isDark) c.switchTrackOff else Color.White.copy(alpha = 0.16f), if (c.isDark) c.slider else c.onInk)
        }
    }
}

// The set mark: dark's orange RcCheckBadge reads on the card; on the light ink card it flips
@Composable
private fun LimitBadge() {
    val c = RcTheme.colors
    if (c.isDark) {
        RcCheckBadge(size = 26.dp)
    } else {
        Box(Modifier.size(26.dp).background(c.onInk, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = c.ink, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun LimitBar(progress: Float, track: Color, fill: Color) {
    Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(track)) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(4.dp).clip(CircleShape).background(fill))
    }
}

// An app's icon, or its first letter while it has none
@Composable
internal fun AppIconContent(icon: ImageBitmap?, label: String, iconSize: Dp, letterColor: Color = RcTheme.colors.textPrimary) {
    if (icon != null) {
        Image(icon, contentDescription = null, modifier = Modifier.size(iconSize))
    } else {
        Text(
            label.firstOrNull()?.uppercase() ?: "?",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
            color = letterColor,
        )
    }
}

// ---- Previews: the mockup's two limits and six apps, with the paused banner, in light and dark ----

private val PreviewRows = listOf(
    AppRow("com.instagram.android", "Instagram", 27 * 60_000L, 45),
    AppRow("com.google.android.youtube", "YouTube", 72 * 60_000L, 90),
    AppRow("com.android.chrome", "Chrome", 64 * 60_000L, null),
    AppRow("com.google.android.gm", "Gmail", 12 * 60_000L, null),
    AppRow("com.google.android.apps.maps", str(R.string.limits_google_maps), 9 * 60_000L, null),
    AppRow("com.google.android.apps.photos", "Photos", 6 * 60_000L, null),
    AppRow("com.spotify.music", "Spotify", 48 * 60_000L, null),
    AppRow("com.whatsapp", "WhatsApp", 91 * 60_000L, null),
)

@Composable
private fun PreviewLimits(dark: Boolean, usageGranted: Boolean = true) {
    DoomPetTheme(darkTheme = dark) {
        LimitsContent(
            state = LimitsState(PreviewRows, usageGranted),
            accessibilityOn = true,
            query = "",
            onQuery = {},
            sort = Sort.TIME,
            onSort = {},
            iconOf = { null },
            onOpenApp = {},
            onFix = {},
            onBack = {},
        )
    }
}

@Preview(name = "Light, limits", widthDp = 360, heightDp = 800)
@Composable
private fun LightLimits() = PreviewLimits(dark = false)

@Preview(name = "Dark, limits", widthDp = 360, heightDp = 800)
@Composable
private fun DarkLimits() = PreviewLimits(dark = true)

@Preview(name = "Light, paused", widthDp = 360, heightDp = 800)
@Composable
private fun LightPaused() = PreviewLimits(dark = false, usageGranted = false)

@Preview(name = "Dark, paused", widthDp = 360, heightDp = 800)
@Composable
private fun DarkPaused() = PreviewLimits(dark = true, usageGranted = false)

@Preview(name = "Large text", widthDp = 360, heightDp = 800, fontScale = 1.3f)
@Composable
private fun LargeTextLimits() = PreviewLimits(dark = false, usageGranted = false)
