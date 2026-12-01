package com.rk3588.airgesture

import android.graphics.BitmapFactory
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.viewpager.widget.PagerAdapter

/** 展示 raw 中的图片；根据页面尺寸采样，避免大图以原尺寸解码占用过多内存。 */
internal class RawImagePagerAdapter(private val imageResIds: IntArray) : PagerAdapter() {
    override fun getCount(): Int = imageResIds.size

    override fun isViewFromObject(view: View, item: Any): Boolean = view === item

    override fun instantiateItem(container: ViewGroup, position: Int): Any {
        val resources = container.resources
        val targetWidth = container.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val targetHeight = container.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(resources, imageResIds[position], bounds)
        val scale = maxOf(
            bounds.outWidth.toFloat() / targetWidth.coerceAtLeast(1),
            bounds.outHeight.toFloat() / targetHeight.coerceAtLeast(1)
        )
        val options = BitmapFactory.Options().apply {
            inScaled = false
            inSampleSize = 1
            while (inSampleSize * 2 <= scale) {
                inSampleSize *= 2
            }
        }
        val image = ImageView(container.context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = resources.getString(R.string.pager_image_description, position + 1, count)
            setImageBitmap(BitmapFactory.decodeResource(resources, imageResIds[position], options))
        }
        container.addView(image)
        return image
    }

    override fun destroyItem(container: ViewGroup, position: Int, item: Any) {
        val image = item as ImageView
        container.removeView(image)
        image.setImageDrawable(null)
    }
}
