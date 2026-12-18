@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
package io.palmdesk

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.datastore.preferences.core.Preferences

import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.lazy.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {
    private val model by viewModels<DeskModel>()
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            val p by model.prefs.collectAsStateWithLifecycle()
            val dark = when(p[Option.Theme]) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
            val online = model.session.phase == Phase.Online
            LaunchedEffect(p[Option.Rotation]) {
                requestedOrientation = listOf(1,0,4)[p[Option.Rotation]]
            }
            LaunchedEffect(online,p[Option.Awake]) { window.decorView.keepScreenOn = online && p.on(Option.Awake) }
            LaunchedEffect(dark,online) {
                val bars = androidx.core.view.WindowCompat.getInsetsController(window,window.decorView)
                bars.isAppearanceLightStatusBars = !dark && !online
                bars.isAppearanceLightNavigationBars = !dark
            }
            LaunchedEffect(Unit) {
                model.errors.collect { Toast.makeText(this@MainActivity,it,Toast.LENGTH_LONG).show() }
            }
            val colors = if (dark) darkColorScheme(
                primary = Color(0xff65bfff), onPrimary = Color(0xff002842),
                background = Color(0xff1b2027), surface = Color(0xff272c33),
                surfaceContainerLow = Color(0xff242a31), surfaceVariant = Color(0xff353c46),
                onSurfaceVariant = Color(0xffbac5d1), outlineVariant = Color(0xff41464c)
            ) else lightColorScheme(
                primary = Color(0xff0067b8), onPrimary = Color.White,
                background = Color(0xfff1f5fa), surface = Color(0xfffdfdfe),
                surfaceContainerLow = Color(0xfff6f9fe), surfaceVariant = Color(0xffe4ecf5),
                onSurfaceVariant = Color(0xff525e6b), outlineVariant = Color(0xffdde2e9)
            )
            MaterialTheme(colorScheme = colors, shapes = Shapes(
                small = RoundedCornerShape(5.dp), medium = RoundedCornerShape(9.dp),
                large = RoundedCornerShape(13.dp), extraLarge = RoundedCornerShape(18.dp))) {
                Box(Modifier.fillMaxSize().background(if (online) Color.Black else colors.background)
                    .safeDrawingPadding()) {
                    if (model.session.device == null) Home(model,p)
                    else Remote(model,p)
                }
            }
        }
    }
    override fun onResume() { super.onResume(); model.session.foreground(true) }
    override fun onPause() { model.session.foreground(false); super.onPause() }
}

val palette @Composable get() = MaterialTheme.colorScheme
val corner = RoundedCornerShape(8.dp)

@Composable
fun Primary(label: String, run: () -> Unit) {
    Button(onClick = run, shape = corner, modifier = Modifier.fillMaxWidth().height(48.dp)) {
        Text(label,fontSize = 16.sp)
    }
}

@Composable
fun Confirm(title: String, label: String, close: () -> Unit, run: () -> Unit) {
    AlertDialog(onDismissRequest = close, title = { Text(title,fontSize = 19.sp) },
        confirmButton = { Button(onClick = run,shape = corner) { Text(label) } },
        dismissButton = { TextButton(onClick = close) { Text("取消") } })
}

@Composable
private fun Home(model: DeskModel, p: Preferences) {
    var settings by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(Device()) }
    val devices by model.devices.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val close = { sheet = "" }
    val add = { selected = Device(); sheet = "添加电脑" }
    BackHandler(settings) { settings = false }
    Column(Modifier.fillMaxSize().background(Brush.linearGradient(
        listOf(palette.primary.copy(.07f),Color.Transparent,palette.primary.copy(.035f)))),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f).widthIn(max = 580.dp).fillMaxWidth()) {
            Text(if (settings) "设置" else "设备", fontSize = 30.sp,fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(22.dp,20.dp,20.dp,16.dp))
            when {
                settings -> Settings(model,p)
                devices.isEmpty() -> Column(Modifier.fillMaxSize(),Arrangement.Center,Alignment.CenterHorizontally) {
                    Box(Modifier.size(132.dp,90.dp).clip(RoundedCornerShape(16.dp))) {
                        Bloom()
                        Icon(Icons.Outlined.DesktopWindows,null,Modifier.size(54.dp).align(Alignment.Center),Color.White)
                    }
                    Spacer(Modifier.height(24.dp))
                    Box(Modifier.width(168.dp)) { Primary("添加电脑",add) }
                }
                else -> LazyColumn(contentPadding = PaddingValues(18.dp,4.dp,18.dp,18.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    items(devices,key = { it.id }) { d ->
                        Surface(shape = RoundedCornerShape(14.dp),shadowElevation = 3.dp,
                            modifier = Modifier.fillMaxWidth().combinedClickable(
                                onLongClick = { selected = d; sheet = "操作" },
                                onClick = { model.login(d) })) {
                            Box {
                                Bloom()
                                Column {
                                    Spacer(Modifier.fillMaxWidth().aspectRatio(1.96f))
                                    Row(Modifier.fillMaxWidth().background(palette.surface.copy(.89f))
                                        .padding(start = 18.dp,end = 6.dp,top = 10.dp,bottom = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(d.title,fontWeight = FontWeight.SemiBold,fontSize = 18.sp,
                                                maxLines = 1,overflow = TextOverflow.Ellipsis)
                                            if (d.name.isNotEmpty()) Detail(d.host)
                                            Detail(d.user.ifEmpty { "连接时询问" })
                                        }
                                        IconButton({ selected = d; sheet = "修改地址" }) {
                                            Icon(Icons.Outlined.Edit,"快速修改地址",Modifier.size(21.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = palette.outlineVariant)
        Row(Modifier.background(palette.surface).height(62.dp)) {
            listOf(Icons.Outlined.Settings,Icons.Outlined.DesktopWindows,Icons.Outlined.Add).forEachIndexed { i, icon ->
                val active = i == if (settings) 0 else 1
                Box(Modifier.weight(1f).fillMaxHeight().clickable {
                    if (i == 2) add() else settings = i == 0
                },contentAlignment = Alignment.Center) {
                    if (active) Box(Modifier.align(Alignment.TopCenter).size(26.dp,3.dp).background(palette.primary,corner))
                    Icon(icon,listOf("设置","设备","添加")[i],Modifier.size(25.dp),
                        if (active) palette.primary else palette.onSurface)
                }
            }
        }
    }
    when (sheet) {
        "" -> Unit
        "删除" -> Confirm("删除“${selected.title}”及其凭据？","删除",close) {
            model.delete(selected); close()
        }
        "操作" -> Panel(selected.title,close) {
            listOf("编辑设备","复制 IP","删除").forEachIndexed { i,label ->
                Row(Modifier.fillMaxWidth().clickable {
                    if (i == 1) {
                        ctx.getSystemService(android.content.ClipboardManager::class.java)
                            .setPrimaryClip(android.content.ClipData.newPlainText("IP",selected.host))
                        close()
                    } else sheet = label
                }.height(54.dp),verticalAlignment = Alignment.CenterVertically) {
                    Icon(listOf(Icons.Outlined.Edit,Icons.Outlined.ContentCopy,Icons.Outlined.Delete)[i],null)
                    Text(label,Modifier.padding(start = 16.dp))
                }
            }
        }
        else -> Editor(model,selected,sheet) { if (sheet == "添加电脑" && it) settings = false; close() }
    }
}

@Composable
fun Detail(text: String) {
    Text(text,color = palette.onSurfaceVariant,fontSize = 13.sp,maxLines = 1,overflow = TextOverflow.Ellipsis)
}

@Composable
private fun BoxScope.Bloom() {
    Canvas(Modifier.matchParentSize()) {
        val w = size.width
        val h = size.height
        drawRect(Brush.linearGradient(listOf(Color(0xffb9eaff),Color(0xff489aff),Color(0xff002baf))))
        repeat(8) { i ->
            val t = i / 8f
            val ribbon = Path().apply {
                moveTo(-w*.12f,h*(.64f+t*.38f))
                cubicTo(w*(.23f+t*.38f),h*(.02f+t),w*(.24f+t*.23f),h*(-.38f+t),w*1.1f,h*(-.1f+t*.72f))
                lineTo(w*1.1f,h*1.3f)
                lineTo(-w*.12f,h*1.3f)
                close()
            }
            drawPath(ribbon,Brush.linearGradient(listOf(Color(0xff001993),Color(0xff0879ff),
                Color(0xff7becff),Color(0xff148aff),Color(0xff0334c7),Color(0xff000f66)),
                Offset(w*.1f,h*(.28f+t*.6f)),Offset(w*.95f,h*(.9f-t*.55f))))
            drawPath(ribbon,Color.White.copy(.32f),style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
        }
    }
}
