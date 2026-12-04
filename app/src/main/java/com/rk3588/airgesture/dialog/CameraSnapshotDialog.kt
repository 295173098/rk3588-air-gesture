package com.rk3588.airgesture.dialog

import android.app.Dialog
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.ImageView
import com.rk3588.airgesture.R

/** 展示单张相机快照，再次手掌、关闭按钮或返回键均可关闭。 */
class CameraSnapshotDialog(context: Context) : IDialog {
    private val snapshotDialog = Dialog(context, R.style.MyDialog_Base)
    private val image: ImageView

    init {
        snapshotDialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val content = View.inflate(context, R.layout.dialog_camera_snapshot, null)
        val metrics = context.resources.displayMetrics
        snapshotDialog.setContentView(content, ViewGroup.LayoutParams(
            (metrics.widthPixels * 0.8f).toInt(),
            (metrics.heightPixels * 0.8f).toInt()
        ))
        image = content.findViewById(R.id.snapshot_image)
        content.findViewById<View>(R.id.btn_snapshot_close).setOnClickListener { dismiss() }
        snapshotDialog.setOnDismissListener { image.setImageDrawable(null) }
    }

    override fun getDialog(): Dialog = snapshotDialog

    fun isShow(): Boolean = snapshotDialog.isShowing

    fun show(bitmap: Bitmap) {
        image.setImageBitmap(bitmap)
        showWithPosition()
        setDialogPositionCenter()
    }

    fun dismiss() = snapshotDialog.dismiss()
}
