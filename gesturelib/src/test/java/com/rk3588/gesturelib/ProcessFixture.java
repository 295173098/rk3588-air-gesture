package com.rk3588.gesturelib;

/** Small subprocess for output-draining and timeout tests; no Android/root required. */
public final class ProcessFixture {
    public static void main(String[] args) throws Exception {
        if (args[0].equals("sleep")) {
            Thread.sleep(10000);
        } else {
            for (int i = 0; i < 20000; i++) System.out.println("line " + i);
        }
    }
}
