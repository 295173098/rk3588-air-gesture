#include "../../main/jni/frame_pixels.h"

// Freestanding entry point: can run on a host without Android/RKNN.
extern "C" int run_frame_pixel_tests() {
    unsigned char image[18], result[18];
    for (int i = 0; i < 6; ++i) for (int c = 0; c < 3; ++c) image[i * 3 + c] = i + 1;
    const int rotations[] = {0, 90, 180, 270};
    const int expected[4][6] = {{1,2,3,4,5,6}, {5,3,1,6,4,2}, {6,5,4,3,2,1}, {2,4,6,1,3,5}};
    for (int r = 0; r < 4; ++r) {
        for (int mirror = 0; mirror < 2; ++mirror) {
            frame_pixels::transform(image, result, 2, 3, rotations[r], mirror);
            const int width = r % 2 ? 3 : 2;
            for (int i = 0; i < 6; ++i) {
                const int index = mirror ? (i / width) * width + width - 1 - i % width : i;
                for (int c = 0; c < 3; ++c) if (result[i * 3 + c] != expected[r][index]) return 1 + r;
            }
        }
    }
    const unsigned char rgba[] = {10,20,30,77,40,50,60,88};
    const unsigned char rgb[] = {10,20,30,40,50,60};
    frame_pixels::unpack(rgba, result, 2, 1, 4);
    for (int i = 0; i < 6; ++i) if (result[i] != rgb[i]) return 10;
    frame_pixels::unpack(rgb, result, 2, 1, 3);
    for (int i = 0; i < 6; ++i) if (result[i] != rgb[i]) return 11;
    const unsigned char nv21[] = {81,81,81,81,81,81,81,81,240,90,16,128};
    const unsigned char nv12[] = {81,81,81,81,81,81,81,81,90,240,128,16};
    const unsigned char i420[] = {81,81,81,81,81,81,81,81,90,128,240,16};
    unsigned char a[24], b[24], c[24];
    frame_pixels::unpack(nv21, a, 4, 2, 0);
    frame_pixels::unpack(nv12, b, 4, 2, 1);
    frame_pixels::unpack(i420, c, 4, 2, 2);
    for (int i = 0; i < 24; ++i) if (a[i] != b[i] || a[i] != c[i]) return 12;
    if (a[0] != 238 || a[1] != 14 || a[2] != 13) return 13;
    if (a[6] != 0 || a[7] != 160 || a[8] != 81) return 14;
    return 0;
}

#ifdef FRAME_PIXELS_TEST_MAIN
int main() { return run_frame_pixel_tests(); }
#endif
