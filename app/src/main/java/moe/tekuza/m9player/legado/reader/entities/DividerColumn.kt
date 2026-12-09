package moe.tekuza.m9player.legado.reader.entities

import android.graphics.Canvas
import android.graphics.Color
import moe.tekuza.m9player.legado.reader.M9LayoutMode
import moe.tekuza.m9player.legado.reader.page.ContentTextView

/**
 * HTML `<hr>` 分隔线渲染列：横排画居中细横线，竖排画居中细竖线。
 */
internal data class DividerColumn(
    override var start: Float,
    override var end: Float,
    override var sourceStart: Int,
    override var sourceEnd: Int
) : BaseColumn {
    override fun draw(view: ContentTextView, canvas: Canvas, line: TextLine, selected: Boolean) {
        val paint = view.dividerPaint
        paint.color = Color.argb(
            0x66,
            Color.red(view.textColor),
            Color.green(view.textColor),
            Color.blue(view.textColor)
        )
        paint.strokeWidth = (view.resources.displayMetrics.density * 1.2f).coerceAtLeast(1f)
        when (line.layoutMode) {
            M9LayoutMode.HORIZONTAL -> {
                val span = (end - start).coerceAtLeast(1f)
                val inset = span * 0.15f
                val centerY = (line.crossStart + line.crossEnd) * 0.5f
                canvas.drawLine(start + inset, centerY, end - inset, centerY, paint)
            }
            M9LayoutMode.VERTICAL -> {
                val span = (end - start).coerceAtLeast(1f)
                val inset = span * 0.15f
                val glyphRight = (line.lineBottom - line.rubyReservePx).coerceAtLeast(line.lineTop)
                val centerX = (line.lineTop + glyphRight) * 0.5f
                canvas.drawLine(centerX, start + inset, centerX, end - inset, paint)
            }
        }
    }
}
