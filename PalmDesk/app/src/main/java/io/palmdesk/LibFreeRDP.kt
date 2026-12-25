@file:Suppress("FunctionName", "unused", "UNUSED_PARAMETER")
package com.freerdp.freerdpcore.services

import android.content.Context
import android.graphics.Bitmap
import io.palmdesk.Session

// Names and descriptors are part of FreeRDP's Android JNI contract.
object LibFreeRDP {
    @Volatile var active: Session? = null
    init {
        listOf("freerdp-android", "freerdp-client3", "freerdp3", "winpr3").forEach(System::loadLibrary)
    }
    @JvmStatic external fun freerdp_new(context: Context): Long
    @JvmStatic external fun freerdp_free(i: Long)
    @JvmStatic external fun freerdp_parse_arguments(i: Long, args: Array<String>): Boolean
    @JvmStatic external fun freerdp_connect(i: Long): Boolean
    @JvmStatic external fun freerdp_disconnect(i: Long): Boolean
    @JvmStatic external fun freerdp_set_foreground(i: Long, foreground: Boolean)
    @JvmStatic external fun freerdp_get_last_error_string(i: Long): String
    @JvmStatic external fun freerdp_update_graphics(i: Long, bitmap: Bitmap, x: Int, y: Int, w: Int, h: Int): Boolean
    @JvmStatic external fun freerdp_send_cursor_event(i: Long, x: Int, y: Int, flags: Int): Boolean
    @JvmStatic external fun freerdp_send_key_event(i: Long, vk: Int, down: Boolean): Boolean
    @JvmStatic external fun freerdp_is_unicode_input_supported(i: Long): Boolean
    @JvmStatic external fun freerdp_send_unicodekey_event(i: Long, code: Int, down: Boolean): Boolean
    @JvmStatic external fun freerdp_send_clipboard_data(i: Long, data: String): Boolean

    private fun current(i: Long) = active?.takeIf { it.handle == i }
    @JvmStatic fun OnPreConnect(i: Long) {}
    @JvmStatic fun OnNetworkQuality(i: Long, baseMs: Int, averageMs: Int, kbps: Int) {
        current(i)?.networkQuality(i,baseMs,averageMs,kbps)
    }
    @JvmStatic fun OnDisconnecting(i: Long) { current(i)?.disconnecting() }
    @JvmStatic fun OnDisconnected(i: Long) { current(i)?.ended(i) }
    @JvmStatic fun OnConnectionFailure(i: Long) { current(i)?.ended(i) }
    @JvmStatic fun OnConnectionSuccess(i: Long) { current(i)?.connected() }
    @JvmStatic fun OnReconnecting(i: Long) { current(i)?.reconnecting() }
    @JvmStatic fun OnSettingsChanged(i: Long, w: Int, h: Int, bpp: Int) { current(i)?.resize(w,h) }
    @JvmStatic fun OnGraphicsResize(i: Long, w: Int, h: Int, bpp: Int) = OnSettingsChanged(i,w,h,bpp)
    @JvmStatic fun OnGraphicsUpdate(i: Long, x: Int, y: Int, w: Int, h: Int) { current(i)?.paint(i,x,y,w,h) }
    @JvmStatic fun OnAuthenticate(i: Long, user: StringBuilder, domain: StringBuilder, pass: StringBuilder): Boolean {
        current(i)?.authFailed = true
        return false
    }
    @JvmStatic fun OnGatewayAuthenticate(i: Long, user: StringBuilder, domain: StringBuilder, pass: StringBuilder) = false
    @JvmStatic fun OnExperimentalFeature(i: Long, f: Int) = false
    @JvmStatic fun OnVerifyCertificateEx(i: Long, host: String?, port: Long, cn: String?, subject: String?,
        issuer: String?, fp: String?, flags: Long) =
        current(i)?.verify("$host:$port\n$subject\n颁发者  $issuer\n\n指纹\n$fp") ?: 0
    @JvmStatic fun OnVerifyChangedCertificateEx(i: Long, host: String?, port: Long, cn: String?, subject: String?,
        issuer: String?, fp: String?, oldSubject: String?, oldIssuer: String?, oldFp: String?, flags: Long) =
        current(i)?.verify("证书已变更\n$host:$port\n$subject\n颁发者  $issuer\n新指纹\n$fp\n原指纹\n$oldFp") ?: 0
    @JvmStatic fun OnRemoteClipboardChanged(i: Long, text: String?) { current(i)?.receive(text) }
    @JvmStatic fun OnRemoteClipboardHtmlChanged(i: Long, text: String?, html: String?) = OnRemoteClipboardChanged(i,text)
    @JvmStatic fun OnRemoteClipboardImageChanged(i: Long, data: ByteArray?) {}
    @JvmStatic fun OnPointerSet(i: Long, pixels: IntArray?, w: Int, h: Int, x: Int, y: Int) {
        current(i)?.pointer(pixels,w,h,x,y)
    }
    @JvmStatic fun OnPointerSetNull(i: Long) { current(i)?.hidePointer(true) }
    @JvmStatic fun OnPointerSetDefault(i: Long) { current(i)?.hidePointer(false) }
    @JvmStatic fun OnRailWindowUpdate(i: Long, window: Long, w: Int, h: Int, data: IntArray?) {}
}
