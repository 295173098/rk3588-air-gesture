package com.rk3588.airgesture

import android.graphics.BitmapFactory
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.viewpager.widget.PagerAdapter
import com.rk3588.airgesture.databinding.ItemRawImagePageBinding

/** 展示 raw 中的图片；根据页面尺寸采样，避免大图以原尺寸解码占用过多内存。 */
internal class RawImagePagerAdapter(private val imageResIds: IntArray) : PagerAdapter() {
    private var currentImage: ImageView? = null

    override fun setPrimaryItem(container: ViewGroup, position: Int, item: Any) {
        val image = ItemRawImagePageBinding.bind(item as View).pageImage
        if (image === currentImage) return
        currentImage = image
        image.scaleX = 1f
        image.scaleY = 1f
    }

    /** 只缩放当前页的图片，页码和操作区保持原尺寸。返回实际百分比。 */
    fun zoom(enlarge: Boolean): Int? {
        val image = currentImage ?: return null
        val step = if (enlarge) 0.25f else -0.25f
        val scale = (image.scaleX + step).coerceIn(0.75f, 2f)
        image.scaleX = scale
        image.scaleY = scale
        return (scale * 100).toInt()
    }

    override fun getCount(): Int = imageResIds.size

    override fun isViewFromObject(view: View, item: Any): Boolean = view === item

    override fun instantiateItem(container: ViewGroup, position: Int): Any {
        val binding = ItemRawImagePageBinding.inflate(LayoutInflater.from(container.context), container, false)
        val resources = container.resources
        val targetWidth = container.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val targetHeight =
            container.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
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
        binding.pageImage.apply {
            contentDescription =
                resources.getString(R.string.pager_image_description, position + 1, count)
            setImageBitmap(BitmapFactory.decodeResource(resources, imageResIds[position], options))
        }
        binding.pagePosition.text = resources.getString(R.string.pager_page_position, position + 1, count)
        container.addView(binding.root)
        return binding.root
    }

    override fun destroyItem(container: ViewGroup, position: Int, item: Any) {
        val page = item as View
        container.removeView(page)
        val image = ItemRawImagePageBinding.bind(page).pageImage
        if (image === currentImage) currentImage = null
        image.setImageDrawable(null)
    }
}
