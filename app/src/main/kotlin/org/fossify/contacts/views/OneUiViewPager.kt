package org.fossify.contacts.views

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import org.fossify.commons.views.MyViewPager

/**
 * The main pager. With the Samsung One UI style home there is no bottom bar, so swiping between pages is turned off:
 * Favourites and Groups are opened from the top of the contacts list instead.
 */
class OneUiViewPager(context: Context, attrs: AttributeSet) : MyViewPager(context, attrs) {
    var swipeEnabled = true

    override fun onInterceptTouchEvent(ev: MotionEvent) = swipeEnabled && super.onInterceptTouchEvent(ev)

    override fun onTouchEvent(ev: MotionEvent) = swipeEnabled && super.onTouchEvent(ev)
}
