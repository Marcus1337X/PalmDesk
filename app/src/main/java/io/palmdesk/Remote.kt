@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
package io.palmdesk

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipRect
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
    val preview = remember(adjust) { mutableStateMapOf<Option,Float>() }
    fun dimension(option: Option) = preview[option]?.roundToInt() ?: p[option]
    val ctx = LocalContext.current
    val desktop = remember { DesktopView(ctx,s) }
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val online = s.phase == Phase.Online
    val keyPanel = online && keys && !adjust && !keyboard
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
    LaunchedEffect(bounds,s.phase,keyboard,s.foreground) {
        if (s.foreground && s.phase == Phase.Ready && !keyboard) s.start(bounds,p)
    }
    LaunchedEffect(keyboard) {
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
                    if (keyPanel) Keys(s,pulse,Modifier.align(Alignment.BottomCenter))
                    else if (s.foreground) Touchpad(s,p,dimension(Option.Pad),dimension(Option.WheelWidth).dp,
                        dimension(Option.WheelGap).dp,pulse)
                    if (adjust) Surface(Modifier.align(Alignment.TopStart).padding(10.dp).widthIn(max = 380.dp),
                        shape = panelShape,border = BorderStroke(1.dp,palette.outlineVariant),shadowElevation = 4.dp) {
                        Row(Modifier.padding(start = 12.dp),verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                                for (item in PadDimension.entries) {
                                    val option = item.option
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.width(86.dp)) {
                                            Text(item.label,fontSize = 13.sp)
                                            Text("${dimension(option)}${item.unit}",fontSize = 12.sp,color = palette.primary)
                                        }
                                        DeskSlider(item.label,preview[option] ?: p[option].toFloat(),item.bounds,
                                            Modifier.weight(1f),change = { preview[option] = it.roundToInt().toFloat() },
                                            finish = { model.set(option,dimension(option)) })
                                    }
                                }
                            }
                            IconButton({ adjust = false }) { Icon(Glyph.Check,"完成") }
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
        if (online) HorizontalDivider(thickness = Dp.Hairline,
            color = if (keyPanel) Color(0xff555b65) else palette.outlineVariant)
        val barColor = when {
            keyPanel -> keyDeck
            online -> palette.surface
            else -> Color.Transparent
        }
        Row(Modifier.fillMaxWidth().height(44.dp).background(barColor)) {
            if (online) CompositionLocalProvider(LocalContentColor provides
                if (keyPanel) Color.White else palette.onSurface) {
                Tool(Glyph.ZoomIn,"缩放","$zoom%",hold = { zoom = 100 }) {
                    val levels = listOf(100,115,130,150,175,200)
                    zoom = levels[(levels.indexOf(zoom)+1)%levels.size]
                }
                Tool(if (keys) Glyph.GridView else Glyph.TouchApp,"切换操作面板",selected = keyPanel,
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
private fun RowScope.Tool(icon: ImageVector,label: String,value: String = "",active: Boolean = false,
                         selected: Boolean = false,hold: (() -> Unit)? = null,click: () -> Unit) {
    Box(Modifier.weight(1f).fillMaxHeight().clip(corner).combinedClickable(onClick = click,onLongClick = hold),
        contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon,label,Modifier.size(22.dp),if (active) palette.primary else LocalContentColor.current)
            if (value.isNotEmpty()) Text(value,Modifier.padding(start = 5.dp),fontSize = 13.sp)
        }
        if (selected) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp)
            .size(24.dp,2.dp).background(Color(0xff60cdff),corner))
    }
}

private val keyDeck = Color(0xff1e222a)
private val keyFace = Color(0xff393e47)
private val keyLocked = Color(0xff0067b8)

@Composable
private fun Keys(s: Session,pulse: () -> Unit,mod: Modifier) {
    val labels = listOf("Esc","Tab","Ctrl","Alt","全选","复制","粘贴","删除")
    // The inset belongs to each hit target so the seams never pass taps to the desktop.
    Column(mod.fillMaxWidth().background(keyDeck)
        .pointerInput(Unit) { detectTapGestures(onTap = {}) }
        .padding(horizontal = 4.dp,vertical = 5.dp)) {
        repeat(2) { row ->
            Row(Modifier.fillMaxWidth()) {
                repeat(4) { col ->
                    val index = row*4+col
                    val held = index == 2 && s.ctrl || index == 3 && s.alt
                    val icon = when (index) {
                        4 -> Glyph.SelectAll
                        5 -> Glyph.ContentCopy
                        6 -> Glyph.Paste
                        7 -> Glyph.Delete
                        else -> null
                    }
                    Keycap(labels[index],icon,held,Modifier.weight(1f)) {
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
                    }
                }
            }
        }
    }
}

@Composable
private fun Keycap(label: String,icon: ImageVector?,held: Boolean,mod: Modifier,click: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val depth = remember { Animatable(0f) }
    LaunchedEffect(source) {
        source.interactions.collectLatest {
            when (it) {
                is PressInteraction.Press -> depth.snapTo(1f)
                is PressInteraction.Release, is PressInteraction.Cancel -> depth.animateTo(0f,tween(110))
            }
        }
    }
    val face = if (held) keyLocked else keyFace
    Box(mod.height(52.dp)
        .clickable(interactionSource = source,indication = null,role = Role.Button,onClick = click)
        .padding(1.5.dp)
        .graphicsLayer { translationY = depth.value * 1.dp.toPx() }
        .clip(corner)
        .drawBehind { drawRect(lerp(face,Color.White,depth.value*.18f)) },
        contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            if (icon != null) Icon(icon,null,Modifier.size(18.dp),Color.White)
            Text(label,color = Color.White,fontSize = 15.sp,fontWeight = FontWeight.Medium,maxLines = 1)
        }
        if (held) Icon(Glyph.LockFilled,"已锁定",Modifier.align(Alignment.TopEnd)
            .padding(4.dp).size(12.dp),Color.White)
    }
}

private const val HOLD_HINT_DELAY = 120L

private enum class PadHint(val label: String) {
    Hold("长按"), Move("移动"), Left("左键"), Right("右键"),
    Drag("拖拽"), Release("释放"), Middle("中键")
}

@Composable
private fun PadStatus(hint: PadHint?,trail: MiniTrail) {
    var last by remember { mutableStateOf(PadHint.Move) }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(hint) {
        if (hint == PadHint.Hold) delay(HOLD_HINT_DELAY)
        if (hint != null) last = hint
        visible = hint != null
    }
    AnimatedVisibility(visible = visible,enter = fadeIn(tween(90)),exit = fadeOut(tween(150))) {
        val shown = last
        Box(Modifier.padding(6.dp).size(42.dp,30.dp).background(Color(0xb3222831),panelShape)
            .semantics { contentDescription = shown.label },contentAlignment = Alignment.Center) {
            if (shown == PadHint.Hold) {
                val progress = remember { Animatable(HOLD_HINT_DELAY.toFloat()/DRAG_DELAY) }
                LaunchedEffect(Unit) { progress.animateTo(1f,tween((DRAG_DELAY-HOLD_HINT_DELAY).toInt(),easing = LinearEasing)) }
                CircularProgressIndicator(progress = { progress.value },modifier = Modifier.size(16.dp),
                    color = Color(0xff60cdff),trackColor = Color.White.copy(.36f),strokeWidth = 2.dp)
            } else if (shown == PadHint.Move || shown == PadHint.Drag) {
                Canvas(Modifier.size(36.dp,24.dp).clipToBounds()) {
                    trail.draw(this,shown == PadHint.Drag)
                }
                if (shown == PadHint.Drag) {
                    Icon(Glyph.LockFilled,null,Modifier.size(16.dp),Color(0xff60cdff))
                }
            } else if (shown != PadHint.Release) {
                Canvas(Modifier.size(16.dp,21.dp)) {
                    val r = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx())
                    val line = 1.2.dp.toPx()
                    val left = shown == PadHint.Left
                    val x = if (left) 0f else center.x
                    if (shown != PadHint.Middle) clipRect(
                        left = x, right = x + center.x, bottom = size.height*.46f
                    ) { drawRoundRect(Color(0xff60cdff),cornerRadius = r) }
                    drawRoundRect(Color.White,cornerRadius = r,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(line))
                    val y = size.height*.46f
                    drawLine(Color.White,Offset(0f,y),Offset(size.width,y),line)
                    drawLine(Color.White,Offset(center.x,0f),Offset(center.x,y),line)
                    if (shown == PadHint.Middle) drawCircle(Color(0xff60cdff),3.dp.toPx(),Offset(center.x,y/2))
                }
            } else {
                Icon(Glyph.Check,null,Modifier.size(16.dp),Color.White)
            }
        }
    }
}

private class PadKey(private val scope: CoroutineScope) {
    val depth = Animatable(0f)
    private var animation: Job? = null

    fun press(hold: Boolean = false) {
        animation?.cancel()
        animation = scope.launch {
            depth.animateTo(1f,tween(32))
            if (!hold) {
                delay(32)
                depth.animateTo(0f,tween(90))
            }
        }
    }

    fun release() {
        animation?.cancel()
        animation = scope.launch { depth.animateTo(0f,tween(105)) }
    }
}

private fun Modifier.keyTravel(key: PadKey) = graphicsLayer {
    translationY = 1.4.dp.toPx()*key.depth.value
}.drawBehind {
    drawRect(Color(0xffe4f6ff).copy(alpha = .6f*key.depth.value))
}

private fun Modifier.padRim(radius: Dp): Modifier {
    val shape = RoundedCornerShape(radius)
    val rim = Brush.linearGradient(listOf(Color(0xedffffff),Color(0x73ffffff),Color(0x54ffffff),Color(0xbdffffff)))
    return border(.6.dp,Color(0x430d3054),shape).border(1.6.dp,rim,shape).clip(shape)
}

private fun Modifier.padDivider(at: Dp? = null) = drawWithContent {
    drawContent()
    val x = at?.toPx() ?: center.x
    val top = Offset(x,0f)
    val bottom = Offset(x,size.height)
    drawLine(Color(0x5512375f),top,bottom,2.5.dp.toPx())
    drawLine(Color(0xc9ffffff),top,bottom,1.5.dp.toPx())
}

@Composable
private fun RowScope.PadHalf(key: PadKey) {
    val dots = palette.onSurface.copy(.28f)
    Spacer(Modifier.weight(1f).fillMaxHeight().keyTravel(key).drawWithCache {
        val step = 15.dp.toPx()
        val cols = (size.width/step).toInt()
        val rows = (size.height/step).toInt()
        val inset = Offset((size.width-(cols-1)*step)/2f,(size.height-(rows-1)*step)/2f)
        val points = List(cols*rows) { i -> inset+Offset((i%cols)*step,(i/cols)*step) }
        onDrawBehind { drawPoints(points,PointMode.Points,dots,1.6.dp.toPx(),StrokeCap.Round) }
    })
}

@Composable
private fun WheelFace(key: PadKey,flash: () -> Float) {
    val ink = if (palette.onSurface.luminance() < .5f) Color(0xff294668) else Color.White
    Canvas(Modifier.fillMaxSize().keyTravel(key).semantics { contentDescription = "滚轮，轻点中键" }) {
        val unit = 1.dp.toPx()
        val pulse = flash()
        fun arrow(dir: Int) {
            val light = (dir*pulse).coerceIn(0f,1f)
            val color = lerp(ink,Color(0xff0067d5),light)
            val y = center.y+dir*(center.y-24*unit+2*unit*light)
            val tip = Offset(center.x,y+dir*3*unit)
            for (side in listOf(-1,1)) {
                drawLine(color,Offset(center.x+side*6*unit,y-dir*3*unit),tip,(1.8f+1.2f*light)*unit,StrokeCap.Round)
            }
        }
        arrow(-1)
        arrow(1)
        for (i in -2..2) {
            val mid = center+Offset(0f,i*6*unit)
            val half = Offset(7*unit,0f)
            drawLine(ink.copy(.64f),mid-half,mid+half,1.5f*unit,StrokeCap.Round)
        }
    }
}

@Composable
private fun Touchpad(s: Session,p: Preferences,width: Int,wheelWidth: Dp,gap: Dp,pulse: () -> Unit) {
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val trail = remember { MiniTrail() }
    val left = remember { PadKey(scope) }
    val right = remember { PadKey(scope) }
    val wheel = remember { PadKey(scope) }
    var activeKey by remember { mutableStateOf(left) }
    val flash = remember { Animatable(0f) }
    var hint by remember { mutableStateOf<PadHint?>(null) }
    var hide by remember { mutableStateOf<Job?>(null) }
    var fling by remember { mutableStateOf<Job?>(null) }
    val feedback by rememberUpdatedState(pulse)
    fun hideSoon() {
        hide?.cancel()
        hide = scope.launch { delay(400); hint = null }
    }
    val gesture = remember(s) {
        PadGesture(scope) { action ->
            if (!s.foreground && action != PadAction.Release) return@PadGesture
            when (action) {
                PadAction.Left -> { s.click(); left.press(); hint = PadHint.Left }
                PadAction.Right -> { s.click(Session.MouseButton.Right); hint = PadHint.Right }
                PadAction.Drag -> { s.setDragging(true); activeKey.press(hold = true); hint = PadHint.Drag; feedback() }
                PadAction.Lock -> { s.setDragging(true); left.press(hold = true); hint = PadHint.Drag; feedback() }
                PadAction.Release -> { s.setDragging(false); left.release(); right.release(); hint = PadHint.Release }
            }
            if (action != PadAction.Drag && action != PadAction.Lock) hideSoon()
        }
    }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_PAUSE) {
        gesture.cancel()
        fling?.cancel()
        hide?.cancel()
        hint = null
    }
    DisposableEffect(gesture) { onDispose { gesture.cancel(); fling?.cancel(); hide?.cancel() } }
    BoxWithConstraints(Modifier.fillMaxSize().padding(10.dp),contentAlignment = Alignment.BottomEnd) {
        val available = (maxWidth-wheelWidth-gap).coerceAtLeast(0.dp)
        val side = minOf((maxWidth+20.dp)*(width/100f),maxHeight,available)
        val radius = (side*.095f).coerceIn(16.dp,25.dp)
        val joined = gap == 0.dp
        val frame = if (joined) Modifier.padRim(radius).padDivider(wheelWidth) else Modifier
        val wheelFrame = if (joined) Modifier else Modifier.padRim(minOf(radius,wheelWidth*.45f))
        val padFrame = if (joined) Modifier else Modifier.padRim(radius)
        Row(frame,horizontalArrangement = Arrangement.spacedBy(gap),verticalAlignment = Alignment.Bottom) {
            Box(Modifier.size(wheelWidth,side).then(wheelFrame).clipToBounds()
                .background(palette.surface.copy(.74f))
                .pointerInput(s) {
                    awaitEachGesture {
                        val start = awaitFirstDown()
                        start.consume()
                        gesture.flushRight()
                        var canClick = !gesture.locked && fling?.isActive != true
                        fling?.cancel()
                        hide?.cancel()
                        if (!gesture.locked) hint = null
                        var moved = false
                        var velocity = 0f
                        val slop = viewConfiguration.touchSlop
                        val step = 30f*density
                        var carry = 0f
                        fun notch(up: Boolean) {
                            s.wheel(up)
                            scope.launch {
                                flash.snapTo(if (up) -1f else 1f)
                                flash.animateTo(0f,tween(100,delayMillis = 45))
                            }
                        }
                        fun scroll(delta: Float) {
                            carry += delta
                            while (abs(carry) >= step) {
                                notch(up = carry < 0)
                                carry -= step*sign(carry)
                            }
                        }
                        while (true) {
                            val e = awaitPointerEvent().changes.firstOrNull { it.id == start.id } ?: break
                            if (e.isConsumed || !s.foreground) break
                            e.consume()
                            if ((e.position-start.position).getDistance() > slop) canClick = false
                            val total = e.position.y-start.position.y
                            val dy = e.position.y-e.previousPosition.y
                            val dt = (e.uptimeMillis-e.previousUptimeMillis).coerceAtLeast(1)
                            if (!moved && abs(total) > slop) {
                                moved = true
                                // A short intentional swipe must produce at least one full notch.
                                notch(up = total < 0)
                                scroll(total-sign(total)*slop)
                            } else if (moved) scroll(dy)
                            if (moved && dy != 0f) {
                                val weight = 1f - .6f.pow(dt/16f)
                                velocity += (dy/dt-velocity)*weight
                            }
                            if (!e.pressed) {
                                if (canClick && !moved && !gesture.locked) {
                                    s.click(Session.MouseButton.Middle)
                                    wheel.press()
                                    hint = PadHint.Middle
                                    hideSoon()
                                }
                                if (moved && dt < 80) fling = scope.launch {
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
                WheelFace(wheel) { flash.value }
            }
            Box(Modifier.size(side).then(padFrame).clipToBounds().background(palette.surface.copy(.39f))
                .padDivider()
                .pointerInput(s,p) {
                    awaitEachGesture {
                        val start = awaitFirstDown()
                        start.consume()
                        fling?.cancel()
                        trail.reset(start.position,start.uptimeMillis)
                        gesture.down(start.position.x,size.width)
                        hide?.cancel()
                        hint = if (gesture.locked) PadHint.Drag else PadHint.Hold
                        activeKey = if (start.position.x < size.width/2f) left else right
                        val gain = p[Option.Speed]/10f
                        val accelerate = p.on(Option.Acceleration)
                        var speed = 0f
                        var direction = Offset.Zero
                        var moved = false
                        var finished = false
                        try {
                            while (true) {
                                val e = awaitPointerEvent().changes.firstOrNull { it.id == start.id } ?: break
                                if (e.isConsumed) break
                                e.consume()
                                // Never replay pre-drag jitter as the first movement of the held button.
                                val relative = moved || gesture.dragging
                                val delta = e.position - if (relative) e.previousPosition else start.position
                                val distance = delta.getDistance()
                                if (gesture.move(distance/density)) {
                                    if (!moved) {
                                        if (gesture.dragging) trail.reset(e.previousPosition,e.previousUptimeMillis)
                                        hide?.cancel()
                                        if (!gesture.dragging && !gesture.locked) hint = PadHint.Move
                                    }
                                    trail.add(e.position,e.uptimeMillis)
                                    val previousTime = if (relative) e.previousUptimeMillis else start.uptimeMillis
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
                                    moved = true
                                    val accel = if (accelerate) .26f+speed*1.8f else 1f
                                    s.move(s.cursor+delta*(gain*accel))
                                }
                                if (!e.pressed) {
                                    if (!gesture.locked) {
                                        if (moved) hideSoon() else hint = null
                                        if (!moved && !gesture.dragging && activeKey === right) right.press()
                                    }
                                    gesture.up()
                                    finished = true
                                    break
                                }
                            }
                        } finally {
                            if (!finished) {
                                gesture.cancel()
                                hint = null
                            }
                        }
                    }
                }) {
                Row(Modifier.matchParentSize()) {
                    PadHalf(left)
                    PadHalf(right)
                }
                PadStatus(hint,trail)
            }
        }
    }
}
