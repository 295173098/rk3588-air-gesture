package com.rk3588.airgesture.dialog;

import android.app.Dialog;
import android.view.Window;
import android.view.WindowManager;

import com.rk3588.airgesture.config.DialogConfig;
import com.rk3588.airgesture.util.SystemBarUtil;


public interface IDialog {

    /**
     * 获取 Dialog 实例
     */
    Dialog getDialog();

    /**
     * 设置 Dialog 显示位置
     *
     * @param gravity 重力方向，如 Gravity.TOP, Gravity.CENTER, Gravity.BOTTOM
     * @param yOffset 垂直偏移量（像素）
     */
    default void setDialogPosition(int gravity, int yOffset) {
        Dialog dialog = getDialog();
        if (dialog == null) return;

        Window window = dialog.getWindow();
        if (window == null) return;

        WindowManager.LayoutParams layoutParams = window.getAttributes();
        layoutParams.gravity = gravity;
        layoutParams.y = yOffset;
        window.setAttributes(layoutParams);
    }

    /**
     * 设置 Dialog 显示在屏幕顶部指定百分比位置
     *
     * @param percent 百分比值，范围 0-1，如 0.3 表示距离顶部 30%
     */
    default void setDialogPositionTop(float percent) {
        int yOffset = (int) (DialogConfig.screenHeight * percent);
        setDialogPosition(android.view.Gravity.TOP, yOffset);
    }

    /**
     * 设置 Dialog 显示在屏幕底部指定百分比位置
     *
     * @param percent 百分比值，范围 0-1，如 0.3 表示距离底部 30%
     */
    default void setDialogPositionBottom(float percent) {
        int yOffset = (int) (DialogConfig.screenHeight * percent);
        setDialogPosition(android.view.Gravity.BOTTOM, yOffset);
    }

    /**
     * 设置 Dialog 居中显示
     */
    default void setDialogPositionCenter() {
        setDialogPosition(android.view.Gravity.CENTER, 0);
    }

    /**
     * 显示 Dialog 并自动设置位置
     */
    default void showWithPosition() {
        Dialog dialog = getDialog();
        if (dialog != null) {
            Window window = dialog.getWindow();
            if (window != null) {
                SystemBarUtil.focusNotAle(window);
            }
            dialog.show();
            // 默认显示在屏幕 30% 位置（从顶部算起）
            setDialogPositionTop(0.2f);
            if (window != null) {
                SystemBarUtil.clearFocusNotAle(window);
                SystemBarUtil.hideNavigationBar(window);
            }
        }
    }
}