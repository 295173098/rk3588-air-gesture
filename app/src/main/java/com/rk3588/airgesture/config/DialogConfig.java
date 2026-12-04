package com.rk3588.airgesture.config;

public class DialogConfig {

    public static int screenWidth = 2160;
    public static int screenHeight = 3840;


    public static void setScreenWidth(int width) {
        screenWidth = width;
    }

    public static void setScreenHeight(int height) {
        screenHeight = height;
    }

    public static int getDialogWidth() {
        if (screenWidth > screenHeight) {
            //横屏
            return screenWidth / 3;
        }
        return screenWidth * 3 / 5;
    }

}
