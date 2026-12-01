#pragma once

// Raw pixel helpers are independent of Android/RKNN and allocate no memory.
namespace frame_pixels {
inline unsigned char clamp(float value) {
    return static_cast<unsigned char>(value < 0 ? 0 : value > 255 ? 255 : value);
}

inline void yuv(unsigned char y, unsigned char u, unsigned char v, unsigned char* rgb) {
    // Match the existing YUV420_888 path (BT.601 full range).
    const float yy = y;
    const float uu = static_cast<int>(u) - 128;
    const float vv = static_cast<int>(v) - 128;
    rgb[0] = clamp(yy + 1.402f * vv);
    rgb[1] = clamp(yy - 0.344136f * uu - 0.714136f * vv);
    rgb[2] = clamp(yy + 1.772f * uu);
}

// Formats: 0 NV21, 1 NV12, 2 I420, 3 RGB888, 4 RGBA8888.
inline void unpack(const unsigned char* src, unsigned char* dst, int w, int h, int format) {
    const int pixels = w * h;
    for (int y = 0; y < h; ++y) {
        for (int x = 0; x < w; ++x) {
            const int i = y * w + x;
            auto* out = dst + i * 3;
            if (format >= 3) {
                const auto* in = src + i * (format == 3 ? 3 : 4);
                out[0] = in[0]; out[1] = in[1]; out[2] = in[2];
            } else if (format == 2) {
                const int uv = (y / 2) * (w / 2) + x / 2;
                yuv(src[i], src[pixels + uv], src[pixels + pixels / 4 + uv], out);
            } else {
                const int uv = pixels + (y / 2) * w + (x / 2) * 2;
                yuv(src[i], src[uv + (format == 0 ? 1 : 0)],
                    src[uv + (format == 0 ? 0 : 1)], out);
            }
        }
    }
}

// Clockwise rotation, then horizontal mirroring in the upright image.
inline void transform(const unsigned char* src, unsigned char* dst, int w, int h,
                      int rotation, bool mirror) {
    const int dw = (rotation == 90 || rotation == 270) ? h : w;
    for (int y = 0; y < h; ++y) {
        for (int x = 0; x < w; ++x) {
            int dx = x, dy = y;
            if (rotation == 90) { dx = h - 1 - y; dy = x; }
            else if (rotation == 180) { dx = w - 1 - x; dy = h - 1 - y; }
            else if (rotation == 270) { dx = y; dy = w - 1 - x; }
            if (mirror) dx = dw - 1 - dx;
            for (int c = 0; c < 3; ++c) dst[(dy * dw + dx) * 3 + c] = src[(y * w + x) * 3 + c];
        }
    }
}
} // namespace frame_pixels
