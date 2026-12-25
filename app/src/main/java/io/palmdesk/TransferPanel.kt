@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
package io.palmdesk

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.FileObserver
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.datastore.preferences.core.Preferences
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel

private fun Context.sendFiles(files: List<File>,open: Boolean) {
    val uris = ArrayList(files.map { FileProvider.getUriForFile(this,"$packageName.transfer",it) })
    val mime = if (uris.size == 1) contentResolver.getType(uris.first()) ?: "*/*" else "*/*"
    val intent = when {
        open -> Intent(Intent.ACTION_VIEW).setDataAndType(uris.first(),mime)
        uris.size == 1 -> Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM,uris.first())
        else -> Intent(Intent.ACTION_SEND_MULTIPLE).setType(mime).putParcelableArrayListExtra(Intent.EXTRA_STREAM,uris)
    }.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        startActivity(if (open) intent else Intent.createChooser(intent,"分享文件"))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(this,"没有能打开该文件的应用",Toast.LENGTH_SHORT).show()
    }
}

@Composable
internal fun TransferPanel(model: DeskModel,p: Preferences,redirected: Boolean?,close: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val root = remember { File(ctx.filesDir,"transfer") }
    var dir by remember { mutableStateOf(root) }
    val refresh = remember(dir) { Channel<Unit>(Channel.CONFLATED) }
    var busy by remember { mutableStateOf(false) }
    var entries by remember(dir) { mutableStateOf(emptyList<SharedItem>()) }
    var selected by remember(dir) { mutableStateOf(emptySet<File>()) }
    var save by remember { mutableStateOf<File?>(null) }
    var rename by remember { mutableStateOf<File?>(null) }
    var delete by remember { mutableStateOf(emptyList<File>()) }
    var error by remember { mutableStateOf<String?>(null) }
    val enabled = p.on(Option.FileTransfer)
    fun notice(text: String) = Toast.makeText(ctx,text,Toast.LENGTH_LONG).show()
    fun perform(done: String,action: suspend () -> Unit) {
        busy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { action() }
                selected = emptySet()
                notice(done)
            } catch (e: java.nio.file.AccessDeniedException) {
                notice("无法访问文件，请检查文件权限")
            } catch (e: java.nio.file.NoSuchFileException) {
                notice("文件或目录已移动，请刷新后重试")
            } catch (e: java.nio.file.FileAlreadyExistsException) {
                notice("已存在同名文件，请换个名称")
            } catch (e: java.nio.file.DirectoryNotEmptyException) {
                notice("文件夹不为空，请先移出其中的文件")
            } catch (e: java.nio.file.FileSystemException) {
                notice("操作失败：${e.reason ?: "请检查文件名和可用空间"}")
            } catch (e: IOException) {
                notice("操作失败：${e.message}")
            } catch (e: SecurityException) {
                notice("没有文件访问权限")
            } finally {
                busy = false
                refresh.trySend(Unit)
            }
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val dest = dir
        if (uris.isNotEmpty()) perform("已添加 ${uris.size} 个文件") {
            for (uri in uris) ctx.importFile(uri,dest)
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val file = save
        save = null
        if (uri != null && file != null) perform("已保存到手机") {
            ctx.contentResolver.exportFile(file,uri)
        }
    }
    LaunchedEffect(dir) {
        val current = dir
        val observer = object : FileObserver(current,FileObserver.CLOSE_WRITE or FileObserver.CREATE or
            FileObserver.DELETE or FileObserver.MOVED_FROM or FileObserver.MOVED_TO or
            FileObserver.DELETE_SELF or FileObserver.MOVE_SELF) {
            override fun onEvent(event: Int,path: String?) { refresh.trySend(Unit) }
        }
        try {
            refresh.trySend(Unit)
            var watching = false
            for (request in refresh) {
                try {
                    val updated = withContext(Dispatchers.IO) {
                        if (!watching) {
                            ctx.transferFolder()
                            observer.startWatching()
                            watching = true
                        }
                        current.entriesForTransfer()
                    }
                    entries = updated
                    if (selected.isNotEmpty()) selected = selected.intersect(updated.map { it.file }.toSet())
                    error = null
                } catch (e: IOException) {
                    entries = emptyList()
                    error = e.message
                    if (current != root) dir = root
                }
            }
        } finally {
            observer.stopWatching()
            refresh.close()
        }
    }
    ModalBottomSheet(onDismissRequest = { if (!busy) close() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true,confirmValueChange = {
            it != SheetValue.Hidden || !busy
        }),containerColor = palette.surfaceContainerLow,shape = sheetShape) {
        // Keep full window constraints for the sheet's bottom anchor.
        Column(Modifier.fillMaxHeight(0.34f)) {
            LazyColumn(Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(16.dp,0.dp,16.dp,8.dp)) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (dir != root) IconButton({ dir = dir.parentFile!! },enabled = !busy) {
                            Icon(Glyph.Back,"返回上级")
                        }
                        Text(if (dir == root) "文件传输" else dir.name,Modifier.weight(1f),
                            style = MaterialTheme.typography.titleLarge,maxLines = 1,overflow = TextOverflow.Ellipsis)
                        if (selected.isEmpty()) TextButton({ refresh.trySend(Unit) }) { Text("刷新") }
                    }
                    if (redirected != true) SwitchRow("共享给电脑（下次连接生效）",enabled) {
                        model.set(Option.FileTransfer,if (it) 1 else 0)
                    }
                    HorizontalDivider(thickness = Dp.Hairline)
                    if (entries.isEmpty()) Text(error ?: "暂无文件",Modifier.fillMaxWidth().padding(vertical = 28.dp),
                        color = palette.onSurfaceVariant)
                }
                items(entries,key = { it.file.absolutePath }) { item ->
                    val file = item.file
                    var menu by remember { mutableStateOf(false) }
                    fun toggle() { selected = if (file in selected) selected - file else selected + file }
                    Row(Modifier.fillMaxWidth().combinedClickable(enabled = !busy,
                        onLongClick = { if (!item.folder) toggle() },
                        onClick = {
                            when {
                                item.folder -> dir = file
                                selected.isNotEmpty() -> toggle()
                                else -> ctx.sendFiles(listOf(file),true)
                            }
                        }).heightIn(min = 58.dp).padding(start = 6.dp),verticalAlignment = Alignment.CenterVertically) {
                        Icon(when {
                            file in selected -> Glyph.Check
                            item.folder -> Glyph.Folder
                            else -> Glyph.Document
                        },null,Modifier.size(24.dp),palette.primary)
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(file.name,maxLines = 1,overflow = TextOverflow.Ellipsis)
                            if (!item.folder) Detail(Formatter.formatFileSize(ctx,item.size))
                        }
                        Box {
                            IconButton({ menu = true },enabled = !busy) { Icon(Glyph.More,"文件操作") }
                            DropdownMenu(menu,{ menu = false }) {
                                if (!item.folder) {
                                    DropdownMenuItem({ Text("保存到手机") },{
                                        menu = false
                                        save = file
                                        export.launch(file.name)
                                    })
                                    DropdownMenuItem({ Text("分享") },{ menu = false; ctx.sendFiles(listOf(file),false) })
                                }
                                DropdownMenuItem({ Text("重命名") },{ menu = false; rename = file })
                                DropdownMenuItem({ Text("删除",color = palette.error) },{ menu = false; delete = listOf(file) })
                            }
                        }
                    }
                    HorizontalDivider(thickness = Dp.Hairline)
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            else HorizontalDivider(thickness = Dp.Hairline)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp,vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (selected.isEmpty()) {
                    val bytes = remember(entries) { entries.sumOf { it.size } }
                    Text("${entries.size} 个项目 · ${Formatter.formatFileSize(ctx,bytes)}",
                        Modifier.weight(1f),fontSize = 13.sp,color = palette.onSurfaceVariant)
                    Button({ pick.launch(arrayOf("*/*")) },enabled = !busy,shape = corner) {
                        Icon(Glyph.Add,null,Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("添加文件")
                    }
                } else {
                    Text("已选 ${selected.size}",Modifier.weight(1f))
                    TextButton({ ctx.sendFiles(selected.toList(),false) },enabled = !busy) { Text("分享") }
                    TextButton({ delete = selected.toList() },enabled = !busy) { Text("删除") }
                    IconButton({ selected = emptySet() }) { Icon(Glyph.Clear,"取消选择") }
                }
            }
        }
    }
    rename?.let { file ->
        var name by remember(file) { mutableStateOf(file.name) }
        AlertDialog(onDismissRequest = { rename = null },title = { Text("重命名") },
            text = { Field("名称",name) { name = it } },
            confirmButton = { TextButton({
                rename = null
                perform("已重命名") {
                    Files.move(file.toPath(),checkedChild(file.parentFile!!,name).toPath())
                }
            },enabled = name.isNotBlank() && name != file.name) { Text("确定") } },
            dismissButton = { TextButton({ rename = null }) { Text("取消") } })
    }
    if (delete.isNotEmpty()) {
        val targets = delete
        val what = if (targets.size == 1) "“${targets.first().name}”" else "${targets.size} 个文件"
        Confirm("从共享目录删除$what？","删除",{ delete = emptyList() }) {
            delete = emptyList()
            perform("已删除") { targets.forEach { Files.delete(it.toPath()) } }
        }
    }
}
