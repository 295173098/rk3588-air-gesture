package com.rk3588.airgesture

import android.app.Application
import android.view.Gravity
import com.hjq.toast.Toaster
import com.rk3588.airgesture.config.createAppGestureTuning
import com.rk3588.airgesture.view.WhiteToastCornerStyle
import com.rk3588.gesturelib.GestureEngine

/** Demo 应用: 初始化手势识别库 */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        GestureEngine.init(this, createAppGestureTuning())
        initToaster();
    }


    private fun initToaster() {
        Toaster.init(this)
        Toaster.setStyle(WhiteToastCornerStyle())
        Toaster.setGravity(Gravity.BOTTOM, 0, 100)
    }

}
