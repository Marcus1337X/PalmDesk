@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
package io.palmdesk

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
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
            DeskTheme(dark) {
                Box(Modifier.fillMaxSize().background(if (online) Color.Black else palette.background)) {
                    if (model.session.device == null) Home(model,p)
                    else Box(Modifier.fillMaxSize().safeDrawingPadding()) { Remote(model,p) }
                }
            }
        }
    }
    override fun onResume() { super.onResume(); model.session.foreground(true) }
    override fun onPause() { model.session.foreground(false); super.onPause() }
}

@Composable
fun Confirm(title: String, label: String, close: () -> Unit, run: () -> Unit) {
    AlertDialog(onDismissRequest = close, shape = MaterialTheme.shapes.large, containerColor = palette.surface, title = { Text(title,fontSize = 19.sp) },
        confirmButton = { Button(onClick = run,shape = corner) { Text(label) } },
        dismissButton = { OutlinedButton(onClick = close,shape = corner,border = BorderStroke(1.dp,palette.outlineVariant)) { Text("取消") } })
}

@Composable
private fun Home(model: DeskModel, p: Preferences) {
    var settings by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(Device()) }
    val devices by model.devices.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val close = { sheet = "" }
    val add = { selected = Device(); sheet = "添加设备" }
    BackHandler(settings) { settings = false }
    Column(Modifier.fillMaxSize().background(Brush.linearGradient(
        listOf(palette.primary.copy(.07f),Color.Transparent,palette.primary.copy(.035f)))).safeDrawingPadding(),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f).widthIn(max = 580.dp).fillMaxWidth()) {
            Text(if (settings) "设置" else "设备", fontSize = 30.sp,fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(20.dp,18.dp,20.dp,16.dp))
            when {
                settings -> Settings(model,p)
                devices.isEmpty() -> Column(Modifier.fillMaxSize(),Arrangement.Center,Alignment.CenterHorizontally) {
                    Box(Modifier.size(132.dp,90.dp).shadow(3.dp,panelShape).clip(panelShape)) {
                        Bloom()
                        Icon(Glyph.DesktopWindows,null,Modifier.size(54.dp).align(Alignment.Center),Color.White)
                    }
                    Spacer(Modifier.height(24.dp))
                    Box(Modifier.width(168.dp)) { Primary("添加设备",add) }
                }
                else -> LazyColumn(contentPadding = PaddingValues(16.dp,4.dp,16.dp,20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    items(devices,key = { it.id }) { d ->
                        Surface(shape = panelShape, shadowElevation = 2.dp,
                            border = BorderStroke(1.dp,palette.onSurface.copy(.08f)),
                            modifier = Modifier.fillMaxWidth()) {
                            Box(Modifier.clip(panelShape).combinedClickable(
                                onLongClick = { selected = d; sheet = "操作" },
                                onClick = { model.login(d) })) {
                                Bloom()
                                Column {
                                    Spacer(Modifier.fillMaxWidth().aspectRatio(1.96f))
                                    HorizontalDivider(color = Color.White.copy(.36f))
                                    Row(Modifier.fillMaxWidth().background(palette.surface.copy(.91f))
                                        .padding(start = 16.dp,end = 8.dp,top = 12.dp,bottom = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(d.title,fontWeight = FontWeight.SemiBold,fontSize = 18.sp,
                                                maxLines = 1,overflow = TextOverflow.Ellipsis)
                                            if (d.name.isNotEmpty()) Detail(d.host)
                                            Detail(d.user.ifEmpty { "连接时询问" })
                                        }
                                        IconButton({ selected = d; sheet = "修改地址" }) {
                                            Box(Modifier.size(34.dp).background(palette.surface.copy(.75f),corner)
                                                .border(1.dp,palette.onSurface.copy(.09f),corner),contentAlignment = Alignment.Center) {
                                                Icon(Glyph.Edit,"快速修改地址",Modifier.size(19.dp))
                                            }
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
        Row(Modifier.fillMaxWidth().background(palette.surface.copy(.84f)).height(60.dp)) {
            val icons = listOf(if (settings) Glyph.SettingsFilled else Glyph.Settings,
                if (settings) Glyph.DesktopWindows else Glyph.DesktopFilled, Glyph.Add)
            icons.forEachIndexed { i, icon ->
                val active = i == if (settings) 0 else 1
                val mark by animateDpAsState(if (active) 20.dp else 0.dp,tween(160),label = "page")
                Box(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 4.dp,vertical = 4.dp)
                    .clip(MaterialTheme.shapes.small).semantics { if (i != 2) this.selected = active }
                    .clickable { if (i == 2) add() else settings = i == 0 }, contentAlignment = Alignment.Center) {
                    Icon(icon,listOf("设置","设备","添加设备")[i],Modifier.size(24.dp),
                        if (active) palette.primary else palette.onSurface)
                    Box(Modifier.align(Alignment.BottomCenter).width(mark).height(3.dp).background(palette.primary,corner))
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
                Row(Modifier.fillMaxWidth().clip(corner).clickable {
                    if (i == 1) {
                        ctx.getSystemService(android.content.ClipboardManager::class.java)
                            .setPrimaryClip(android.content.ClipData.newPlainText("IP",selected.host))
                        close()
                    } else sheet = label
                }.height(52.dp).padding(horizontal = 8.dp),verticalAlignment = Alignment.CenterVertically) {
                    val tint = if (i == 2) palette.error else palette.onSurface
                    Icon(listOf(Glyph.Edit,Glyph.ContentCopy,Glyph.Delete)[i],null,Modifier.size(20.dp),tint)
                    Text(label,Modifier.padding(start = 14.dp),color = tint)
                }
            }
        }
        else -> Editor(model,selected,sheet) { if (sheet == "添加设备" && it) settings = false; close() }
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
