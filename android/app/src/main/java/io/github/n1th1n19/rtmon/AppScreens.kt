package io.github.n1th1n19.rtmon

import android.os.Build
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Led = FontFamily(Font(R.font.doto_round_black))

/** RTMON's own screens are always dark. */
@Composable
fun RtmonTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = remember(context, LocalConfiguration.current) { context.dark() }
    CompositionLocalProvider(LocalContext provides dark) { DarkTheme(content) }
}

@Composable
private fun DarkTheme(content: @Composable () -> Unit) {
    val background = colorResource(R.color.app_background)
    val card = colorResource(R.color.app_card)
    val ink = colorResource(R.color.app_ink)
    val selected = colorResource(R.color.app_selected)
    val colors = darkColorScheme(
        primary = ink, onPrimary = card, secondaryContainer = selected, onSecondaryContainer = ink,
        background = background, onBackground = ink, surface = background, onSurface = ink,
        onSurfaceVariant = colorResource(R.color.app_quiet), surfaceTint = background,
        surfaceContainer = card, surfaceContainerLow = card, surfaceContainerHigh = card,
        outline = colorResource(R.color.app_quiet), outlineVariant = colorResource(R.color.app_line),
        error = colorResource(R.color.widget_warning),
    )
    MaterialTheme(colors) { Surface(Modifier.fillMaxSize(), color = background, content = content) }
}

private val quiet @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
private val type @Composable get() = MaterialTheme.typography
private val Card = RoundedCornerShape(24.dp)

/** The three main pages. */
enum class Tab(@StringRes val title: Int, @DrawableRes val icon: Int) {
    WIDGETS(R.string.tab_widgets, R.drawable.ic_widgets),
    READINGS(R.string.tab_readings, R.drawable.ic_readings),
    SETTINGS(R.string.settings, R.drawable.ic_settings),
}

/** A main page: a large title that shrinks while scrolling, and the tabs. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TabPage(tab: Tab, onTab: (Tab) -> Unit, content: @Composable (PaddingValues) -> Unit) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                { Text(stringResource(tab.title), Modifier.semantics { heading() }, fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.largeTopAppBarColors(scrolledContainerColor = MaterialTheme.colorScheme.background),
                scrollBehavior = scroll,
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                Tab.values().forEach {
                    NavigationBarItem(
                        it == tab, { onTab(it) }, { Icon(painterResource(it.icon), null) },
                        label = { Text(stringResource(it.title)) }
                    )
                }
            }
        },
        content = content
    )
}

/** A page opened from a main page, with an optional button that stays at the bottom. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubPage(title: String, onBack: () -> Unit, footer: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) =
    Scaffold(
        topBar = {
            TopAppBar(
                { Text(title, Modifier.semantics { heading() }, fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onBack) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) } },
            )
        },
        bottomBar = {
            if (footer != null) Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).navigationBarsPadding().padding(16.dp), Alignment.Center) {
                Box(Modifier.widthIn(max = 568.dp)) { footer() }
            }
        },
    ) { Scrolling(it, content) }

@Composable
private fun Scrolling(insets: PaddingValues, content: @Composable ColumnScope.() -> Unit) =
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(insets), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), content = content)
    }

/** Rows that belong together, on one rounded card with lines between them. */
@Composable
private fun CardOf(vararg rows: @Composable () -> Unit) = Surface(
    Modifier.fillMaxWidth().padding(bottom = 16.dp), Card, MaterialTheme.colorScheme.surfaceContainer
) {
    Column {
        rows.forEachIndexed { i, row ->
            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            row()
        }
    }
}

@Composable
private fun Quiet(text: String, modifier: Modifier = Modifier) = Text(text, modifier, color = quiet, style = type.bodyMedium)

@Composable
private fun BigButton(@StringRes label: Int, onClick: () -> Unit) =
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        Text(stringResource(label), style = type.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }

private const val GAP = 12

/** The main page: every widget as it looks on the home screen, with live readings. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WidgetsScreen(
    readings: () -> Readings, group: Group, grid: LazyStaggeredGridState,
    onGroup: (Group) -> Unit, onOffer: (Offer) -> Unit, onTab: (Tab) -> Unit
) = TabPage(Tab.WIDGETS, onTab) { insets ->
    val painter = rememberPainter()
    Column(Modifier.fillMaxSize().padding(insets), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup().padding(horizontal = 16.dp),
            Arrangement.spacedBy(8.dp)
        ) {
            Group.values().forEach {
                FilterChip(
                    it == group, { onGroup(it) }, { Text(stringResource(it.title)) }, shape = CircleShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary, selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    ),
                )
            }
        }
        BoxWithConstraints(Modifier.widthIn(max = 600.dp).fillMaxSize()) {
            // The same proportions as a home screen: two 2×1 widgets and a gap are as tall as one 2×2.
            val half = (maxWidth - 32.dp - GAP.dp) / 2
            LazyVerticalStaggeredGrid(
                StaggeredGridCells.Fixed(2), Modifier.fillMaxSize().testTag("wall"), grid,
                contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 24.dp),
                verticalItemSpacing = GAP.dp, horizontalArrangement = Arrangement.spacedBy(GAP.dp),
            ) {
                items(
                    Offer.of(group), key = { it.key },
                    span = { if (it.cells.first == 4) StaggeredGridItemSpan.FullLine else StaggeredGridItemSpan.SingleLane }
                ) { offer ->
                    Column {
                        OfferTile(
                            offer, painter, readings,
                            Modifier.fillMaxWidth().height(if (offer.cells.second == 2) half else (half - GAP.dp) / 2)
                                .clip(shapeOf(offer))
                                .clickable(onClickLabel = stringResource(R.string.open_widget), role = Role.Button) { onOffer(offer) },
                            label = stringResource(offer.title) + ", " + cellsOf(offer)
                        )
                        // The full wall stays free of text, like a home screen.
                        if (group != Group.ALL) Text(
                            stringResource(offer.title), Modifier.padding(start = 8.dp, top = 8.dp, bottom = 4.dp).clearAndSetSemantics {},
                            style = type.labelLarge
                        )
                    }
                }
            }
        }
    }
}

private fun shapeOf(offer: Offer) = when {
    offer is Offer.Circle -> CircleShape
    offer is Offer.Extra && offer.panel.background == 0 -> CircleShape
    else -> Card
}

@Composable
private fun cellsOf(offer: Offer) = stringResource(R.string.cells, offer.cells.first, offer.cells.second)

@Composable
private fun rememberPainter() = LocalContext.current.let { remember(it) { OfferPainter(it) } }

/** The widget itself, not a picture of it. Only the drawing repeats when the readings change. */
@Composable
private fun OfferTile(offer: Offer, painter: OfferPainter, readings: () -> Readings, modifier: Modifier, label: String) =
    Canvas(modifier.semantics { contentDescription = label }) {
        drawIntoCanvas { painter.draw(it.nativeCanvas, offer, size.width, size.height, readings()) }
    }

/** One widget, large, with the button that adds it. */
@Composable
fun WidgetScreen(
    offer: Offer, readings: () -> Readings, canPlace: Boolean, phoneIsLight: Boolean,
    onStat: (Stat) -> Unit, onAdd: () -> Unit, onBack: () -> Unit, onAccess: () -> Unit, onAppInfo: () -> Unit
) = SubPage(
    stringResource(offer.title), onBack,
    footer = { if (canPlace) BigButton(R.string.add_to_home, onAdd) else Text(stringResource(R.string.add_by_hand), style = type.bodyLarge) }
) {
    val (across, down) = offer.cells
    OfferTile(
        offer, rememberPainter(), readings,
        Modifier.padding(vertical = 24.dp).align(Alignment.CenterHorizontally).fillMaxWidth(if (across == 4) 1f else .62f)
            .aspectRatio(if (across == 4 && down == 1) 4.3f else across / down.toFloat()),
        label = stringResource(offer.title)
    )
    if (offer is Offer.Circle) Box(Modifier.padding(bottom = 16.dp)) {
        Choices(offer.look.stat, Stat.values().map { it to stringResource(shortName(it)) }, onStat)
    }
    val song = readings().song
    if (offer.isPlayer && !song.allowed) {
        val allow = @Composable { LinkRow(stringResource(R.string.access_title), stringResource(R.string.access_why), onAccess) }
        // Android 13 and up block this switch for apps that don't come from a store.
        val unblock = @Composable { LinkRow(stringResource(R.string.access_blocked), stringResource(R.string.access_blocked_how), onAppInfo) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) CardOf(allow, unblock) else CardOf(allow)
    }
    val example = offer.isPlayer && song.title == null
    val notes = listOfNotNull(
        stringResource(if (example) R.string.widget_example else R.string.widget_live, cellsOf(offer)),
        stringResource(R.string.player_note).takeIf { offer.isPlayer },
        stringResource(R.string.player_lock_note).takeIf { offer.isPlayer },
        stringResource(R.string.widget_cpu_note).takeIf { offer.showsCpu && !readings().trueCpu },
        stringResource(R.string.widget_light_note).takeIf { phoneIsLight },
        stringResource(R.string.widget_change_note).takeIf { Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !(offer is Offer.Extra && offer.panel == Panel.CLOCK) },
    )
    CardOf(*notes.map<String, @Composable () -> Unit> { { Text(it, Modifier.padding(16.dp), style = type.bodyLarge) } }.toTypedArray())
}

@StringRes
private fun shortName(stat: Stat) = when (stat) {
    Stat.CPU -> R.string.stat_cpu
    Stat.RAM -> R.string.label_ram
    Stat.BATTERY -> R.string.stat_battery
    Stat.NETWORK -> R.string.stat_network
}

/** The number in LED digits, with its unit in the normal font. */
@Composable
private fun Reading(stat: Stat, value: Float?, size: TextUnit, modifier: Modifier = Modifier) {
    val measure = Stats.measure(stat, value)
    val alert = Stats.needsAttention(stat, value)
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        Text(
            measure.number, Modifier.alignByBaseline(), fontFamily = Led, fontSize = size, lineHeight = size,
            color = if (alert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        if (measure.unit.isNotEmpty()) Text(measure.unit, Modifier.alignByBaseline().padding(start = 6.dp), color = quiet, fontSize = 14.sp)
    }
}

@Composable
private fun Graph(stat: Stat, history: History, modifier: Modifier) {
    val context = LocalContext.current
    val kit = remember(context) { DrawKit(context) }
    Canvas(modifier) {
        drawIntoCanvas {
            val canvas = it.nativeCanvas
            canvas.save()
            canvas.scale(density, density)
            kit.graph(
                canvas, android.graphics.RectF(0f, 0f, size.width / density, size.height / density),
                stat, history, kit.accent(stat), 2f, shade = 36
            )
            canvas.restore()
        }
    }
}

@StringRes
private fun nameOf(stat: Stat, trueCpu: Boolean) = when (stat) {
    Stat.CPU -> if (trueCpu) R.string.stat_cpu else R.string.stat_cpu_clock
    Stat.RAM -> R.string.stat_ram
    Stat.BATTERY -> R.string.stat_battery
    Stat.NETWORK -> R.string.stat_network
}

/** What needs attention, most urgent first. */
@StringRes
fun problems(readings: Readings): List<Int> = listOfNotNull(
    R.string.problem_hot.takeIf { readings.battery?.hot == true },
    R.string.problem_cpu.takeIf { Stats.needsAttention(Stat.CPU, readings.of(Stat.CPU).latest) },
    R.string.problem_ram.takeIf { Stats.needsAttention(Stat.RAM, readings.of(Stat.RAM).latest) },
    R.string.problem_battery.takeIf { Stats.needsAttention(Stat.BATTERY, readings.of(Stat.BATTERY).latest) },
)

@Composable
fun ReadingsScreen(readings: Readings, slowed: Boolean, onStat: (Stat) -> Unit, onAllow: () -> Unit, onTab: (Tab) -> Unit) =
    TabPage(Tab.READINGS, onTab) { insets ->
        Scrolling(insets) {
            val problems = problems(readings)
            Row(Modifier.padding(bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                if (problems.isNotEmpty()) {
                    Icon(painterResource(R.drawable.ic_warning), null, Modifier.padding(end = 12.dp).size(28.dp), MaterialTheme.colorScheme.error)
                }
                Column {
                    val unread = Stat.values().all { readings.of(it).latest == null }
                    Text(
                        stringResource(problems.firstOrNull() ?: if (unread) R.string.problem_unread else R.string.problem_none),
                        style = type.titleLarge
                    )
                    problems.drop(1).forEach { Text(stringResource(it), Modifier.padding(top = 4.dp), style = type.bodyLarge) }
                }
            }
            if (slowed) CardOf({ LinkRow(stringResource(R.string.allow_refresh), stringResource(R.string.allow_refresh_why), onAllow) })
            CardOf(*Stat.values().map<Stat, @Composable () -> Unit> { { StatRow(it, readings) { onStat(it) } } }.toTypedArray())
        }
    }

@Composable
private fun StatRow(stat: Stat, readings: Readings, onClick: () -> Unit) {
    val note = when (stat) {
        Stat.CPU -> readings.cores.mapNotNull { it.current }.maxOrNull()?.let {
            stringResource(R.string.note_cores, readings.cores.size, Stats.gigahertz(it))
        }
        Stat.RAM -> readings.memory?.let { stringResource(R.string.note_memory, Stats.gibibytes(it.usedBytes), Stats.gibibytes(it.totalBytes)) }
        Stat.BATTERY -> readings.battery?.let { listOfNotNull(powerName(LocalContext.current, it.power), it.celsius?.let(Stats::celsius)).joinToString(", ") }
        Stat.NETWORK -> stringResource(R.string.note_upload, speed(readings.upload.latest))
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.open_details), onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(nameOf(stat, readings.trueCpu)), style = type.titleMedium)
            Reading(stat, readings.of(stat).latest, 32.sp, Modifier.padding(vertical = 4.dp))
            if (!note.isNullOrEmpty()) Quiet(note)
        }
        Graph(stat, readings.of(stat), Modifier.padding(start = 12.dp).size(width = 128.dp, height = 56.dp))
    }
}

private fun speed(value: Float?) = Stats.measure(Stat.NETWORK, value).let { "${it.number} ${it.unit}".trim() }

@Composable
fun DetailScreen(stat: Stat, readings: Readings, onBack: () -> Unit) = SubPage(stringResource(nameOf(stat, readings.trueCpu)), onBack) {
    val history = readings.of(stat)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Reading(stat, history.latest, 72.sp)
        if (Stats.needsAttention(stat, history.latest)) {
            Icon(painterResource(R.drawable.ic_warning), stringResource(R.string.needs_attention), Modifier.padding(start = 16.dp).size(32.dp), MaterialTheme.colorScheme.error)
        }
    }
    readings.battery?.takeIf { stat == Stat.BATTERY }?.let {
        val full = it.fullInMs?.let { ms -> stringResource(R.string.charge_full_in, Stats.duration(ms)) }
        Quiet(listOfNotNull(powerName(LocalContext.current, it.power), full).joinToString(". "), Modifier.padding(top = 4.dp))
    }
    Spacer(Modifier.height(20.dp))
    CardOf({
        Column(Modifier.padding(16.dp)) {
            Graph(stat, history, Modifier.fillMaxWidth().height(120.dp))
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.SpaceBetween) {
                Quiet(stringResource(R.string.graph_from, History.SIZE * StatsSampler.LIVE_MS / 1000))
                Quiet(stringResource(R.string.graph_to))
            }
        }
    })
    val facts = facts(stat, readings)
    if (facts.isNotEmpty()) CardOf(*facts.map<Pair<String, String>, @Composable () -> Unit> { (name, value) ->
        {
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(16.dp), Arrangement.SpaceBetween) {
                Text(name, Modifier.weight(1f).padding(end = 16.dp), color = quiet, style = type.bodyLarge)
                Text(value, style = type.bodyLarge)
            }
        }
    }.toTypedArray())
    val note = when (stat) {
        Stat.CPU -> R.string.about_clock_load.takeIf { !readings.trueCpu }
        Stat.NETWORK -> R.string.about_network
        else -> null
    }
    if (note != null) Quiet(stringResource(note), Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
}

/** The rows of a details page. Anything the phone doesn't report is left out. */
@Composable
private fun facts(stat: Stat, readings: Readings): List<Pair<String, String>> = when (stat) {
    Stat.CPU -> readings.cores.mapIndexed { i, core ->
        stringResource(R.string.fact_core, i + 1) to
            (core.current?.let { stringResource(R.string.fact_of, Stats.gigahertz(it).removeSuffix(" GHz"), Stats.gigahertz(core.max)) } ?: stringResource(R.string.fact_off))
    }
    Stat.RAM -> readings.memory?.let {
        listOf(
            stringResource(R.string.fact_used) to Stats.gibibytes(it.usedBytes),
            stringResource(R.string.fact_available) to Stats.gibibytes(it.totalBytes - it.usedBytes),
            stringResource(R.string.fact_total) to Stats.gibibytes(it.totalBytes),
        )
    }.orEmpty()
    Stat.BATTERY -> readings.battery?.let { battery ->
        listOfNotNull(
            battery.celsius?.let { stringResource(R.string.fact_temperature) to Stats.celsius(it) },
            battery.volts?.let { stringResource(R.string.fact_voltage) to Stats.volts(it) },
            battery.source?.let { stringResource(R.string.fact_source) to stringResource(it) },
            battery.health?.let { stringResource(R.string.fact_health) to stringResource(it) },
        )
    }.orEmpty()
    Stat.NETWORK -> listOfNotNull(
        stringResource(R.string.fact_download) to speed(readings.download.latest),
        stringResource(R.string.fact_upload) to speed(readings.upload.latest),
        readings.dataBytes?.let { stringResource(R.string.fact_data) to Stats.gigabytes(it) },
    )
}

/** A row that opens something. */
@Composable
private fun LinkRow(title: String, note: String, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically
) {
    Column(Modifier.weight(1f).padding(end = 12.dp)) {
        Text(title, style = type.titleMedium)
        Quiet(note)
    }
    Icon(painterResource(R.drawable.ic_next), null)
}

@Composable
fun SettingsScreen(
    seconds: Int, design: WidgetStyle, version: String,
    onSeconds: (Int) -> Unit, onDesign: () -> Unit, onHelp: () -> Unit, onTab: (Tab) -> Unit
) = TabPage(Tab.SETTINGS, onTab) { insets ->
    Scrolling(insets) {
        CardOf(
            {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.update_every), Modifier.padding(bottom = 12.dp), style = type.titleMedium)
                    Choices(seconds, Settings.REFRESH_CHOICES.map { it to stringResource(R.string.seconds, it) }, onSeconds)
                    Quiet(stringResource(R.string.update_note), Modifier.padding(top = 12.dp))
                }
            },
            { LinkRow(stringResource(R.string.default_design), stringResource(design.title), onDesign) },
            { LinkRow(stringResource(R.string.help_title), stringResource(R.string.help_note), onHelp) },
        )
        CardOf({
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(Modifier.size(56.dp))
                Column(Modifier.padding(start = 16.dp)) {
                    Text("${stringResource(R.string.app_name)} $version", style = type.titleMedium)
                    Quiet(stringResource(R.string.privacy))
                }
            }
        })
    }
}

/** The app's icon, as the launcher shows it. */
@Composable
private fun AppIcon(modifier: Modifier) = Box(modifier.clip(CircleShape).background(colorResource(R.color.app_background))) {
    // Launchers show the middle two thirds of an icon.
    Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.fillMaxSize().scale(1.5f))
}

/** One of a few, side by side, or in two rows where large text needs the room. */
@Composable
private fun <T> Choices(chosen: T, choices: List<Pair<T, String>>, onChoose: (T) -> Unit) {
    val room = LocalConfiguration.current.let { it.screenWidthDp / it.fontScale }
    val perRow = if (choices.size > 3 && room < 300) 2 else choices.size
    Column(Modifier.clip(Card).background(MaterialTheme.colorScheme.secondaryContainer).selectableGroup()) {
        choices.chunked(perRow).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { (value, label) -> Choice(label, value == chosen, Modifier.weight(1f)) { onChoose(value) } }
            }
        }
    }
}

@Composable
private fun Choice(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) = Box(
    modifier.heightIn(min = 48.dp).clip(Card).background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
        .selectable(selected, role = Role.RadioButton, onClick = onClick).padding(horizontal = 4.dp),
    Alignment.Center
) {
    Text(
        label, style = type.labelLarge, textAlign = TextAlign.Center,
        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer
    )
}

@Composable
fun HelpScreen(maker: String, onBack: () -> Unit, onOpen: () -> Unit) =
    SubPage(stringResource(R.string.help_title), onBack, footer = { BigButton(R.string.help_open, onOpen) }) {
        Text(stringResource(R.string.help_why), Modifier.padding(bottom = 16.dp), style = type.bodyLarge)
        val steps = listOf(R.string.help_step_open, R.string.help_step_battery, R.string.help_step_unrestricted) +
            listOfNotNull(makerStep(maker))
        CardOf(*steps.mapIndexed<Int, @Composable () -> Unit> { i, step ->
            {
                Row(Modifier.padding(16.dp)) {
                    Text("${i + 1}.", Modifier.widthIn(min = 28.dp), style = type.bodyLarge, fontWeight = FontWeight.Bold)
                    Text(stringResource(step), style = type.bodyLarge)
                }
            }
        }.toTypedArray())
        Quiet(stringResource(R.string.help_names), Modifier.padding(horizontal = 16.dp))
    }

/** Some brands have a second switch that stops apps. */
@StringRes
fun makerStep(maker: String): Int? = when (maker.lowercase()) {
    "samsung" -> R.string.help_step_samsung
    "xiaomi", "redmi", "poco", "oppo", "realme", "oneplus", "vivo", "iqoo" -> R.string.help_step_autostart
    else -> null
}

@Composable
fun WelcomeScreen(onStart: () -> Unit) = Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
    TiltedWall(Modifier.fillMaxWidth().weight(1f))
    Column(Modifier.widthIn(max = 600.dp).navigationBarsPadding().padding(24.dp)) {
        Text(stringResource(R.string.welcome_title), Modifier.semantics { heading() }, style = type.headlineMedium, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.welcome_text), Modifier.padding(top = 12.dp, bottom = 24.dp), color = quiet, style = type.bodyLarge)
        BigButton(R.string.welcome_start, onStart)
    }
}

/** The widgets laid out at an angle, running off the edges. The readings here are examples. */
@Composable
private fun TiltedWall(modifier: Modifier) {
    val painter = rememberPainter()
    val picture = stringResource(R.string.welcome_picture)
    Canvas(modifier.clipToBounds().semantics { contentDescription = picture }) {
        val cell = 62.dp.toPx()
        val gap = 10.dp.toPx()
        rotate(-28f) {
            WELCOME.forEach { (key, column, row) ->
                val offer = Offer.find(key) ?: return@forEach
                val (across, down) = offer.cells
                translate(center.x + column * (cell + gap), center.y + row * (cell + gap)) {
                    drawIntoCanvas {
                        painter.draw(
                            it.nativeCanvas, offer, across * cell + (across - 1) * gap, down * cell + (down - 1) * gap, SampleData.readings
                        )
                    }
                }
            }
        }
    }
}

/** Where each widget stands on the first page, in cells from the middle. */
private val WELCOME = listOf(
    Triple("main,TERMINAL", -6, -5), Triple("circle,GAUGE", -2, -5), Triple("extra,CORES", 0, -5), Triple("main,CLASSIC", 2, -5),
    Triple("circle,LIQUID", -6, -3), Triple("extra,STORAGE", -4, -3), Triple("extra,PILL_RAM", -4, -2), Triple("main,CLUSTER", -2, -3), Triple("circle,PIE", 2, -3), Triple("extra,UPTIME", 4, -3),
    Triple("extra,NETWORK", -7, -1), Triple("circle,DOT_RING", -3, -1), Triple("main,DOT_MATRIX", -1, -1), Triple("circle,SEGMENTS", 3, -1),
    Triple("main,BARS", -7, 0), Triple("extra,PILL_CPU", -3, 1), Triple("extra,CIRCLE_ROW", -1, 1), Triple("extra,BATTERY", 3, 1),
    Triple("circle,DIGITAL_DIAL", -5, 2), Triple("main,RACE", -3, 2), Triple("extra,TRIPLE_RINGS", 1, 2), Triple("main,RINGS", 3, 2),
    Triple("extra,HEATMAP_CPU", -5, 4), Triple("circle,REV_COUNTER", -1, 4), Triple("extra,CLOCK", 1, 4),
    Triple("main,MATERIAL_YOU", -5, 5), Triple("extra,ODOMETER", -1, 6),
)
