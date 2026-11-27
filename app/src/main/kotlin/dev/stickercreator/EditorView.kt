package dev.stickercreator

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import dev.stickercreator.engine.PixelOps
import dev.stickercreator.engine.StickerRules

/**
 * Lienzo cuadrado de 512x512 (mostrado a escala). Lo que queda fuera se recorta.
 * El borrado modifica la imagen original, así se puede seguir moviéndola después.
 */
class EditorView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    enum class Mode { MOVE, COLOR, BRUSH }

    var mode = Mode.MOVE
    var tolerance = 30

    private var image: Bitmap? = null
    private var undo: Bitmap? = null
    private val place = Matrix() // de la imagen al lienzo de 512
    private var lastX = 0f
    private var lastY = 0f
    private var multiTouch = false

    private val smooth = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val checker = Paint()
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    }

    private val zoom = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                if (mode != Mode.MOVE) return true
                val k = canvasScale()
                place.postScale(
                    detector.scaleFactor, detector.scaleFactor,
                    detector.focusX / k, detector.focusY / k,
                )
                invalidate()
                return true
            }
        },
    )

    fun setImage(source: Bitmap) {
        // Copia ARGB con canal alfa: un JPEG no admite transparencia tal como se decodifica.
        val copy = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        Canvas(copy).drawBitmap(source, 0f, 0f, null)
        image = copy
        undo = null
        center()
    }

    fun center() {
        val bitmap = image ?: return
        val side = StickerRules.SIDE.toFloat()
        val scale = (side - 2 * MARGIN) / maxOf(bitmap.width, bitmap.height)
        place.setScale(scale, scale)
        place.postTranslate((side - bitmap.width * scale) / 2, (side - bitmap.height * scale) / 2)
        invalidate()
    }

    fun undo() {
        val previous = undo ?: return
        image = previous
        undo = null
        invalidate()
    }

    /** El resultado de 512x512 con transparencia. */
    fun render(): Bitmap? {
        val bitmap = image ?: return null
        val out = Bitmap.createBitmap(StickerRules.SIDE, StickerRules.SIDE, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(bitmap, place, smooth)
        return out
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val side = minOf(MeasureSpec.getSize(widthSpec), MeasureSpec.getSize(heightSpec))
        setMeasuredDimension(side, side)
    }

    private fun canvasScale() = width.toFloat() / StickerRules.SIDE

    override fun onDraw(canvas: Canvas) {
        val cell = width / 16f
        for (y in 0 until 16) for (x in 0 until 16) {
            checker.color = if ((x + y) % 2 == 0) Color.DKGRAY else Color.GRAY
            canvas.drawRect(x * cell, y * cell, (x + 1) * cell, (y + 1) * cell, checker)
        }
        val bitmap = image ?: return
        canvas.save()
        canvas.clipRect(0, 0, width, height)
        canvas.scale(canvasScale(), canvasScale())
        canvas.drawBitmap(bitmap, place, smooth)
        canvas.restore()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (image == null) return false
        parent.requestDisallowInterceptTouchEvent(true)
        zoom.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                multiTouch = false
                lastX = event.x
                lastY = event.y
                if (mode == Mode.BRUSH) {
                    saveUndo()
                    erase(event.x, event.y, event.x, event.y)
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> multiTouch = true
            MotionEvent.ACTION_MOVE -> if (!multiTouch) {
                if (mode == Mode.MOVE) {
                    val k = canvasScale()
                    place.postTranslate((event.x - lastX) / k, (event.y - lastY) / k)
                    invalidate()
                } else if (mode == Mode.BRUSH) {
                    erase(lastX, lastY, event.x, event.y)
                }
                lastX = event.x
                lastY = event.y
            }
            MotionEvent.ACTION_UP -> if (!multiTouch && mode == Mode.COLOR) eraseColor(event.x, event.y)
        }
        return true
    }

    private fun toImage(x: Float, y: Float): FloatArray? {
        val inverse = Matrix()
        if (!place.invert(inverse)) return null
        val point = floatArrayOf(x / canvasScale(), y / canvasScale())
        inverse.mapPoints(point)
        return point
    }

    private fun saveUndo() {
        undo = image?.copy(Bitmap.Config.ARGB_8888, true)
    }

    private fun erase(fromX: Float, fromY: Float, toX: Float, toY: Float) {
        val bitmap = image ?: return
        val a = toImage(fromX, fromY) ?: return
        val b = toImage(toX, toY) ?: return
        val radius = toImage(toX + BRUSH_DP * resources.displayMetrics.density, toY) ?: return
        brush.strokeWidth = 2 * Math.hypot((radius[0] - b[0]).toDouble(), (radius[1] - b[1]).toDouble()).toFloat()
        // Un trazo de longitud cero no se dibuja en todos los dispositivos.
        Canvas(bitmap).drawLine(a[0], a[1], b[0] + 0.01f, b[1], brush)
        invalidate()
    }

    private fun eraseColor(x: Float, y: Float) {
        val bitmap = image ?: return
        val point = toImage(x, y) ?: return
        if (point[0] < 0 || point[1] < 0) return
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        if (PixelOps.eraseConnected(pixels, w, h, point[0].toInt(), point[1].toInt(), tolerance)) {
            saveUndo()
            bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
            invalidate()
        }
    }

    private companion object {
        const val MARGIN = 16f
        const val BRUSH_DP = 14f
    }
}
