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

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.focus.onFocusChanged
import kotlin.math.roundToInt
import io.palmdesk.Option.*

@Composable
fun Settings(m: DeskModel,p: Preferences) {
    var reset by remember { mutableStateOf(false) }
    var epoch by remember { mutableIntStateOf(0) }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        m.set(Mic,if (it) 1 else 0)
    }
    @Composable fun toggle(o: Option,label: String) {
        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp),verticalAlignment = Alignment.CenterVertically) {
            Text(label,Modifier.weight(1f))
            Switch(p.on(o),{
                if (o == Mic && it) mic.launch(android.Manifest.permission.RECORD_AUDIO)
                else m.set(o,if (it) 1 else 0)
            },colors = SwitchDefaults.colors(checkedTrackColor = palette.primary,checkedThumbColor = palette.onPrimary))
        }
    }
    @Composable fun choice(o: Option,label: String,vararg entries: String) {
        var menu by remember { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth().clickable { menu = true }.heightIn(min = 54.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(label,Modifier.weight(1f))
            Box {
                Text(entries[p[o]],color = palette.primary)
                DropdownMenu(menu,{ menu = false }) {
                    entries.forEachIndexed { i,t ->
                        DropdownMenuItem(text = { Text(t) },onClick = { m.set(o,i); menu = false },
                            trailingIcon = { if (i == p[o]) Icon(Icons.Outlined.Check,null,tint = palette.primary) })
                    }
                }
            }
            Icon(Icons.Outlined.ExpandMore,null)
        }
    }
    @Composable fun range(o: Option,label: String,min: Int,max: Int) {
        var preview by remember { mutableStateOf<Float?>(null) }
        val n = preview?.roundToInt() ?: p[o]
        Row(Modifier.padding(top = 12.dp)) {
            Text(label,Modifier.weight(1f))
            Text(if (o == Speed) "${n/10f}×" else "$n%",color = palette.primary)
        }
        Slider(preview ?: n.toFloat(),{ preview = it },valueRange = min.toFloat()..max.toFloat(),
            onValueChangeFinished = { m.set(o,n); preview = null })
    }
    @Composable fun number(o: Option,label: String,bounds: IntRange) {
        var input by remember(epoch) { mutableStateOf(p[o].toString()) }
        val valid = (input.toIntOrNull() ?: 0) in bounds
        Box(Modifier.onFocusChanged { if (!it.hasFocus && !valid) input = p[o].toString() }) {
            Field(label,input,if (valid) null else "范围 ${bounds.first}–${bounds.last}",true) {
                input = it
                val n = it.toIntOrNull() ?: 0
                if (n in bounds) m.set(o,n)
            }
        }
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Group(Icons.Outlined.Tune,"常规") {
            choice(Option.Theme,"主题","跟随系统","浅色","深色")
            toggle(Awake,"会话期间保持屏幕常亮")
            toggle(Udp,"UDP 传输")
            toggle(Haptic,"触感反馈")
        }
        Group(Icons.Outlined.DesktopWindows,"显示") {
            choice(Rotation,"屏幕方向","锁定纵向","锁定横向","跟随设备")
            choice(Custom,"分辨率","匹配此设备","自定义")
            if (p.on(Custom)) {
                number(Width,"宽度 (px)",200..8192)
                number(Height,"高度 (px)",200..8192)
                number(Option.Scale,"显示缩放 (%)",100..500)
            }
            toggle(Hardware,"硬件加速")
        }
        Group(Icons.Outlined.TouchApp,"触控板与虚拟按键") {
            range(Pad,"触控板宽度",30,70)
            range(Speed,"指针速度",5,20)
            toggle(Acceleration,"指针加速")
            range(Opacity,"虚拟按键透明度",30,100)
        }
        Group(Icons.Outlined.VolumeUp,"设备与音频重定向") {
            toggle(Option.Clipboard,"共享剪贴板")
            choice(Audio,"声音","不播放","在手机播放","在远程电脑播放")
            toggle(Mic,"麦克风重定向")
        }
        OutlinedButton({ reset = true },Modifier.fillMaxWidth().height(48.dp),shape = corner) {
            Text("恢复默认设置")
        }
        Spacer(Modifier.height(12.dp))
    }
    if (reset) Confirm("恢复默认设置并保留所有设备和凭据？","恢复",{ reset = false }) {
        m.reset().invokeOnCompletion { epoch++ }
        reset = false
    }
}

@Composable
private fun Group(icon: ImageVector,title: String,content: @Composable ColumnScope.() -> Unit) {
    Column {
        Row(Modifier.padding(4.dp,5.dp,4.dp,9.dp),verticalAlignment = Alignment.CenterVertically) {
            Icon(icon,null,Modifier.size(20.dp),palette.primary)
            Text(title,Modifier.padding(start = 9.dp),fontWeight = FontWeight.SemiBold)
        }
        Surface(shape = MaterialTheme.shapes.medium,border = BorderStroke(1.dp,palette.outlineVariant)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 15.dp,vertical = 4.dp),content = content)
        }
    }
}
