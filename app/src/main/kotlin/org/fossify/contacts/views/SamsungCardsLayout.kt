package org.fossify.contacts.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import android.widget.RelativeLayout

/**
 * Samsung One UI style edit screen: draws a white rounded card behind each group of fields
 * (name, phone numbers, emails, ...), so every group looks like its own card on the grey page.
 * The fields themselves stay in one RelativeLayout, so the existing edit screen logic is untouched.
 */
class SamsungCardsLayout(context: Context, attrs: AttributeSet) : RelativeLayout(context, attrs) {
    private var sections: List<List<View>> = emptyList()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val radius = dp(26f)
    private val verticalPadding = dp(8f)

    var cardColor: Int
        get() = paint.color
        set(value) {
            paint.color = value
            invalidate()
        }

    init {
        setWillNotDraw(false)
    }

    /** Each list holds the ids of the views that share one card. Hidden views are skipped, an empty group draws no card. */
    fun setSections(groups: List<List<Int>>) {
        sections = groups.map { ids -> ids.mapNotNull { findViewById<View>(it) } }
        invalidate()
    }

    override fun dispatchDraw(canvas: Canvas) {
        val left = paddingLeft.toFloat()
        val right = (width - paddingRight).toFloat()
        sections.forEach { views ->
            val shown = views.filter { it.visibility == View.VISIBLE && it.height > 0 }
            if (shown.isEmpty()) return@forEach
            val top = shown.minOf { it.top } - verticalPadding
            val bottom = shown.maxOf { it.bottom } + verticalPadding
            rect.set(left, top, right, bottom)
            canvas.drawRoundRect(rect, radius, radius, paint)
        }
        super.dispatchDraw(canvas)
    }

    private fun dp(value: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)
}
