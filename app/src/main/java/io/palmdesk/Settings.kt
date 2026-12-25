@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
package io.palmdesk

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.datastore.preferences.core.Preferences

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.focus.onFocusChanged
import kotlin.math.roundToInt
import io.palmdesk.Option.*

internal enum class PadDimension(val option: Option, val label: String,
                                 val bounds: ClosedFloatingPointRange<Float>, val unit: String) {
    PadSize(Pad,"触控板宽度",30f..70f,"%"),
    ScrollWidth(WheelWidth,"滚轮宽度",32f..64f," dp")
}

@Composable
fun Settings(m: DeskModel,p: Preferences) {
    var reset by remember { mutableStateOf(false) }
    var epoch by remember { mutableIntStateOf(0) }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        m.set(Mic,if (it) 1 else 0)
    }
    @Composable fun toggle(o: Option,label: String) {
        SwitchRow(label,p.on(o)) {
            if (o == Mic && it) mic.launch(android.Manifest.permission.RECORD_AUDIO)
            else m.set(o,if (it) 1 else 0)
        }
    }
    @Composable fun choice(o: Option,label: String,vararg entries: String) {
        var menu by remember { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth().clip(corner).clickable { menu = true }.heightIn(min = 54.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(label,Modifier.weight(1f))
            Box {
                Row(Modifier.background(palette.surfaceContainer,corner)
                    .border(1.dp,palette.outlineVariant,corner)
                    .padding(horizontal = 10.dp,vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(entries[p[o]],fontSize = 14.sp)
                    Icon(Glyph.ExpandMore,null,Modifier.padding(start = 10.dp).size(16.dp),palette.onSurfaceVariant)
                }
                DropdownMenu(menu,{ menu = false },shape = panelShape, containerColor = palette.surface, border = BorderStroke(1.dp,palette.outlineVariant)) {
                    entries.forEachIndexed { i,t ->
                        DropdownMenuItem(text = { Text(t) },
                            modifier = Modifier.padding(horizontal = 4.dp).clip(corner)
                                .background(if (i == p[o]) palette.primary.copy(.09f) else Color.Transparent),onClick = { m.set(o,i); menu = false },
                            trailingIcon = { if (i == p[o]) Icon(Glyph.Check,null,Modifier.size(18.dp),palette.primary) })
                    }
                }
            }
        }
    }
    @Composable fun range(o: Option,label: String,bounds: ClosedFloatingPointRange<Float>,unit: String = "") {
        var preview by remember { mutableStateOf<Float?>(null) }
        val n = preview?.roundToInt() ?: p[o]
        Row(Modifier.padding(top = 12.dp)) {
            Text(label,Modifier.weight(1f))
            Text(if (o == Speed) "${n/10f}×" else "$n$unit",color = palette.primary)
        }
        DeskSlider(label,preview ?: n.toFloat(),bounds,
            change = { preview = it.roundToInt().toFloat() },finish = {
                m.set(o,preview?.roundToInt() ?: n)
                preview = null
            })
    }
    @Composable fun number(o: Option,label: String,bounds: IntRange) {
        var input by remember(epoch) { mutableStateOf(p[o].toString()) }
        val valid = (input.toIntOrNull() ?: 0) in bounds
        Column(Modifier.onFocusChanged { if (!it.hasFocus && !valid) input = p[o].toString() }) {
            Field(label,input,if (valid) null else "范围 ${bounds.first}–${bounds.last}",true) {
                input = it
                val n = it.toIntOrNull() ?: 0
                if (n in bounds) m.set(o,n)
            }
        }
    }
    @Composable fun divider() {
        HorizontalDivider(thickness = Dp.Hairline, color = palette.outlineVariant)
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Group(Glyph.Tune,"常规") {
            choice(Option.Theme,"主题","跟随系统","浅色","深色")
            divider()
            toggle(Awake,"会话期间保持屏幕常亮")
            divider()
            toggle(Udp,"UDP 传输")
            divider()
            toggle(Haptic,"触感反馈")
            divider()
            toggle(ScreenPrivacy,"禁止截屏和后台预览")
        }
        Group(Glyph.DesktopWindows,"显示") {
            choice(Rotation,"屏幕方向","锁定纵向","锁定横向","跟随设备")
            divider()
            choice(Custom,"分辨率","匹配此设备","自定义")
            if (p.on(Custom)) {
                Column(Modifier.padding(vertical = 8.dp),verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    number(Width,"宽度 (px)",200..8192)
                    number(Height,"高度 (px)",200..8192)
                    number(Option.Scale,"显示缩放 (%)",100..500)
                }
            }
            divider()
            toggle(Hardware,"硬件加速")
        }
        Group(Glyph.TouchApp,"触控板") {
            for (item in PadDimension.entries) {
                range(item.option,item.label,item.bounds,item.unit)
                divider()
            }
            range(Speed,"指针速度",5f..20f)
            divider()
            toggle(Acceleration,"指针加速")
        }
        Group(Glyph.VolumeUp,"设备与音频重定向") {
            toggle(FileTransfer,"文件传输")
            Text("开启后，新连接的电脑可读写同一个 PalmDesk 共享目录。请仅连接可信电脑。",fontSize = 13.sp,
                color = palette.onSurfaceVariant,modifier = Modifier.padding(bottom = 12.dp))
            divider()
            toggle(Option.Clipboard,"共享剪贴板")
            divider()
            choice(Audio,"声音","不播放","在手机播放","在远程电脑播放")
            divider()
            toggle(Mic,"麦克风重定向")
        }
        OutlinedButton({ reset = true },Modifier.fillMaxWidth().heightIn(min = 48.dp),shape = corner,
            colors = ButtonDefaults.outlinedButtonColors(containerColor = palette.surface,contentColor = palette.onSurface),
            border = BorderStroke(1.dp,palette.outlineVariant)) {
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
        Surface(shape = panelShape,color = palette.surface.copy(.82f),border = BorderStroke(1.dp,palette.outlineVariant)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp,vertical = 2.dp),content = content)
        }
    }
}
