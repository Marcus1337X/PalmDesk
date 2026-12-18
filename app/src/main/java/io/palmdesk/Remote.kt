@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
package io.palmdesk

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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

import androidx.compose.foundation.gestures.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.viewinterop.AndroidView
import android.view.HapticFeedbackConstants
import kotlinx.coroutines.*
import kotlin.math.*

@Composable
fun Remote(model: DeskModel,p: Preferences) {
    val s = model.session
    val d = s.device ?: return
    var bounds by remember { mutableStateOf(IntSize.Zero) }
    var quit by remember { mutableStateOf(false) }
    var adjust by remember { mutableStateOf(false) }
    var keys by remember { mutableStateOf(false) }
    var zoom by remember { mutableIntStateOf(100) }
    var preview by remember { mutableStateOf<Float?>(null) }
    val width = (preview ?: p[Option.Pad].toFloat()).roundToInt()
    val ctx = LocalContext.current
    val desktop = remember { DesktopView(ctx,s) }
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val online = s.phase == Phase.Online
    val hostView = LocalView.current
    val pulse = { if (p.on(Option.Haptic)) hostView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); Unit }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_PAUSE) {
        quit = false
        adjust = false
    }
    LaunchedEffect(s.inputWarning) {
        if (s.inputWarning) {
            android.widget.Toast.makeText(ctx,"远程主机不支持 Unicode 输入，可通过共享剪贴板粘贴",android.widget.Toast.LENGTH_LONG).show()
            s.inputWarning = false
        }
    }
    LaunchedEffect(bounds,s.phase) {
        if (s.phase == Phase.Ready && !keyboard) s.start(bounds,p)
    }
    LaunchedEffect(keyboard) {
        if (!keyboard && s.phase == Phase.Ready) s.start(bounds,p)
        if (keyboard) { adjust = false; s.release() }
    }
    BackHandler {
        when {
            keyboard -> desktop.keyboard(false)
            adjust -> adjust = false
            online -> quit = true
            else -> s.close()
        }
    }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth().onSizeChanged { bounds = it }) {
            if (online) {
                AndroidView(factory = { desktop },modifier = Modifier.fillMaxSize(),update = {
                    it.refresh(zoom,p.on(Option.Hardware),keyboard)
                })
                if (!keyboard) {
                    if (keys && !adjust) Keys(s,p,pulse,Modifier.align(Alignment.BottomCenter))
                    else Touchpad(s,p,width,pulse)
                    if (adjust) Surface(Modifier.align(Alignment.TopCenter).padding(12.dp),
                        shape = panelShape,border = BorderStroke(1.dp,palette.outlineVariant),shadowElevation = 4.dp) {
                        Row(Modifier.padding(horizontal = 12.dp),verticalAlignment = Alignment.CenterVertically) {
                            Text("$width%")
                            DeskSlider("触控板宽度",width.toFloat(),30f..70f,
                                Modifier.weight(1f).padding(horizontal = 10.dp),
                                change = { preview = it },
                                finish = { model.set(Option.Pad,preview?.roundToInt() ?: width) })
                            IconButton({ model.set(Option.Pad,width); adjust = false; preview = null }) {
                                Icon(Glyph.Check,"完成")
                            }
                        }
                    }
                }
            } else Column(Modifier.align(Alignment.Center).padding(26.dp).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(78.dp).background(palette.primary.copy(.10f),panelShape),
                    contentAlignment = Alignment.Center) {
                    Icon(Glyph.DesktopWindows,null,Modifier.size(44.dp),palette.primary)
                }
                Text(d.title,fontSize = 22.sp,fontWeight = FontWeight.SemiBold)
                if (s.phase == Phase.Failed) {
                    Text(s.error,color = palette.error)
                    Box(Modifier.width(160.dp)) { Primary("重试",s::retry) }
                } else {
                    if (s.phase != Phase.Login) CircularProgressIndicator(Modifier.size(26.dp),strokeWidth = 3.dp)
                    Text(when(s.phase) {
                        Phase.Retry -> if (s.waitingForNetwork) "等待网络恢复" else "正在重新连接"
                        Phase.Login -> "等待登录"
                        Phase.Closing -> "正在断开"
                        else -> "正在连接"
                    })
                }
                TextButton({ s.close() }) { Text("取消") }
            }
        }
        if (online) HorizontalDivider(thickness = Dp.Hairline,color = palette.outlineVariant)
        Row(Modifier.fillMaxWidth().height(44.dp).background(if (online) palette.surface else Color.Transparent)) {
            if (online) {
                Tool(Glyph.ZoomIn,"缩放","$zoom%",hold = { zoom = 100 }) {
                    val levels = listOf(100,115,130,150,175,200)
                    zoom = levels[(levels.indexOf(zoom)+1)%levels.size]
                }
                Tool(if (keys) Glyph.GridView else Glyph.TouchApp,"切换操作面板",
                    hold = { s.release(); keys = false; adjust = true; desktop.keyboard(false) }) {
                    s.release()
                    if (adjust) adjust = false else keys = !keys
                }
                Tool(if (keyboard) Glyph.KeyboardFilled else Glyph.Keyboard,"手机输入法",active = keyboard) { desktop.keyboard(!keyboard) }
            }
        }
    }
    if (quit && online) Confirm("断开与“${d.title}”的连接？","断开",{ quit = false }) { s.close() }
    if (s.phase == Phase.Login) Panel("登录 ${d.title}",s::close) {
        var user by remember { mutableStateOf(d.user) }
        var pass by remember { mutableStateOf("") }
        var invalid by remember { mutableStateOf(false) }
        if (s.error.isNotEmpty()) Text(s.error,color = palette.error)
        Field("用户名",user,if (invalid) "请输入用户名" else null) { user = it; invalid = false }
        Password(pass,false) { pass = it }
        Primary("连接") {
            invalid = user.isBlank()
            if (!invalid) s.credentials(user.trim(),pass)
        }
    }
    s.trust?.let { request ->
        Panel("核验服务器身份",{ s.confirm(false) }) {
            Text(request.description,fontSize = 14.sp)
            Primary("信任并连接") { s.confirm(true) }
            TextButton({ s.confirm(false) },Modifier.fillMaxWidth()) { Text("拒绝") }
        }
    }
}

@Composable
private fun RowScope.Tool(icon: ImageVector,label: String,value: String = "",active: Boolean = false,hold: (() -> Unit)? = null,click: () -> Unit) {
    Row(Modifier.weight(1f).fillMaxHeight().padding(3.dp).clip(corner).combinedClickable(onClick = click,onLongClick = hold),
        verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.Center) {
        Icon(icon,label,Modifier.size(22.dp),if (active) palette.primary else palette.onSurface)
        if (value.isNotEmpty()) Text(value,Modifier.padding(start = 5.dp),fontSize = 13.sp)
    }
}

@Composable
private fun Keys(s: Session,p: Preferences,pulse: () -> Unit,mod: Modifier) {
    val labels = listOf("Esc","Tab","Ctrl","Alt","全选","复制","粘贴","删除")
    val gap = Arrangement.spacedBy(1.5.dp)
    val keyColor = palette.surface.copy(alpha = p[Option.Opacity] / 100f)
    Column(mod.widthIn(max = 520.dp).clip(RoundedCornerShape(topStart = 10.dp,topEnd = 10.dp)),
        verticalArrangement = gap) {
        repeat(2) { row ->
            Row(Modifier.fillMaxWidth().height(52.dp),horizontalArrangement = gap) {
                repeat(4) { col ->
                    val index = row*4+col
                    val held = index == 2 && s.ctrl || index == 3 && s.alt
                    Box(Modifier.fillMaxHeight().weight(1f).clip(RoundedCornerShape(3.dp))
                        .background(if (held) palette.primary else keyColor)
                        .clickable {
                            pulse()
                            when(index) {
                                0 -> s.tap(27)
                                1 -> s.tap(9)
                                2 -> { s.ctrl = !s.ctrl; s.key(0xA2,s.ctrl) }
                                3 -> { s.alt = !s.alt; s.key(0xA4,s.alt) }
                                4 -> s.shortcut(65)
                                5 -> s.shortcut(67)
                                6 -> s.shortcut(86)
                                7 -> s.deleteForward()
                            }
                        },contentAlignment = Alignment.Center) {
                        if (held) Icon(Glyph.LockFilled,"已锁定",Modifier.align(Alignment.TopEnd)
                            .padding(4.dp).size(12.dp),palette.onPrimary)
                        Text(labels[index],color = if (held) palette.onPrimary else palette.onSurface)
                    }
                }
            }
        }
    }
}

@Composable
private fun Touchpad(s: Session,p: Preferences,width: Int,pulse: () -> Unit) {
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val padTrail = remember { TouchTrail(scope) }
    val wheelTrail = remember { TouchTrail(scope) }
    val padInk = palette.primary
    val wheelInk = if (s.drag) palette.onPrimary else padInk
    var fling by remember { mutableStateOf<Job?>(null) }
    DisposableEffect(Unit) { onDispose { fling?.cancel() } }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_PAUSE) { fling?.cancel() }
    BoxWithConstraints(Modifier.fillMaxSize().padding(10.dp),contentAlignment = Alignment.BottomEnd) {
        val size = minOf((maxWidth+20.dp)*(width/100f),maxHeight,maxWidth-48.dp)
        val shape = panelShape
        Row(Modifier.height(size),horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.width(42.dp).fillMaxHeight().clip(shape)
                .background(if (s.drag) palette.primary else palette.surface.copy(.74f))
                .drawBehind { wheelTrail.draw(this,wheelInk) }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val start = awaitFirstDown()
                        start.consume()
                        wheelTrail.add(start.position, start = true)
                        fling?.cancel()
                        var moved = false
                        var velocity = 0f
                        val slop = viewConfiguration.touchSlop
                        val step = 30f*density
                        var carry = 0f
                        fun scroll(delta: Float) {
                            carry += delta
                            while (abs(carry) >= step) {
                                s.wheel(carry > 0)
                                carry -= step*sign(carry)
                            }
                        }
                        while (true) {
                            val e = awaitPointerEvent().changes.firstOrNull { it.id == start.id } ?: break
                            e.consume()
                            wheelTrail.add(e.position)
                            val total = e.position.y-start.position.y
                            val dy = e.position.y-e.previousPosition.y
                            val dt = (e.uptimeMillis-e.previousUptimeMillis).coerceAtLeast(1)
                            if (!moved && abs(total) > slop) {
                                moved = true
                                // A short intentional swipe must produce at least one full notch.
                                s.wheel(total > 0)
                                scroll(total-sign(total)*slop)
                            } else if (moved) scroll(dy)
                            if (moved && dy != 0f) {
                                val weight = 1f - .6f.pow(dt/16f)
                                velocity += (dy/dt-velocity)*weight
                            }
                            if (!e.pressed) {
                                if (!moved) {
                                    if ((e.position-start.position).getDistance() <= slop) {
                                        s.toggleDrag()
                                        pulse()
                                    }
                                } else if (dt < 80) fling = scope.launch {
                                    var previous = e.uptimeMillis
                                    while (abs(velocity) > .06f*density) {
                                        val now = withFrameMillis { it }
                                        if (now <= previous) continue
                                        val decay = .88f.pow((now-previous)/16f)
                                        // Integrate the same decay curve at any refresh rate.
                                        scroll(velocity*16f*(1f-decay)/(1f-.88f))
                                        velocity *= decay
                                        previous = now
                                    }
                                }
                                break
                            }
                        }
                    }
                },contentAlignment = Alignment.Center) {
                Icon(if (s.drag) Glyph.LockFilled else Glyph.SwapVert,
                    if (s.drag) "释放拖拽" else "滚轮与拖拽锁",Modifier.size(20.dp),tint = if (s.drag) palette.onPrimary else palette.onSurface)
            }
            Box(Modifier.size(size).clip(shape).background(palette.surface.copy(.34f))
                .drawBehind { padTrail.draw(this,padInk) }
                .pointerInput(p) {
                    awaitEachGesture {
                        val start = awaitFirstDown()
                        start.consume()
                        padTrail.add(start.position, start = true)
                        fling?.cancel()
                        val gain = p[Option.Speed]/10f
                        val accelerate = p.on(Option.Acceleration)
                        val dragging = s.drag
                        val threshold = if (dragging) 0f else density*2
                        var speed = 0f
                        var direction = Offset.Zero
                        var moved = false
                        var held = false
                        val press = if (dragging) null else scope.launch {
                            delay(viewConfiguration.longPressTimeoutMillis)
                            held = true
                            s.click(true)
                        }
                        try {
                            while (true) {
                                val e = awaitPointerEvent().changes.firstOrNull { it.id == start.id } ?: break
                                e.consume()
                                padTrail.add(e.position)
                                val delta = e.position - if (moved) e.previousPosition else start.position
                                val distance = delta.getDistance()
                                if (!held && distance > (if (moved) 0f else threshold)) {
                                    val previousTime = if (moved) e.previousUptimeMillis else start.uptimeMillis
                                    val dt = (e.uptimeMillis-previousTime).coerceAtLeast(1).toFloat()
                                    // Drop momentum on a correction. Smooth acceleration but brake immediately.
                                    if (accelerate) {
                                        val sample = (distance / density / dt).coerceAtMost(1.8f)
                                        val reversed = direction.x*delta.x + direction.y*delta.y < 0f
                                        speed = when {
                                            reversed -> 0f
                                            !moved || dt >= 80f || sample < speed -> sample
                                            else -> speed + (sample-speed)*dt/(dt+16f)
                                        }
                                        direction = delta
                                    }
                                    if (!moved) press?.cancel()
                                    moved = true
                                    val accel = if (accelerate) .26f+speed*1.8f else 1f
                                    s.move(s.cursor+delta*(gain*accel))
                                }
                                if (!e.pressed) {
                                    if (!dragging && !held && !moved) s.click()
                                    break
                                }
                            }
                        } finally { press?.cancel() }
                    }
                })
        }
    }
}
