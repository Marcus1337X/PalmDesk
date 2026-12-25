package io.palmdesk

import android.app.Application
import android.content.*
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import androidx.datastore.preferences.core.Preferences
import com.freerdp.freerdpcore.services.LibFreeRDP as Rdp
import kotlinx.coroutines.*
import java.util.concurrent.CompletableFuture

enum class Phase { Loading, Login, Ready, Connecting, Online, Retry, Failed, Closing }
data class Trust(val description: String, val answer: CompletableFuture<Int> = CompletableFuture())
data class Pointer(val bitmap: Bitmap, val x: Int, val y: Int)

class Session(private val app: Application) {
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    var device by mutableStateOf<Device?>(null)
    var phase by mutableStateOf(Phase.Loading)
    var error by mutableStateOf("")
    var inputWarning by mutableStateOf(false)
    var trust by mutableStateOf<Trust?>(null)
    @Volatile var desktop: DesktopView? = null
    @Volatile var frame: Bitmap? = null
        private set
    @Volatile var cursor = Offset.Zero
        private set
    @Volatile var shape: Pointer? = null
        private set
    @Volatile var hidden = false
        private set
    private var drag = false
    private val pointerPacer = PointerPacer(scope,SystemClock::uptimeMillis) { mouse(0x800) }

    internal fun networkQuality(i: Long, baseMs: Int, averageMs: Int, kbps: Int) {
        main.post {
            if (i == handle && phase != Phase.Closing) pointerPacer.sample(baseMs,averageMs,kbps)
        }
    }

    internal var heldKeys by mutableStateOf(emptySet<DeskKey>())
        private set
    @Volatile var handle = 0L
    @Volatile var authFailed = false
    private var username = ""
    private var password = ""
    var foreground by mutableStateOf(false)
        private set
    val running get() = phase == Phase.Connecting || phase == Phase.Online || phase == Phase.Retry
    private val service = Intent(app,SessionService::class.java)
    private val connectivity = app.getSystemService(ConnectivityManager::class.java)
    private var defaultNetwork by mutableStateOf<Network?>(null)
    val waitingForNetwork get() = phase == Phase.Retry && defaultNetwork == null
    private val networks = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            defaultNetwork = network
            updateReconnectGate()
        }

        override fun onLost(network: Network) {
            if (network != defaultNetwork) return
            defaultNetwork = null
            pointerPacer.reset()
            updateReconnectGate()
        }
    }
    private var sharing = false
    private val clipboard by lazy { app.getSystemService(ClipboardManager::class.java) }
    private val deadline = Runnable {
        if (phase == Phase.Connecting && trust == null) {
            error = "连接超时"
            Rdp.freerdp_disconnect(handle)
        }
    }
    private var lastClip: String? = null
    private val listener = ClipboardManager.OnPrimaryClipChangedListener { sendClipboard() }

    fun prepare(d: Device, pass: String?) {
        error = ""
        username = d.user
        password = pass.orEmpty()
        phase = if (username.isBlank() || pass == null) Phase.Login else Phase.Ready
    }

    fun credentials(user: String, pass: String) {
        username = user
        password = pass.ifEmpty { password }
        error = ""
        phase = Phase.Ready
    }

    fun start(size: IntSize, p: Preferences) {
        val d = device ?: return
        if (!foreground || phase != Phase.Ready || size.width == 0 || size.height == 0) return
        phase = Phase.Connecting
        app.startSessionService { app.startForegroundService(service) }
        authFailed = false
        error = ""
        val custom = p.on(Option.Custom)
        val w = if (custom) p[Option.Width] else size.width.coerceIn(200,8192)
        val h = if (custom) p[Option.Height] else size.height.coerceIn(200,8192)
        val host = if (':' in d.host) "[${d.host}]" else d.host
        sharing = p.on(Option.Clipboard)
        // These desktop effects are negotiated once, before server measurements arrive.
        val caps = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
        val constrained = caps != null && (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_CONGESTED) ||
            caps.linkDownstreamBandwidthKbps in 1..LOW_BANDWIDTH_KBPS)
        val args = buildList {
            add("PalmDesk")
            add("/v:$host")
            add("/port:${d.port}")
            add("/u:$username")
            add("/p:$password")
            add("/sec:rdp:off,tls:on,nla:on")
            add("/size:${w}x$h")
            add("/bpp:32")
            add("/gdi:sw")
            // Explicit bpp/codec options bypass FreeRDP's automatic GFX selection.
            add("/gfx:RFX,progressive,frame-ack:on")
            if (constrained) {
                add("-menu-anims")
                add("-window-drag")
                add("-wallpaper")
            }
            add("/kbd:unicode")
            add("/log-level:ERROR")
            add("/timeout:20000")
            add("+auto-reconnect")
            add("/auto-reconnect-max-retries:3")
            if (custom) {
                add("/scale-desktop:${p[Option.Scale]}")
                add("/scale-device:100")
            }
            if (p.on(Option.Udp)) add("/multitransport:udp")
            add(if (sharing) "+clipboard" else "-clipboard")
            add("/audio-mode:${listOf(2,0,1)[p[Option.Audio]]}")
            if (p[Option.Audio] == 1) add("/sound")
            if (p.on(Option.Mic) && app.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == 0)
                add("/microphone")
        }.toTypedArray()
        scope.launch {
            val instance = withContext(Dispatchers.IO) {
                val i = Rdp.freerdp_new(app)
                if (i != 0L && !Rdp.freerdp_parse_arguments(i,args)) {
                    Rdp.freerdp_free(i)
                    0L
                } else i
            }
            if (phase == Phase.Closing) {
                if (instance != 0L) withContext(Dispatchers.IO) { Rdp.freerdp_free(instance) }
                finish()
            } else if (instance == 0L) {
                fail("无法初始化 RDP，请检查连接参数")
            } else {
                handle = instance
                Rdp.active = this@Session
                connectivity.registerDefaultNetworkCallback(networks, main)
                defaultNetwork = connectivity.activeNetwork
                updateReconnectGate()
                if (!Rdp.freerdp_connect(instance)) fail("无法启动连接线程")
                else main.postDelayed(deadline, 15000)
            }
        }
    }

    // Only the FreeRDP worker waits for a trust decision.
    fun verify(message: String): Int {
        val request = Trust(message)
        main.post {
            main.removeCallbacks(deadline)
            if (phase == Phase.Closing || error.isNotEmpty()) request.answer.complete(0)
            else trust = request
        }
        return request.answer.get()
    }
    fun confirm(allow: Boolean) {
        if (trust == null) return
        if (!allow) error = "未信任服务器证书"
        else if (phase == Phase.Connecting) main.postDelayed(deadline, 15000)
        trust?.answer?.complete(if (allow) 1 else 0)
        trust = null
    }
    fun resize(w: Int, h: Int) {
        // GFX ResetGraphics can repeat the same size. FreeRDP keeps its primary
        // buffer in that case, so preserve our pixels and cursor as well.
        val current = frame
        if (current != null && current.width == w && current.height == h) return
        frame = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).apply { setHasAlpha(false) }
        cursor = Offset(w/2f,h/2f)
        desktop?.requestRedraw()
        desktop?.requestPointerRedraw()
    }
    fun paint(i: Long, x: Int, y: Int, w: Int, h: Int) {
        val b = frame ?: return
        if (Rdp.freerdp_update_graphics(i,b,x,y,w,h)) desktop?.requestRedraw()
    }
    fun pointer(pixels: IntArray?, w: Int, h: Int, x: Int, y: Int) {
        if (pixels == null || w <= 0 || h <= 0) return
        shape = Pointer(Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888),x,y)
        hidden = false
        desktop?.requestPointerRedraw()
    }
    fun hidePointer(hide: Boolean) {
        hidden = hide
        shape = null
        desktop?.requestPointerRedraw()
    }
    fun connected() {
        main.post {
            if (phase == Phase.Connecting || phase == Phase.Retry) {
                main.removeCallbacks(deadline)
                phase = Phase.Online
                password = ""
                if (sharing) {
                    clipboard.removePrimaryClipChangedListener(listener)
                    clipboard.addPrimaryClipChangedListener(listener)
                }
                mouse(0x800)
            }
        }
    }
    fun disconnecting() { main.post { release() } }
    fun reconnecting() {
        main.post {
            if (phase != Phase.Closing) {
                pointerPacer.reset()
                release()
                phase = Phase.Retry
            }
        }
    }
    fun ended(i: Long) {
        val reason = Rdp.freerdp_get_last_error_string(i)
        main.post {
            if (phase == Phase.Closing) finish()
            else {
                val r = reason.lowercase()
                val message = when {
                    error.isNotEmpty() -> error
                    authFailed || listOf("password","authentication","logon","credentials","access denied").any { it in r } -> {
                        authFailed = true
                        "登录失败，请核对用户名和密码"
                    }
                    "dns" in r -> "无法解析电脑地址"
                    "timeout" in r -> "连接超时"
                    "tls" in r || "certificate" in r -> "TLS 或服务器证书验证失败"
                    "connection failed" in r -> "无法连接，主机可能拒绝连接或端口不可达"
                    "transport" in r -> "网络连接中断"
                    r.isBlank() || "success" in r -> "远程会话已结束"
                    else -> reason
                }
                fail(message)
            }
        }
    }
    private fun fail(message: String) {
        val needLogin = authFailed || password.isEmpty()
        dispose()
        error = message
        if (needLogin) password = ""
        phase = if (authFailed) Phase.Login else Phase.Failed
    }
    fun retry() { phase = if (password.isEmpty()) Phase.Login else Phase.Ready }
    private fun dispose() {
        pointerPacer.reset()
        app.stopService(service)
        main.removeCallbacks(deadline)
        if (sharing) clipboard.removePrimaryClipChangedListener(listener)
        lastClip = null
        if (handle != 0L) {
            connectivity.unregisterNetworkCallback(networks)
            defaultNetwork = null
            Rdp.active = null
            val old = handle
            handle = 0
            scope.launch(Dispatchers.IO) { Rdp.freerdp_free(old) }
        }
        inputWarning = false
        frame = null
        shape = null
        hidden = false
        heldKeys = emptySet()
        drag = false
    }
    private fun finish() {
        dispose()
        password = ""
        device = null
        phase = Phase.Loading
    }
    fun close() {
        if (phase == Phase.Closing) return
        release()
        val starting = phase == Phase.Connecting
        main.removeCallbacks(deadline)
        phase = Phase.Closing
        confirm(false)
        if (handle != 0L) Rdp.freerdp_disconnect(handle)
        else if (!starting) finish()
    }
    fun foreground(value: Boolean) {
        foreground = value
        if (!value) release() else desktop?.redrawAll()
    }
    private fun updateReconnectGate() {
        // FreeRDP waits here before counting an attempt. Disconnect wakes the same event.
        if (handle != 0L && phase != Phase.Closing) {
            Rdp.freerdp_set_foreground(handle, defaultNetwork != null)
        }
    }
    fun sendClipboard() {
        if (!foreground || !sharing || phase != Phase.Online) return
        val text = clipboard.primaryClip?.getItemAt(0)?.text?.toString() ?: return
        if (text != lastClip && Rdp.freerdp_send_clipboard_data(handle,text)) lastClip = text
    }
    fun receive(text: String?) {
        main.post {
            if (sharing && foreground && phase == Phase.Online && text != null && text != lastClip) {
                lastClip = text
                clipboard.setPrimaryClip(ClipData.newPlainText("PalmDesk",text))
            }
        }
    }
    private fun mouse(flags: Int, at: Offset = cursor) =
        phase == Phase.Online && Rdp.freerdp_send_cursor_event(handle,at.x.toInt(),at.y.toInt(),flags)

    fun wheel(up: Boolean) {
        // RDP wheel events use a signed nine-bit delta and zero coordinates.
        val delta = if (up) 120 else -120
        pointerPacer.flush()
        mouse(0x0200 or (delta and 0x01ff),Offset.Zero)
    }
    fun move(to: Offset) {
        val b = frame ?: return
        val previous = cursor
        val next = Offset(to.x.coerceIn(0f,b.width-1f),to.y.coerceIn(0f,b.height-1f))
        if (next == previous) return
        cursor = next
        desktop?.cursorMoved()
        if (next.x.toInt() != previous.x.toInt() || next.y.toInt() != previous.y.toInt()) {
            pointerPacer.move()
        }
    }
    enum class MouseButton(val flag: Int) { Left(0x1000), Right(0x2000), Middle(0x4000) }

    fun click(key: MouseButton = MouseButton.Left) {
        if (drag) return
        pointerPacer.flush()
        val button = key.flag
        mouse(button or 0x8000)
        mouse(button)
    }
    fun setDragging(down: Boolean) {
        if (drag == down) return
        pointerPacer.flush()
        if (mouse(if (down) 0x9000 else 0x1000)) drag = down
    }
    fun key(vk: Int, down: Boolean) {
        pointerPacer.flush()
        if (phase == Phase.Online) Rdp.freerdp_send_key_event(handle,vk,down)
    }
    fun tap(vk: Int) { key(vk,true); key(vk,false) }
    internal fun pressKey(button: DeskKey) {
        when (button) {
            DeskKey.Ctrl, DeskKey.Alt, DeskKey.Shift, DeskKey.Win -> {
                val down = button !in heldKeys
                key(button.vk,down)
                heldKeys = if (down) heldKeys + button else heldKeys - button
            }
            DeskKey.SelectAll, DeskKey.Copy, DeskKey.Paste, DeskKey.Cut,
            DeskKey.Undo, DeskKey.Redo, DeskKey.Save, DeskKey.Find -> {
                if (button == DeskKey.Paste) sendClipboard()
                modifiedTap(button.vk,ctrl = true)
            }
            else -> tap(button.vk)
        }
    }
    internal fun modifiedTap(vk: Int,ctrl: Boolean = false,shift: Boolean = false) {
        val pressCtrl = ctrl && DeskKey.Ctrl !in heldKeys
        val pressShift = shift && DeskKey.Shift !in heldKeys
        if (pressCtrl) key(DeskKey.Ctrl.vk,true)
        if (pressShift) key(DeskKey.Shift.vk,true)
        tap(vk)
        if (pressShift) key(DeskKey.Shift.vk,false)
        if (pressCtrl) key(DeskKey.Ctrl.vk,false)
    }
    fun type(text: CharSequence) {
        if (phase != Phase.Online) return
        pointerPacer.flush()
        val unicode = Rdp.freerdp_is_unicode_input_supported(handle)
        for (c in text) when {
            c == '\n' || c == '\r' -> tap(13)
            c == '\t' -> tap(9)
            (DeskKey.Ctrl in heldKeys || DeskKey.Alt in heldKeys) && c.isLetterOrDigit() && c.code < 128 -> tap(c.uppercaseChar().code)
            !unicode -> {
                inputWarning = true
                return
            }
            else -> {
                Rdp.freerdp_send_unicodekey_event(handle,c.code,true)
                Rdp.freerdp_send_unicodekey_event(handle,c.code,false)
            }
        }
    }
    fun release() {
        pointerPacer.flush()
        setDragging(false)
        for (held in heldKeys) key(held.vk,false)
        heldKeys = emptySet()
    }
}
