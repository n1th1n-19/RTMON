package io.github.n1th1n19.rtmon

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Led = FontFamily(Font(R.font.doto_round_black))

/** The widgets' own colors, so the app and the widgets always match. */
@Composable
fun RtmonTheme(content: @Composable () -> Unit) {
    val surface = colorResource(R.color.widget_graph_background)
    val ink = colorResource(R.color.widget_ink)
    val base = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
    val colors = base.copy(
        primary = ink, onPrimary = surface, background = surface, onBackground = ink, surface = surface, onSurface = ink,
        onSurfaceVariant = colorResource(R.color.widget_label), outlineVariant = colorResource(R.color.widget_grid),
        error = colorResource(R.color.widget_warning),
    )
    MaterialTheme(colors) { Surface(Modifier.fillMaxSize(), color = surface, content = content) }
}

private val quiet @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant

/** A scrolling page with an optional button that stays at the bottom. */
@Composable
private fun Page(footer: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) =
    Box(Modifier.fillMaxSize().safeDrawingPadding(), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 600.dp).padding(horizontal = 20.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp), content = content)
            if (footer != null) Box(Modifier.padding(vertical = 16.dp)) { footer() }
        }
    }

@Composable
private fun Title(text: String, modifier: Modifier = Modifier) = Text(
    text, modifier.semantics { heading() }, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold
)

@Composable
private fun Quiet(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, color = quiet, fontSize = 14.sp, lineHeight = 20.sp)

@Composable
private fun Header(title: String, onBack: () -> Unit) {
    IconButton(onBack, Modifier.offset(x = (-12).dp)) {
        Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
    }
    Title(title, Modifier.padding(top = 4.dp, bottom = 16.dp))
}

@Composable
private fun BigButton(@StringRes label: Int, onClick: () -> Unit) =
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        Text(stringResource(label), fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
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
fun DashboardScreen(
    readings: Readings, slowed: Boolean, onStat: (Stat) -> Unit, onSettings: () -> Unit, onAdd: () -> Unit, onAllow: () -> Unit
) = Page(footer = { BigButton(R.string.add_a_widget, onAdd) }) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(stringResource(R.string.app_name), fontFamily = Led, fontSize = 24.sp)
        IconButton(onSettings, Modifier.offset(x = 12.dp)) {
            Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings))
        }
    }
    val problems = problems(readings)
    Row(Modifier.padding(top = 12.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        if (problems.isNotEmpty()) {
            Icon(painterResource(R.drawable.ic_warning), null, Modifier.padding(end = 12.dp).size(28.dp), MaterialTheme.colorScheme.error)
        }
        Column {
            val unread = Stat.values().all { readings.of(it).latest == null }
            Title(stringResource(problems.firstOrNull() ?: if (unread) R.string.problem_unread else R.string.problem_none))
            problems.drop(1).forEach { Text(stringResource(it), Modifier.padding(top = 4.dp), fontSize = 16.sp) }
        }
    }
    if (slowed) {
        HorizontalDivider()
        LinkRow(stringResource(R.string.allow_refresh), stringResource(R.string.allow_refresh_why), onAllow)
    }
    Stat.values().forEach { stat ->
        HorizontalDivider()
        StatRow(stat, readings) { onStat(stat) }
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
        Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.open_details), onClick = onClick).padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(nameOf(stat, readings.trueCpu)), fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Reading(stat, readings.of(stat).latest, 32.sp, Modifier.padding(vertical = 4.dp))
            if (!note.isNullOrEmpty()) Quiet(note)
        }
        Graph(stat, readings.of(stat), Modifier.padding(start = 12.dp).size(width = 128.dp, height = 56.dp))
    }
}

private fun speed(value: Float?) = Stats.measure(Stat.NETWORK, value).let { "${it.number} ${it.unit}".trim() }

@Composable
fun DetailScreen(stat: Stat, readings: Readings, onBack: () -> Unit) = Page {
    val history = readings.of(stat)
    Header(stringResource(nameOf(stat, readings.trueCpu)), onBack)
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
    Spacer(Modifier.height(24.dp))
    HorizontalDivider()
    Graph(stat, history, Modifier.fillMaxWidth().height(120.dp))
    HorizontalDivider()
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 20.dp), Arrangement.SpaceBetween) {
        Quiet(stringResource(R.string.graph_from, History.SIZE * StatsSampler.LIVE_MS / 1000))
        Quiet(stringResource(R.string.graph_to))
    }
    facts(stat, readings).forEach { (name, value) ->
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 14.dp), Arrangement.SpaceBetween) {
            Text(name, Modifier.weight(1f).padding(end = 16.dp), color = quiet, fontSize = 16.sp)
            Text(value, fontSize = 16.sp)
        }
    }
    val note = when (stat) {
        Stat.CPU -> R.string.about_clock_load.takeIf { !readings.trueCpu }
        Stat.NETWORK -> R.string.about_network
        else -> null
    }
    if (note != null) {
        HorizontalDivider()
        Quiet(stringResource(note), Modifier.padding(vertical = 16.dp))
    }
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
    Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically
) {
    Column(Modifier.weight(1f).padding(end = 12.dp)) {
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Quiet(note)
    }
    Icon(painterResource(R.drawable.ic_next), null)
}

@Composable
fun SettingsScreen(
    theme: AppTheme, seconds: Int, design: WidgetStyle, onBack: () -> Unit, onTheme: (AppTheme) -> Unit,
    onSeconds: (Int) -> Unit, onDesign: () -> Unit, onHelp: () -> Unit
) = Page(footer = { Quiet(stringResource(R.string.privacy)) }) {
    Header(stringResource(R.string.settings), onBack)
    HorizontalDivider()
    Choices(
        stringResource(R.string.theme), stringResource(R.string.theme_note), theme,
        listOf(
            AppTheme.SYSTEM to stringResource(R.string.theme_system),
            AppTheme.LIGHT to stringResource(R.string.theme_light),
            AppTheme.DARK to stringResource(R.string.theme_dark),
        ), onTheme
    )
    HorizontalDivider()
    Choices(
        stringResource(R.string.update_every), stringResource(R.string.update_note), seconds,
        Settings.REFRESH_CHOICES.map { it to stringResource(R.string.seconds, it) }, onSeconds
    )
    HorizontalDivider()
    LinkRow(stringResource(R.string.default_design), stringResource(design.title), onDesign)
    HorizontalDivider()
    LinkRow(stringResource(R.string.help_title), stringResource(R.string.help_note), onHelp)
}

@Composable
private fun <T> Choices(title: String, note: String, chosen: T, choices: List<Pair<T, String>>, onChoose: (T) -> Unit) =
    Column(Modifier.padding(vertical = 16.dp)) {
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp).selectableGroup(), Arrangement.spacedBy(8.dp)) {
            choices.forEach { (value, label) ->
                val selected = value == chosen
                Surface(
                    Modifier.weight(1f).clip(CircleShape).selectable(selected, role = Role.RadioButton) { onChoose(value) },
                    shape = CircleShape,
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else quiet),
                ) {
                    Box(Modifier.heightIn(min = 48.dp).padding(horizontal = 6.dp), Alignment.Center) {
                        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        Quiet(note)
    }

@Composable
fun HelpScreen(maker: String, onBack: () -> Unit, onOpen: () -> Unit) = Page(footer = { BigButton(R.string.help_open, onOpen) }) {
    Header(stringResource(R.string.help_title), onBack)
    Text(stringResource(R.string.help_why), fontSize = 16.sp, lineHeight = 24.sp)
    val steps = listOf(R.string.help_step_open, R.string.help_step_battery, R.string.help_step_unrestricted) +
        listOfNotNull(makerStep(maker))
    steps.forEachIndexed { i, step ->
        Row(Modifier.padding(top = 16.dp)) {
            Text("${i + 1}.", Modifier.width(28.dp), fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold)
            Text(stringResource(step), fontSize = 16.sp, lineHeight = 24.sp)
        }
    }
    Quiet(stringResource(R.string.help_names), Modifier.padding(top = 20.dp))
}

/** Some brands have a second switch that stops apps. */
@StringRes
fun makerStep(maker: String): Int? = when (maker.lowercase()) {
    "samsung" -> R.string.help_step_samsung
    "xiaomi", "redmi", "poco", "oppo", "realme", "oneplus", "vivo", "iqoo" -> R.string.help_step_autostart
    else -> null
}

@Composable
fun AddScreen(onBack: () -> Unit, onMain: () -> Unit, onCircle: () -> Unit, onMore: () -> Unit) = Page {
    Header(stringResource(R.string.add_a_widget), onBack)
    AddRow(R.drawable.preview_main, 240.dp, R.string.add_main, R.string.add_main_note, onMain)
    AddRow(R.drawable.preview_circle, 74.dp, R.string.add_circle, R.string.add_circle_note, onCircle)
    AddRow(R.drawable.preview_strip, 240.dp, R.string.add_more, R.string.add_more_note, onMore)
}

@Composable
private fun AddRow(@DrawableRes preview: Int, width: Dp, @StringRes title: Int, @StringRes note: Int, onClick: () -> Unit) {
    HorizontalDivider()
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 20.dp)) {
        Image(painterResource(preview), null, Modifier.width(width), contentScale = ContentScale.FillWidth)
        Text(stringResource(title), Modifier.padding(top = 12.dp), fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Quiet(stringResource(note))
    }
}

@Composable
fun WelcomeScreen(onAdd: () -> Unit, onSkip: () -> Unit) = Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.fillMaxWidth().weight(1f), Alignment.Center) {
        Landscape(isSystemInDarkTheme())
        Image(
            painterResource(R.drawable.preview_main), stringResource(R.string.welcome_picture),
            Modifier.padding(horizontal = 28.dp).widthIn(max = 420.dp).fillMaxWidth(), contentScale = ContentScale.Fit
        )
    }
    Column(Modifier.widthIn(max = 600.dp).navigationBarsPadding().padding(24.dp)) {
        Title(stringResource(R.string.welcome_title))
        Text(stringResource(R.string.welcome_text), Modifier.padding(top = 12.dp, bottom = 28.dp), color = quiet, fontSize = 16.sp, lineHeight = 24.sp)
        BigButton(R.string.add_a_widget, onAdd)
        TextButton(onSkip, Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 48.dp)) { Text(stringResource(R.string.not_now), fontSize = 16.sp) }
    }
}

/** A stand-in for a home screen's wallpaper. */
@Composable
private fun Landscape(dark: Boolean) = Canvas(Modifier.fillMaxSize().clearAndSetSemantics {}) {
    val (sky, sun, hills) = if (dark) Triple(0xFF18233F, 0xFFE9E6D2, listOf(0xFF22345A, 0xFF172848, 0xFF0E1A33))
    else Triple(0xFFA9CDE3, 0xFFF6E27A, listOf(0xFF7FB3D1, 0xFF4F8FB5, 0xFF2F6C93))
    val (w, h) = size
    drawRect(Color(sky))
    drawCircle(Color(sun), w * .13f, center.copy(x = w * .76f, y = h * .3f))
    hills.forEachIndexed { i, color ->
        val top = h * (.55f + i * .15f)
        drawPath(Path().apply {
            moveTo(0f, top)
            cubicTo(w * .3f, top - h * .14f, w * .6f, top + h * .12f, w, top - h * .04f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }, Color(color))
    }
}
