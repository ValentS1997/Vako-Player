package ru.rikko.music

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs

/** Draws saved positions over Media3's time bar without replacing its normal scrubbing. */
internal class BookmarkMarkerOverlay(
    context: Context,
    private val timeBar: View,
    private val duration: () -> Long,
    private val onSeek: (Long) -> Unit,
    color: Int,
) : View(context) {
    private val density = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = android.graphics.Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private var positions: List<Long> = emptyList()
    private var pressedPosition: Long? = null

    fun setPositions(values: List<Long>) {
        positions = values.filter { it >= 0L }.distinct().sorted()
        invalidate()
    }

    private fun barGeometry(): Triple<Float, Float, Float>? {
        val total = duration()
        if (timeBar.visibility != VISIBLE || timeBar.width <= 0 || total <= 0L) return null
        val bar = IntArray(2)
        val overlay = IntArray(2)
        timeBar.getLocationOnScreen(bar)
        getLocationOnScreen(overlay)
        val left = (bar[0] - overlay[0] + timeBar.paddingLeft).toFloat()
        val width = (timeBar.width - timeBar.paddingLeft - timeBar.paddingRight).toFloat()
        if (width <= 0f) return null
        return Triple(left, (bar[1] - overlay[1] + timeBar.height / 2f), width)
    }

    private fun markerX(position: Long, left: Float, width: Float, total: Long): Float =
        left + (position.coerceIn(0L, total).toDouble() / total * width).toFloat()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val (left, y, width) = barGeometry() ?: return
        val total = duration()
        positions.forEach { position ->
            val x = markerX(position, left, width, total)
            canvas.drawCircle(x, y, 4f * density, fill)
            canvas.drawCircle(x, y, 4f * density, outline)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val geometry = barGeometry()
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val (left, y, width) = geometry ?: return false
                if (abs(event.y - y) > 20f * density) return false
                val total = duration()
                pressedPosition = positions.minByOrNull { abs(markerX(it, left, width, total) - event.x) }
                    ?.takeIf { abs(markerX(it, left, width, total) - event.x) <= 16f * density }
                return pressedPosition != null
            }
            MotionEvent.ACTION_UP -> {
                val target = pressedPosition ?: return false
                pressedPosition = null
                performClick()
                onSeek(target.coerceIn(0L, duration().coerceAtLeast(0L)))
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                val hadPress = pressedPosition != null
                pressedPosition = null
                return hadPress
            }
        }
        return pressedPosition != null
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
