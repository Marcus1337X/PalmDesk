package io.palmdesk

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal fun Context.transferFolder(): File {
    val root = File(filesDir,"transfer")
    if (!root.isDirectory && !root.mkdir() && !root.isDirectory) throw IOException("无法创建共享目录")
    return root
}

internal fun checkedChild(dir: File,name: String): File {
    if (name.isBlank() || name.endsWith('.') || name.endsWith(' ') ||
        name.any { it < ' ' || it in "\\/:*?\"<>|" }) throw IOException("文件名无效")
    return File(dir,name)
}

internal data class SharedItem(val file: File,val folder: Boolean,val size: Long)

internal fun File.entriesForTransfer(): List<SharedItem> {
    val files = listFiles() ?: throw IOException("无法读取文件夹")
    return files.mapNotNull {
        if (Files.isSymbolicLink(it.toPath())) null
        else if (it.isDirectory) SharedItem(it,true,0)
        else if (it.isFile) SharedItem(it,false,it.length()) else null
    }.sortedWith(compareByDescending<SharedItem> { it.folder }.thenBy { it.file.name.lowercase() })
}

private suspend fun copyStream(input: java.io.InputStream,output: java.io.OutputStream) {
    val buffer = ByteArray(64*1024)
    val context = currentCoroutineContext()
    while (true) {
        context.ensureActive()
        val count = input.read(buffer)
        if (count < 0) return
        output.write(buffer,0,count)
    }
}

internal suspend fun Context.importFile(uri: Uri,dir: File) {
    if (uri.scheme != ContentResolver.SCHEME_CONTENT) throw IOException("无效的文件来源")
    val name = contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    } ?: throw IOException("无法读取文件名")
    val original = checkedChild(dir,name)
    // Stage outside the share on the same filesystem so only complete files appear.
    val temp = File.createTempFile("transfer-",null,filesDir)
    try {
        val input = contentResolver.openInputStream(uri) ?: throw IOException("无法读取 $name")
        input.use { src -> temp.outputStream().use { dst -> copyStream(src,dst) } }
        publishImport(temp,original)
    } finally {
        Files.deleteIfExists(temp.toPath())
    }
}

internal suspend fun publishImport(temp: File,original: File) {
    var target = original
    var index = 1
    val ext = original.extension.let { if (it.isEmpty()) "" else ".$it" }
    while (true) {
        currentCoroutineContext().ensureActive()
        try {
            // Android can deny hard links even between files owned by this app.
            Files.move(temp.toPath(),target.toPath())
            break
        } catch (e: java.nio.file.FileAlreadyExistsException) {
            target = File(original.parentFile,"${original.nameWithoutExtension} (${index++})$ext")
        }
    }
}

internal suspend fun ContentResolver.exportFile(file: File,uri: Uri) {
    if (uri.scheme != ContentResolver.SCHEME_CONTENT) throw IOException("无效的保存位置")
    file.inputStream().use { src ->
        val output = openOutputStream(uri,"wt") ?: throw IOException("无法写入目标文件")
        output.use { dst -> copyStream(src,dst) }
    }
}
