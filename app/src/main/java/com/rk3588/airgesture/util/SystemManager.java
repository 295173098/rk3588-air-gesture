package com.rk3588.airgesture.util;

import android.os.Debug;

public class SystemManager {

    /***
     * 获取APP内存运行信息
     */
    public static int getAppUseMemory() {
        Debug.MemoryInfo memoryInfo = new Debug.MemoryInfo();
        Debug.getMemoryInfo(memoryInfo);
        return memoryInfo.getTotalPss() / 1024;
    }


}
