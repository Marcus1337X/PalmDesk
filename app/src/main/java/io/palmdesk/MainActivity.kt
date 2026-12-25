@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
package io.palmdesk

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.datastore.preferences.core.Preferences

import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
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
    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            val p by model.prefs.collectAsStateWithLifecycle()
            val protect = p.on(Option.ScreenPrivacy)
            LaunchedEffect(protect) {
                if (protect) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                if (android.os.Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!protect)
            }
            val dark = when(p[Option.Theme]) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
            val online = model.session.phase == Phase.Online
            LaunchedEffect(online,model.session.foreground) {
                if (android.os.Build.VERSION.SDK_INT >= 33 && online && model.session.foreground &&
                    !p.on(Option.NotificationAsked) &&
                    checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    model.set(Option.NotificationAsked,1)
                    notifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }
            }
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
    val dismissOnBlankTap = if (settings) {
        val focus = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current
        Modifier.pointerInput(focus, keyboard) {
            detectTapGestures(onTap = {
                focus.clearFocus()
                keyboard?.hide()
            })
        }
    } else Modifier
    Column(Modifier.fillMaxSize().safeDrawingPadding().then(dismissOnBlankTap),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f).widthIn(max = 580.dp).fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(end = 10.dp),verticalAlignment = Alignment.CenterVertically) {
                Text(if (settings) "设置" else "设备",fontSize = 30.sp,fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f).padding(20.dp,18.dp,20.dp,16.dp))
                if (!settings) IconButton({ sheet = "文件传输" }) { Icon(Glyph.Folder,"文件传输") }
            }
            when {
                settings -> Settings(model,p)
                devices.isEmpty() -> Column(Modifier.fillMaxSize(),Arrangement.Center,Alignment.CenterHorizontally) {
                    Image(painterResource(R.drawable.devices_empty), null,
                        Modifier.size(180.dp,134.dp))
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
                                Column {
                                    Image(painterResource(R.drawable.lake), null,
                                        Modifier.fillMaxWidth().aspectRatio(720f / 368f),
                                        contentScale = ContentScale.Crop)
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
                                            Icon(Glyph.Edit,"快速修改地址",Modifier.size(20.dp))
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
                if (settings) Glyph.Devices else Glyph.DevicesFilled, Glyph.Add)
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
        "文件传输" -> TransferPanel(model,p,null,close)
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
