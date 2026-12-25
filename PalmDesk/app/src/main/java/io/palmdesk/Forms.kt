@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
package io.palmdesk

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.*

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.*
import android.net.InetAddresses

@Composable
fun Panel(title: String, close: () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(true),
        containerColor = palette.surfaceContainerLow, shape = sheetShape,
        dragHandle = { BottomSheetDefaults.DragHandle(width = 36.dp,height = 4.dp,color = palette.outline) }) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
            .padding(20.dp,0.dp,20.dp,22.dp),verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title,style = MaterialTheme.typography.headlineSmall,modifier = Modifier.padding(bottom = 4.dp))
            body()
        }
    }
}

@Composable
private fun fieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = palette.surfaceContainer,
    unfocusedContainerColor = palette.surfaceContainer,
    errorContainerColor = palette.surfaceContainer,
    unfocusedIndicatorColor = palette.outline,
    focusedIndicatorColor = palette.primary,
    focusedLabelColor = palette.primary,
    unfocusedLabelColor = palette.onSurfaceVariant,
    cursorColor = palette.primary
)

@Composable
private fun Modifier.fieldFrame() = fillMaxWidth().clip(corner).border(1.dp,palette.outlineVariant,corner)

@Composable
fun Field(label: String, value: String, error: String? = null, number: Boolean = false,
          change: (String) -> Unit) {
    TextField(value,change,Modifier.fieldFrame(),singleLine = true,
        shape = corner,colors = fieldColors(),
        label = { Text(label) },isError = error != null,
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else KeyboardType.Text))
    if (error != null) Text(error,color = palette.error,style = MaterialTheme.typography.bodySmall)
}

@Composable
fun Password(value: String, saved: Boolean, change: (String) -> Unit) {
    var show by remember { mutableStateOf(false) }
    TextField(value,change,Modifier.fieldFrame(),singleLine = true,
        shape = corner,colors = fieldColors(),
        label = { Text(if (saved) "密码（已保存）" else "密码") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            Row {
                if (value.isNotEmpty() || saved) IconButton({ change("") }) { Icon(Glyph.Clear,"清除密码") }
                IconButton({ show = !show }) {
                    Icon(if (show) Glyph.VisibilityOff else Glyph.Visibility,
                        if (show) "隐藏密码" else "显示密码")
                }
            }
        })
}

private fun validHost(host: String): Boolean {
    if (InetAddresses.isNumericAddress(host)) return true
    if (host.all { it.isDigit() || it == '.' } || host.length > 253) return false
    val label = Regex("[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?")
    return host.removeSuffix(".").split('.').all { it.matches(label) }
}

@Composable
fun Editor(m: DeskModel,d: Device,title: String,done: (Boolean) -> Unit) {
    val quick = title == "修改地址"
    val focus = remember { FocusRequester() }
    var address by remember { mutableStateOf(TextFieldValue(d.host,TextRange(0,d.host.length))) }
    var port by remember { mutableStateOf(d.port.toString()) }
    var name by remember { mutableStateOf(d.name) }
    var user by remember { mutableStateOf(d.user) }
    var password by remember { mutableStateOf<String?>(null) }
    var save by remember { mutableStateOf(d.secret != null) }
    var validate by remember { mutableStateOf(false) }
    val host = address.text.trim().removeSurrounding("[","]")
    val badHost = !validHost(host)
    val number = port.toIntOrNull() ?: 0
    val badPort = number !in 1..65535
    Panel(title,{ done(false) }) {
        TextField(address,{ address = it },Modifier.focusRequester(focus).fieldFrame(),
            shape = corner,colors = fieldColors(),
            label = { Text("电脑地址") },singleLine = true, isError = validate && badHost,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
        if (validate && badHost) Text("请输入有效的 IPv4、IPv6 地址或主机名",color = palette.error,style = MaterialTheme.typography.bodySmall)
        if (quick) LaunchedEffect(Unit) { focus.requestFocus() }
        else {
            Field("端口",port,if (validate && badPort) "端口范围为 1 至 65535" else null,true) { port = it }
            Field("易记名称（选填）",name) { name = it }
            Field("用户名（留空时连接前询问）",user) { user = it }
            Password(password.orEmpty(),password == null && d.secret != null) { password = it }
            SwitchRow("保存凭据",save) { save = it }
        }
        Primary("保存") {
            validate = true
            if (!badHost && !badPort) {
                m.save(d.copy(host = host,port = number,name = name.trim(),user = user.trim()),password,save) { done(true) }
            }
        }
    }
}
