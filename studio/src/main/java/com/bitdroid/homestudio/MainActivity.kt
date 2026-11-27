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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    0xFF1B1B2F, 0xFF0F172A, 0xFF000000, 0xFFFFFFFF, 0xFFF4F1EA, 0xFF6750A4,
    0xFF7C4DFF, 0xFF2962FF, 0xFF00897B, 0xFF43A047, 0xFFF9A825, 0xFFEF6C00,
    0xFFE53935, 0xFFD81B60, 0xFF8D6E63, 0xFF546E7A,
).map { it.toInt() }

private val CardShape = RoundedCornerShape(28.dp)

@Composable
fun Studio() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf(Design.load(ctx)) }
    LaunchedEffect(d) { Design.save(ctx, d) }

    var apps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
    LaunchedEffect(Unit) { apps = withContext(Dispatchers.IO) { loadApps(ctx) } }

    var picking by remember { mutableStateOf<String?>(null) } // "home" | "dock"
    var building by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var builtApk by remember { mutableStateOf<java.io.File?>(null) }

    fun install(file: java.io.File) {
        if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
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
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(Modifier.padding(start = 8.dp, top = 16.dp)) {
                Text("bitHome Studio", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                Text("Design a launcher. Get a real one.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Preview(d, apps) }

            Section("Name") {
                OutlinedTextField(
                    value = d.name, onValueChange = { d = d.copy(name = it.take(40)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text("This is the app's name on your phone.") }
                )
            }

            Section("Background") {
                Chips(listOf("wallpaper" to "Wallpaper", "color" to "Solid", "gradient" to "Gradient"), d.bgType) { d = d.copy(bgType = it) }
                if (d.bgType != "wallpaper") {
                    SectionLabel("Color"); Swatches(d.color1) { d = d.copy(color1 = it) }
                }
                if (d.bgType == "gradient") {
                    SectionLabel("Second color"); Swatches(d.color2) { d = d.copy(color2 = it) }
                }
                SectionLabel("Text"); Chips(listOf("light" to "Light text", "dark" to "Dark text"),
                    if (d.textColor == 0xFFFFFFFF.toInt()) "light" else "dark") {
                    d = d.copy(textColor = if (it == "light") 0xFFFFFFFF.toInt() else 0xFF1C1B1F.toInt())
                }
                SectionLabel("Accent"); Swatches(d.accent) { d = d.copy(accent = it) }
            }

            Section("Clock") {
                Chips(listOf("big" to "Big", "stacked" to "Stacked", "minimal" to "Minimal", "none" to "None"), d.clockStyle) { d = d.copy(clockStyle = it) }
                if (d.clockStyle == "big" || d.clockStyle == "stacked") {
                    SectionLabel("Size ${d.clockSize}")
                    Slider(d.clockSize.toFloat(), { d = d.copy(clockSize = it.toInt()) }, valueRange = 40f..120f)
                }
                Chips(listOf("center" to "Centered", "start" to "Left"), d.clockAlign) { d = d.copy(clockAlign = it) }
                Toggle("24-hour", d.use24h) { d = d.copy(use24h = it) }
                Toggle("Show date", d.showDate) { d = d.copy(showDate = it) }
            }

            Section("Icons") {
                Chips(listOf("circle" to "Circle", "squircle" to "Squircle", "rounded" to "Rounded", "square" to "Square"), d.iconShape) { d = d.copy(iconShape = it) }
                SectionLabel("Columns ${d.columns}")
                Slider(d.columns.toFloat(), { d = d.copy(columns = it.toInt()) }, valueRange = 3f..6f, steps = 2)
                SectionLabel("Icon size ${d.iconSize}")
                Slider(d.iconSize.toFloat(), { d = d.copy(iconSize = it.toInt()) }, valueRange = 40f..72f)
                Toggle("Show app names", d.labels) { d = d.copy(labels = it) }
            }

            Section("Home & dock") {
                PickRow("Home screen apps", d.homeApps.size, apps.filter { it.pkg in d.homeApps }) { picking = "home" }
                PickRow("Dock apps (max 5)", d.dockApps.size, apps.filter { it.pkg in d.dockApps }) { picking = "dock" }
                SectionLabel("Dock style")
                Chips(listOf("pill" to "Pill", "flat" to "Flat", "none" to "No dock"), d.dockStyle) { d = d.copy(dockStyle = it) }
                SectionLabel("App drawer (swipe up)")
                Chips(listOf("grid" to "Grid", "list" to "List"), d.drawerStyle) { d = d.copy(drawerStyle = it) }
            }

            Card(shape = CardShape, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (d.packageName == null) "Build your launcher" else "Update your launcher",
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text("Makes a real launcher APK on this phone and installs it. Rebuilding updates the same launcher.",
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
                        onClick = {
                            ctx.startActivity(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        },
                        shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth()
                    ) { Text("Make it my home screen") }
                    if (d.packageName != null) {
                        TextButton(onClick = { d = d.copy(packageName = null); builtApk = null; status = "Next build will be a brand-new launcher." }) {
                            Text("Start a new separate launcher")
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    picking?.let { which ->
        val selected = if (which == "home") d.homeApps else d.dockApps
        val max = if (which == "home") d.columns * 5 else 5
        AppPicker(
            title = if (which == "home") "Home screen apps" else "Dock apps",
            apps = apps, initial = selected, max = max,
            onDone = { list ->
                d = if (which == "home") d.copy(homeApps = list) else d.copy(dockApps = list)
                picking = null
            },
            onDismiss = { picking = null }
        )
    }
}

// ------------------------------------------------------------------ preview

@Composable
private fun Preview(d: Design, apps: List<AppInfo>) {
    val text = Color(d.textColor)
    val bg: Brush = when (d.bgType) {
        "color" -> Brush.verticalGradient(listOf(Color(d.color1), Color(d.color1)))
        "gradient" -> Brush.verticalGradient(listOf(Color(d.color1), Color(d.color2)))
        else -> Brush.linearGradient(listOf(Color(0xFF3A3F58), Color(0xFF7A5C8F), Color(0xFFC08A6B)))
    }
    val now = Date()
    val time = SimpleDateFormat(if (d.use24h) "HH:mm" else "h:mm", Locale.getDefault()).format(now)
    val byPkg = apps.associateBy { it.pkg }
    val scale = 0.5f
    Box(
        Modifier.width(220.dp).aspectRatio(9f / 19.5f).clip(RoundedCornerShape(30.dp)).background(bg)
            .border(3.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(30.dp))
    ) {
        if (d.bgType == "wallpaper") {
            Text("your wallpaper", color = Color.White.copy(alpha = 0.35f), fontSize = 10.sp,
                modifier = Modifier.align(Alignment.Center))
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 20.dp)) {
            val align = if (d.clockAlign == "start") Alignment.Start else Alignment.CenterHorizontally
            Column(Modifier.fillMaxWidth(), horizontalAlignment = align) {
                when (d.clockStyle) {
                    "big" -> Text(time, color = text, fontSize = (d.clockSize * scale).sp, fontWeight = FontWeight.Light)
                    "stacked" -> {
                        Text(time.substringBefore(":").padStart(2, '0'), color = text, fontSize = (d.clockSize * scale).sp,
                            fontWeight = FontWeight.Black, lineHeight = (d.clockSize * scale).sp)
                        Text(time.substringAfter(":"), color = Color(d.accent), fontSize = (d.clockSize * scale).sp,
                            fontWeight = FontWeight.Black, lineHeight = (d.clockSize * scale).sp)
                    }
                    "minimal" -> Text(time, color = text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                }
                if (d.showDate) Text(SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(now),
                    color = text.copy(alpha = 0.85f), fontSize = 9.sp)
            }
            Spacer(Modifier.weight(1f))
            val home = d.homeApps.mapNotNull { byPkg[it] }
            home.chunked(d.columns).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                    row.forEach { PreviewIcon(it, d, text, Modifier.weight(1f), d.labels) }
                    repeat(d.columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            val dock = d.dockApps.mapNotNull { byPkg[it] }
            if (d.dockStyle != "none" && dock.isNotEmpty()) {
                val dockMod = if (d.dockStyle == "pill")
                    Modifier.clip(RoundedCornerShape(50)).background(if (d.textColor == 0xFFFFFFFF.toInt()) Color.White.copy(alpha = 0.2f) else Color.Black.copy(alpha = 0.13f))
                else Modifier
                Row(Modifier.fillMaxWidth().padding(top = 6.dp).then(dockMod).padding(vertical = 6.dp)) {
                    dock.forEach { PreviewIcon(it, d, text, Modifier.weight(1f), false) }
                }
            }
            Box(Modifier.padding(top = 8.dp).align(Alignment.CenterHorizontally).size(22.dp, 3.dp)
                .clip(RoundedCornerShape(2.dp)).background(text.copy(alpha = 0.5f)))
        }
    }
}

private fun shapeFor(name: String): Shape = when (name) {
    "square" -> RectangleShape
    "rounded" -> RoundedCornerShape(22)
    "squircle" -> RoundedCornerShape(36)
    else -> CircleShape
}

@Composable
private fun PreviewIcon(a: AppInfo, d: Design, text: Color, modifier: Modifier, label: Boolean) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        val size = (d.iconSize * 0.5f).dp
        if (a.icon != null) Image(a.icon, a.label, Modifier.size(size).clip(shapeFor(d.iconShape)))
        else Box(Modifier.size(size).clip(shapeFor(d.iconShape)).background(Color(d.accent)))
        if (label) Text(a.label, color = text, fontSize = 7.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center)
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
                OutlinedTextField(q, { q = it }, placeholder = { Text("Search") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                Text("${sel.size} / $max · order = tap order", style = MaterialTheme.typography.bodySmall,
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

@Suppress("unused")
private fun Color.argb() = toArgb()
