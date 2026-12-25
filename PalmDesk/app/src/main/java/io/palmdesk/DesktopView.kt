package io.palmdesk

import android.content.Context
import android.graphics.*
import android.text.InputType
import android.view.*
import android.view.inputmethod.*
import android.widget.FrameLayout
import androidx.compose.ui.geometry.Offset
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min

class DesktopView(context: Context, private val session: Session) : FrameLayout(context) {
    private val brush = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val arrow = Path().apply {
        lineTo(0f,23f); lineTo(6f,17f); lineTo(11f,27f); lineTo(15f,25f)
        lineTo(10f,15f); lineTo(19f,15f); close()
    }
    private val transform = Matrix()
    internal var displayScale = 1f
        private set
    private val pointerXY = FloatArray(2)
    private val imageLayer = object : View(context) {
        override fun onDraw(canvas: Canvas) = drawDesktop(canvas)
    }
    private val pointerLayer = object : View(context) {
        override fun onDraw(canvas: Canvas) = drawPointer(canvas)
    }
    private var zoom = 100
    private var baseHeight = 0
    private val ime = context.getSystemService(InputMethodManager::class.java)
    init {
        addView(imageLayer,LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT)
        addView(pointerLayer,LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT)
        isFocusableInTouchMode = true
        setBackgroundColor(Color.BLACK)
        isClickable = true
    }
    private val redrawPending = AtomicBoolean()
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        session.desktop = this
        redrawAll()
    }
    override fun onDetachedFromWindow() {
        if (session.desktop === this) session.desktop = null
        super.onDetachedFromWindow()
    }
    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) redrawAll()
    }
    fun redrawAll() {
        imageLayer.invalidate()
        pointerLayer.invalidate()
    }
    fun cursorMoved() {
        // The viewport can follow the pointer when zoomed in or cropped by the IME.
        if (zoom > 100 || baseHeight > height) imageLayer.invalidate()
        pointerLayer.invalidate()
    }
    fun requestPointerRedraw() {
        pointerLayer.postInvalidateOnAnimation()
    }
    // FreeRDP may deliver several dirty rectangles before the next display frame.
    fun requestRedraw() {
        if (!redrawPending.getAndSet(true)) imageLayer.postInvalidateOnAnimation()
    }
    fun refresh(percent: Int, hardware: Boolean, keyboard: Boolean) {
        val layer = if (hardware) LAYER_TYPE_NONE else LAYER_TYPE_SOFTWARE
        val nextHeight = if (!keyboard && height > 0) height else baseHeight
        if (zoom == percent && baseHeight == nextHeight && imageLayer.layerType == layer) return
        if (imageLayer.layerType != layer) imageLayer.setLayerType(layer,null)
        zoom = percent
        baseHeight = nextHeight
        redrawAll()
    }
    private fun drawDesktop(canvas: Canvas) {
        redrawPending.set(false)
        val frame = session.frame ?: return
        val pos = session.cursor
        val scale = min(width.toFloat()/frame.width,maxOf(height,baseHeight).toFloat()/frame.height)*zoom/100f
        fun origin(size: Int, pixels: Int, focus: Float): Float {
            val gap = size - pixels*scale
            return if (gap >= 0) gap/2 else (size/2f - focus*scale).coerceIn(gap,0f)
        }
        val left = origin(width,frame.width,pos.x)
        val top = origin(height,frame.height,pos.y)
        transform.setScale(scale,scale)
        transform.postTranslate(left,top)
        displayScale = scale
        canvas.drawBitmap(frame,transform,brush)
    }
    private fun drawPointer(canvas: Canvas) {
        if (!session.hidden && session.frame != null) {
            val pos = session.cursor
            pointerXY[0] = pos.x
            pointerXY[1] = pos.y
            transform.mapPoints(pointerXY)
            canvas.save()
            canvas.translate(pointerXY[0],pointerXY[1])
            val shape = session.shape
            if (shape != null) {
                canvas.scale(displayScale,displayScale)
                canvas.drawBitmap(shape.bitmap,-shape.x.toFloat(),-shape.y.toFloat(),brush)
            } else {
                val factor = resources.displayMetrics.density*.65f
                canvas.scale(factor,factor)
                brush.color = Color.BLACK
                brush.style = Paint.Style.FILL
                canvas.drawPath(arrow,brush)
                brush.color = Color.WHITE
                brush.style = Paint.Style.STROKE
                brush.strokeWidth = 1.4f
                canvas.drawPath(arrow,brush)
                brush.style = Paint.Style.FILL
            }
            canvas.restore()
        }
    }
    private val taps = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            val frame = session.frame ?: return false
            val inverse = Matrix()
            if (!transform.invert(inverse)) return false
            val xy = floatArrayOf(e.x,e.y)
            inverse.mapPoints(xy)
            if (xy[0] >= 0 && xy[1] >= 0 && xy[0] < frame.width && xy[1] < frame.height) {
                session.move(Offset(xy[0],xy[1]))
                session.click()
                performClick()
            }
            return true
        }
    }).apply { setOnDoubleTapListener(null) }
    override fun onTouchEvent(event: MotionEvent) = taps.onTouchEvent(event)
    override fun performClick(): Boolean { super.performClick(); return true }
    fun keyboard(show: Boolean) {
        if (show) {
            requestFocus()
            ime.showSoftInput(this,InputMethodManager.SHOW_IMPLICIT)
        } else ime.hideSoftInputFromWindow(windowToken,0)
    }
    private fun forwardArrow(event: KeyEvent): Boolean {
        val arrow = DeskKey.arrow(event.keyCode) ?: return false
        // Each repeat is a complete tap. Some IMEs omit the matching key-up.
        if (event.action == KeyEvent.ACTION_DOWN)
            session.modifiedTap(arrow.vk,event.isCtrlPressed,event.isShiftPressed)
        return true
    }
    override fun onKeyDown(keyCode: Int,event: KeyEvent) =
        forwardArrow(event) || super.onKeyDown(keyCode,event)
    override fun onKeyUp(keyCode: Int,event: KeyEvent) =
        forwardArrow(event) || super.onKeyUp(keyCode,event)
    override fun onCheckIsTextEditor() = true
    override fun onCreateInputConnection(out: EditorInfo): InputConnection {
        out.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        out.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or EditorInfo.IME_ACTION_NONE
        out.initialSelStart = 0
        out.initialSelEnd = 0
        return object : BaseInputConnection(this,true) {
            // The editable holds only local composition. Windows owns committed text.
            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                editable?.clear()
                if (text != null) session.type(text)
                return true
            }
            override fun finishComposingText(): Boolean {
                val pending = editable?.toString().orEmpty()
                super.finishComposingText()
                editable?.clear()
                if (pending.isNotEmpty()) session.type(pending)
                return true
            }
            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
                if (!editable.isNullOrEmpty()) return super.deleteSurroundingText(beforeLength,afterLength)
                repeat(beforeLength) { session.tap(8) }
                repeat(afterLength) { session.tap(DeskKey.Delete.vk) }
                return true
            }
            override fun deleteSurroundingTextInCodePoints(beforeLength: Int,afterLength: Int) =
                deleteSurroundingText(beforeLength,afterLength)
            override fun performEditorAction(actionCode: Int): Boolean { session.tap(13); return true }
            override fun sendKeyEvent(event: KeyEvent): Boolean {
                if (forwardArrow(event)) return true
                if (event.action == KeyEvent.ACTION_DOWN) when (event.keyCode) {
                    KeyEvent.KEYCODE_DEL -> session.tap(8)
                    KeyEvent.KEYCODE_ENTER -> session.tap(13)
                    KeyEvent.KEYCODE_FORWARD_DEL -> session.tap(DeskKey.Delete.vk)
                    else -> if (event.unicodeChar > 0) session.type(String(Character.toChars(event.unicodeChar)))
                }
                return true
            }
        }
    }
}
