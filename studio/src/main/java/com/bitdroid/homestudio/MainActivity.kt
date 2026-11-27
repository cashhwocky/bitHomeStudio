@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.bitdroid.homestudio

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { StudioTheme { Studio() } }
    }
}

@Composable
fun StudioTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 && dark -> dynamicDarkColorScheme(ctx)
        Build.VERSION.SDK_INT >= 31 -> dynamicLightColorScheme(ctx)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

class AppInfo(val label: String, val pkg: String, val icon: ImageBitmap?)

private fun loadApps(ctx: Context): List<AppInfo> {
    val pm = ctx.packageManager
    val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(i, 0)
        .distinctBy { it.activityInfo.packageName }
        .filter { it.activityInfo.packageName != ctx.packageName }
        .map {
            val icon = try { it.loadIcon(pm).toBitmap(96, 96).asImageBitmap() } catch (e: Exception) { null }
            AppInfo(it.loadLabel(pm).toString(), it.activityInfo.packageName, icon)
        }
        .sortedBy { it.label.lowercase() }
}

private val PALETTE = listOf(
    0xFF000000, 0xFF1B1B2F, 0xFF0F172A, 0xFF1A1033, 0xFF263238, 0xFFFFFFFF, 0xFFF4F1EA, 0xFFE8EAF6,
    0xFF6750A4, 0xFF7C4DFF, 0xFF2962FF, 0xFF80D8FF, 0xFF00897B, 0xFF00E676, 0xFF43A047, 0xFFF9A825,
    0xFFFFB74D, 0xFFEF6C00, 0xFFFF7043, 0xFFE53935, 0xFFD81B60, 0xFFB23A48, 0xFF8D6E63, 0xFF90CAF9,
).map { it.toInt() }

private val FONTS = listOf(
    "sans-serif" to "Default", "sans-serif-light" to "Light", "sans-serif-medium" to "Medium",
    "sans-serif-black" to "Heavy", "sans-serif-condensed" to "Condensed", "serif" to "Serif",
    "monospace" to "Mono", "casual" to "Casual", "cursive" to "Cursive",
)

private fun fontFamily(f: String): FontFamily = when (f) {
    "serif" -> FontFamily.Serif
    "monospace" -> FontFamily.Monospace
    "cursive", "casual" -> FontFamily.Cursive
    else -> FontFamily.SansSerif
}

private fun fontWeight(f: String, bold: Boolean): FontWeight = when {
    bold || f == "sans-serif-black" -> FontWeight.Black
    f == "sans-serif-light" -> FontWeight.Light
    f == "sans-serif-medium" -> FontWeight.Medium
    else -> FontWeight.Normal
}

private val CardShape = RoundedCornerShape(28.dp)

@Composable
fun Studio() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf(Design.load(ctx)) }
    LaunchedEffect(d) { Design.save(ctx, d) }

    var apps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
    LaunchedEffect(Unit) { apps = withContext(Dispatchers.IO) { loadApps(ctx) } }

    var picking by remember { mutableStateOf<String?>(null) }
    var building by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var builtApk by remember { mutableStateOf<java.io.File?>(null) }

    fun install(file: java.io.File) {
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            status = "Allow bitHome Studio to install apps, then tap Install again."
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun build() {
        building = true; status = "Building your launcher…"; builtApk = null
        scope.launch {
            try {
                val pkg = d.packageName ?: ApkBuilder.newPackageName(d.name)
                val res = withContext(Dispatchers.IO) { ApkBuilder.build(ctx, d.copy(packageName = pkg), pkg) }
                d = d.copy(packageName = pkg)
                builtApk = res.apk
                status = "Built ${d.name} ✓  (${res.apk.length() / 1024} KB)"
                install(res.apk)
            } catch (e: Exception) {
                status = "Build failed: ${e.message ?: e.javaClass.simpleName}"
            } finally { building = false }
        }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.surface) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(Modifier.padding(start = 24.dp, top = 16.dp)) {
                Text("bitHome Studio", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                Text("Design a launcher. Get a real one.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Text("Home styles", Modifier.padding(start = 24.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(Design.PRESETS) { p ->
                    PresetCard(p, selected = d.preset == p.preset) { d = d.withPreset(p) }
                }
            }

            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Preview(d, apps) }

            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Section("Name") {
                    OutlinedTextField(
                        value = d.name, onValueChange = { d = d.copy(name = it.take(40)) },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                        supportingText = { Text("The launcher's app name on your phone.") }
                    )
                }

                Section("Background & colors") {
                    Chips(listOf("wallpaper" to "Wallpaper", "color" to "Solid", "gradient" to "Gradient"), d.bgType) { d = d.copy(bgType = it) }
                    if (d.bgType != "wallpaper") { SectionLabel("Color"); Swatches(d.color1) { d = d.copy(color1 = it) } }
                    if (d.bgType == "gradient") { SectionLabel("Second color"); Swatches(d.color2) { d = d.copy(color2 = it) } }
                    SectionLabel("Darken ${d.dim}%")
                    Slider(d.dim.toFloat(), { d = d.copy(dim = it.toInt()) }, valueRange = 0f..80f)
                    SectionLabel("Text")
                    Chips(listOf("light" to "Light text", "dark" to "Dark text"), if (d.darkText) "dark" else "light") {
                        d = d.copy(textColor = if (it == "light") Design.WHITE else Design.INK)
                    }
                    SectionLabel("Accent"); Swatches(d.accent) { d = d.copy(accent = it) }
                    SectionLabel("Font"); Chips(FONTS, d.font) { d = d.copy(font = it) }
                    Toggle("Hide status bar", d.hideStatusBar) { d = d.copy(hideStatusBar = it) }
                }

                Section("Clock") {
                    Chips(listOf("big" to "Big", "stacked" to "Stacked", "split" to "Split", "analog" to "Analog",
                        "minimal" to "Minimal", "none" to "None"), d.clockStyle) { d = d.copy(clockStyle = it) }
                    if (d.clockStyle in listOf("big", "stacked", "split", "analog")) {
                        SectionLabel("Size ${d.clockSize}")
                        Slider(d.clockSize.toFloat(), { d = d.copy(clockSize = it.toInt()) }, valueRange = 40f..130f)
                    }
                    SectionLabel("Position")
                    Chips(listOf("top" to "Top", "center" to "Middle"), d.clockPosition) { d = d.copy(clockPosition = it) }
                    Chips(listOf("center" to "Centered", "start" to "Left"), d.clockAlign) { d = d.copy(clockAlign = it) }
                    Toggle("Accent-colored clock", d.clockAccent) { d = d.copy(clockAccent = it) }
                    Toggle("24-hour", d.use24h) { d = d.copy(use24h = it) }
                    Toggle("Show date", d.showDate) { d = d.copy(showDate = it) }
                }

                Section("Home grid") {
                    SectionLabel("Columns ${d.columns}")
                    Slider(d.columns.toFloat(), { d = d.copy(columns = it.toInt()) }, valueRange = 3f..6f, steps = 2)
                    SectionLabel("Rows ${d.rows}")
                    Slider(d.rows.toFloat(), { d = d.copy(rows = it.toInt()) }, valueRange = 3f..7f, steps = 3)
                    SectionLabel("Pages ${d.pages}")
                    Slider(d.pages.toFloat(), { d = d.copy(pages = it.toInt()) }, valueRange = 1f..3f, steps = 1)
                    Toggle("Page dots", d.pageDots) { d = d.copy(pageDots = it) }
                    PickRow("Starting home apps", d.homeApps.size, apps.filter { it.pkg in d.homeApps }) { picking = "home" }
                    Text("On your phone: long-press any app and drag it anywhere. Hold it at the screen edge to move it to another page.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Section("Icons") {
                    SectionLabel("Shape")
                    Chips(listOf("circle" to "Circle", "squircle" to "Squircle", "rounded" to "Rounded", "square" to "Square",
                        "teardrop" to "Teardrop", "original" to "App's own"), d.iconShape) { d = d.copy(iconShape = it) }
                    SectionLabel("Style")
                    Chips(listOf("original" to "Full color", "mono" to "Themed", "bubble" to "Bubble"), d.iconTheme) { d = d.copy(iconTheme = it) }
                    SectionLabel("Icon size ${d.iconSize}")
                    Slider(d.iconSize.toFloat(), { d = d.copy(iconSize = it.toInt()) }, valueRange = 40f..76f)
                    Toggle("App names", d.labels) { d = d.copy(labels = it) }
                    if (d.labels) {
                        SectionLabel("Name size ${d.labelSize}")
                        Slider(d.labelSize.toFloat(), { d = d.copy(labelSize = it.toInt()) }, valueRange = 9f..16f, steps = 6)
                    }
                }

                Section("Dock & search") {
                    Chips(listOf("pill" to "Pill", "glass" to "Glass", "flat" to "Flat", "none" to "No dock"), d.dockStyle) { d = d.copy(dockStyle = it) }
                    if (d.dockStyle != "none") {
                        SectionLabel("Dock slots ${d.dockCount}")
                        Slider(d.dockCount.toFloat(), { d = d.copy(dockCount = it.toInt(), dockApps = d.dockApps.take(it.toInt())) },
                            valueRange = 3f..6f, steps = 2)
                        PickRow("Starting dock apps", d.dockApps.size, apps.filter { it.pkg in d.dockApps }) { picking = "dock" }
                    }
                    SectionLabel("Search bar")
                    Chips(listOf("none" to "None", "top" to "Top", "bottom" to "Above dock"), d.searchBar) { d = d.copy(searchBar = it) }
                }

                Section("App drawer") {
                    Chips(listOf("grid" to "Grid", "list" to "List"), d.drawerStyle) { d = d.copy(drawerStyle = it) }
                    if (d.drawerStyle == "grid") {
                        SectionLabel("Columns ${d.drawerColumns}")
                        Slider(d.drawerColumns.toFloat(), { d = d.copy(drawerColumns = it.toInt()) }, valueRange = 3f..6f, steps = 2)
                    }
                    SectionLabel("Background ${d.drawerOpacity}%")
                    Slider(d.drawerOpacity.toFloat(), { d = d.copy(drawerOpacity = it.toInt()) }, valueRange = 40f..100f)
                    Toggle("Open keyboard right away", d.drawerKeyboard) { d = d.copy(drawerKeyboard = it) }
                }

                Section("Gestures") {
                    SectionLabel("Swipe up: app drawer · Swipe left/right: pages")
                    SectionLabel("Swipe down")
                    Chips(listOf("notifications" to "Notifications", "search" to "Search", "none" to "Nothing"), d.swipeDown) { d = d.copy(swipeDown = it) }
                }

                Card(shape = CardShape, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(if (d.packageName == null) "Build your launcher" else "Update your launcher",
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text("Makes a real launcher APK on this phone and installs it. Rebuilding updates the same launcher (and resets its layout to this design).",
                            style = MaterialTheme.typography.bodyMedium)
                        if (building) LinearProgressIndicator(Modifier.fillMaxWidth())
                        status?.let { Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium) }
                        Button(onClick = { build() }, enabled = !building, shape = RoundedCornerShape(50),
                            modifier = Modifier.fillMaxWidth().height(54.dp)) {
                            Text(if (d.packageName == null) "Build & install" else "Rebuild & update", fontWeight = FontWeight.SemiBold)
                        }
                        builtApk?.let { f ->
                            OutlinedButton(onClick = { install(f) }, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth()) {
                                Text("Install again")
                            }
                        }
                        OutlinedButton(
                            onClick = { ctx.startActivity(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                            shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth()
                        ) { Text("Make it my home screen") }
                        if (d.packageName != null) {
                            TextButton(onClick = { d = d.copy(packageName = null); builtApk = null; status = "Next build will be a brand-new launcher." }) {
                                Text("Start a new separate launcher")
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    picking?.let { which ->
        val selected = if (which == "home") d.homeApps else d.dockApps
        val max = if (which == "home") d.columns * d.rows * d.pages else d.dockCount
        AppPicker(
            title = if (which == "home") "Starting home apps" else "Starting dock apps",
            apps = apps, initial = selected, max = max,
            onDone = { list ->
                d = if (which == "home") d.copy(homeApps = list) else d.copy(dockApps = list)
                picking = null
            },
            onDismiss = { picking = null }
        )
    }
}

// ------------------------------------------------------------------ presets

@Composable
private fun PresetCard(p: Design, selected: Boolean, onClick: () -> Unit) {
    val text = Color(p.textColor)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(92.dp, 164.dp).clip(RoundedCornerShape(20.dp)).background(bgBrush(p))
                .border(if (selected) 3.dp else 1.dp,
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    RoundedCornerShape(20.dp))
                .clickable { onClick() }
                .padding(8.dp)
        ) {
            if (p.dim > 0) Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = p.dim / 100f)))
            Column(Modifier.fillMaxSize()) {
                val align = if (p.clockAlign == "start") Alignment.Start else Alignment.CenterHorizontally
                if (p.clockPosition == "center") Spacer(Modifier.weight(0.6f))
                Column(Modifier.fillMaxWidth(), horizontalAlignment = align) {
                    when (p.clockStyle) {
                        "analog" -> AnalogFace(p, 34.dp)
                        "stacked" -> {
                            Text("12", color = text, fontSize = 20.sp, fontWeight = FontWeight.Black, lineHeight = 20.sp)
                            Text("45", color = Color(p.accent), fontSize = 20.sp, fontWeight = FontWeight.Black, lineHeight = 20.sp)
                        }
                        "minimal" -> Text("12:45", color = text, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        "none" -> {}
                        else -> Text("12:45", color = text, fontSize = 18.sp, fontFamily = fontFamily(p.font),
                            fontWeight = fontWeight(p.font, p.clockStyle == "split"))
                    }
                }
                Spacer(Modifier.weight(1f))
                repeat(2) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        repeat(minOf(p.columns, 5)) {
                            Box(Modifier.size(10.dp).clip(shapeFor(p.iconShape)).background(
                                if (p.iconTheme == "mono") Color(p.accent).copy(alpha = 0.6f) else text.copy(alpha = 0.55f)))
                        }
                    }
                }
                if (p.dockStyle != "none") {
                    Box(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(50))
                        .background(if (p.dockStyle == "flat") Color.Transparent else text.copy(alpha = 0.2f)))
                }
            }
        }
        Text(p.preset, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp),
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

private fun bgBrush(d: Design): Brush = when (d.bgType) {
    "color" -> Brush.verticalGradient(listOf(Color(d.color1), Color(d.color1)))
    "gradient" -> Brush.verticalGradient(listOf(Color(d.color1), Color(d.color2)))
    else -> Brush.linearGradient(listOf(Color(0xFF3A3F58), Color(0xFF7A5C8F), Color(0xFFC08A6B)))
}

@Composable
private fun AnalogFace(d: Design, faceSize: Dp) {
    val hand = Color(if (d.clockAccent) d.accent else d.textColor)
    val accent = Color(d.accent)
    Canvas(Modifier.size(faceSize)) {
        val r = size.minDimension / 2f
        val c = center
        drawCircle(hand.copy(alpha = 0.15f), r, c)
        val cal = Calendar.getInstance()
        fun line(deg: Double, len: Float, w: Float, col: Color) {
            val a = Math.toRadians(deg)
            drawLine(col, c, Offset(c.x + (len * sin(a)).toFloat(), c.y - (len * cos(a)).toFloat()), w, StrokeCap.Round)
        }
        line((cal.get(Calendar.HOUR) + cal.get(Calendar.MINUTE) / 60.0) * 30, r * 0.5f, r * 0.12f, hand)
        line(cal.get(Calendar.MINUTE) * 6.0, r * 0.75f, r * 0.08f, hand)
        drawCircle(accent, r * 0.08f, c)
    }
}

// ------------------------------------------------------------------ live preview

@Composable
private fun Preview(d: Design, apps: List<AppInfo>) {
    val text = Color(d.textColor)
    val now = Date()
    val time = SimpleDateFormat(if (d.use24h) "HH:mm" else "h:mm", Locale.getDefault()).format(now)
    val byPkg = apps.associateBy { it.pkg }
    val ff = fontFamily(d.font)
    val scale = 0.5f
    val clockColor = Color(if (d.clockAccent) d.accent else d.textColor)
    Box(
        Modifier.width(230.dp).aspectRatio(9f / 19.5f).clip(RoundedCornerShape(30.dp)).background(bgBrush(d))
            .border(3.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(30.dp))
    ) {
        if (d.dim > 0) Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = d.dim / 100f)))
        if (d.bgType == "wallpaper") {
            Text("your wallpaper", color = Color.White.copy(alpha = 0.3f), fontSize = 10.sp, modifier = Modifier.align(Alignment.Center))
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 18.dp)) {
            if (d.searchBar == "top") SearchPillPreview(d, Modifier.padding(bottom = 8.dp))
            val align = if (d.clockAlign == "start") Alignment.Start else Alignment.CenterHorizontally
            if (d.clockPosition == "center") Spacer(Modifier.weight(0.55f))
            Column(Modifier.fillMaxWidth(), horizontalAlignment = align) {
                val sz = (d.clockSize * scale).sp
                when (d.clockStyle) {
                    "big" -> Text(time, color = clockColor, fontSize = sz, fontFamily = ff, fontWeight = fontWeight(d.font, false))
                    "stacked" -> {
                        Text(time.substringBefore(":").padStart(2, '0'), color = clockColor, fontSize = sz, fontFamily = ff,
                            fontWeight = FontWeight.Black, lineHeight = sz)
                        Text(time.substringAfter(":"), color = Color(d.accent), fontSize = sz, fontFamily = ff,
                            fontWeight = FontWeight.Black, lineHeight = sz)
                    }
                    "split" -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(time, color = clockColor, fontSize = sz, fontFamily = ff, fontWeight = FontWeight.Bold)
                        Column(Modifier.padding(start = 6.dp)) {
                            Text(SimpleDateFormat("EEEE", Locale.getDefault()).format(now), color = Color(d.accent), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                            Text(SimpleDateFormat("MMMM d", Locale.getDefault()).format(now), color = text, fontSize = 8.sp)
                        }
                    }
                    "analog" -> AnalogFace(d, d.clockSize.dp)
                    "minimal" -> Text(time, color = clockColor, fontSize = 15.sp, fontFamily = ff, fontWeight = FontWeight.Bold)
                }
                if (d.showDate && d.clockStyle != "split") Text(SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(now),
                    color = text.copy(alpha = 0.85f), fontSize = 8.sp, fontFamily = ff)
            }

            Column(Modifier.weight(if (d.clockPosition == "center") 1.45f else 1f).padding(top = 6.dp)) {
                val perPage = d.columns * d.rows
                val first = d.homeApps.take(perPage).map { byPkg[it] }
                for (r in 0 until d.rows) {
                    Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        for (c in 0 until d.columns) {
                            val a = first.getOrNull(r * d.columns + c)
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                if (a != null) PreviewIcon(a, d, text, d.labels, ff)
                            }
                        }
                    }
                }
            }
            if (d.pages > 1 && d.pageDots) Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.Center) {
                repeat(d.pages) { i ->
                    Box(Modifier.padding(horizontal = 2.dp).size(4.dp).clip(CircleShape).background(text.copy(alpha = if (i == 0) 1f else 0.35f)))
                }
            }
            if (d.searchBar == "bottom") SearchPillPreview(d, Modifier.padding(top = 4.dp))
            if (d.dockStyle != "none") {
                val dock = d.dockApps.mapNotNull { byPkg[it] }
                val dockMod = when (d.dockStyle) {
                    "pill" -> Modifier.clip(RoundedCornerShape(50)).background(if (d.darkText) Color.Black.copy(alpha = 0.13f) else Color.White.copy(alpha = 0.2f))
                    "glass" -> Modifier.clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = if (d.darkText) 0.33f else 0.18f))
                        .border(1.dp, Color.White.copy(alpha = 0.33f), RoundedCornerShape(16.dp))
                    else -> Modifier
                }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp).then(dockMod).padding(vertical = 5.dp)) {
                    repeat(d.dockCount) { i ->
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            dock.getOrNull(i)?.let { PreviewIcon(it, d, text, false, ff) }
                        }
                    }
                }
            }
            Box(Modifier.padding(top = 6.dp).align(Alignment.CenterHorizontally).size(22.dp, 3.dp)
                .clip(RoundedCornerShape(2.dp)).background(text.copy(alpha = 0.5f)))
        }
    }
}

@Composable
private fun SearchPillPreview(d: Design, modifier: Modifier) {
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(50))
        .background(if (d.darkText) Color.Black.copy(alpha = 0.1f) else Color.White.copy(alpha = 0.18f))
        .padding(horizontal = 10.dp, vertical = 6.dp)) {
        Text("Search apps", color = Color(d.textColor).copy(alpha = 0.8f), fontSize = 8.sp)
    }
}

private fun shapeFor(name: String): Shape = when (name) {
    "square", "original" -> RectangleShape
    "rounded" -> RoundedCornerShape(22)
    "squircle" -> RoundedCornerShape(36)
    "teardrop" -> RoundedCornerShape(50, 50, 12, 50)
    else -> CircleShape
}

@Composable
private fun PreviewIcon(a: AppInfo, d: Design, text: Color, label: Boolean, ff: FontFamily) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val size = (d.iconSize * 0.42f).dp
        val shape = shapeFor(d.iconShape)
        val icon = a.icon
        when {
            icon == null -> Box(Modifier.size(size).clip(shape).background(Color(d.accent)))
            d.iconTheme == "mono" -> Box(Modifier.size(size).clip(shape).background(Color(d.accent).copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center) {
                Image(icon, a.label, Modifier.size(size * 0.62f), colorFilter = ColorFilter.tint(Color(d.accent)))
            }
            d.iconTheme == "bubble" -> Box(Modifier.size(size).clip(shape).background(Color(d.accent).copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center) {
                Image(icon, a.label, Modifier.size(size * 0.7f))
            }
            d.iconShape == "original" -> Image(icon, a.label, Modifier.size(size))
            else -> Image(icon, a.label, Modifier.size(size).clip(shape))
        }
        if (label) Text(a.label, color = text, fontSize = (d.labelSize * 0.55f).sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center, fontFamily = ff, modifier = Modifier.widthIn(max = size + 10.dp))
    }
}

// ------------------------------------------------------------------ controls

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(shape = CardShape, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun SectionLabel(t: String) {
    Text(t, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Chips(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (key, label) ->
            FilterChip(selected = selected == key, onClick = { onSelect(key) }, label = { Text(label) },
                shape = RoundedCornerShape(50))
        }
    }
}

@Composable
private fun Swatches(selected: Int, onSelect: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PALETTE.forEach { c ->
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(Color(c))
                    .border(if (c == selected) 3.dp else 1.dp,
                        if (c == selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .clickable { onSelect(c) }
            )
        }
    }
}

@Composable
private fun Toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }, verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = onChange)
    }
}

@Composable
private fun PickRow(title: String, count: Int, chosen: List<AppInfo>, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest).clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(if (count == 0) "Tap to choose" else "$count chosen",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            chosen.take(4).forEach { a -> a.icon?.let { Image(it, null, Modifier.size(26.dp).clip(CircleShape)) } }
        }
    }
}

@Composable
private fun AppPicker(
    title: String, apps: List<AppInfo>, initial: List<String>, max: Int,
    onDone: (List<String>) -> Unit, onDismiss: () -> Unit
) {
    val sel = remember { mutableStateListOf<String>().apply { addAll(initial) } }
    var q by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(q, { q = it }, placeholder = { Text("Search") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("${sel.size} / $max · placed in the order you tap", style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(vertical = 6.dp))
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(apps.filter { q.isBlank() || it.label.contains(q, true) }, key = { it.pkg }) { a ->
                        val on = a.pkg in sel
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                if (on) sel.remove(a.pkg) else if (sel.size < max) sel.add(a.pkg)
                            }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            a.icon?.let { Image(it, null, Modifier.size(36.dp)) }
                            Text(a.label, Modifier.weight(1f).padding(start = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Checkbox(checked = on, onCheckedChange = null)
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { onDone(sel.toList()) }) { Text("Done") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
