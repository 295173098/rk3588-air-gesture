<div align="center">

# rk3588-air-gesture

**RK3588 NPU 隔空手势控制 · Android AAR 库 + Demo**

使用 RK3588 的 6 TOPS NPU 实时识别摄像头手势：
✋ 五指张开 / ✊ 锤子 / ✌️ 剪刀手 / 张开放大 / 捏合缩小（静态）· 水平挥动翻页

[English](README_en.md) | 中文

`非商业授权 · 个人免费使用`

</div>

---

## 当前源码：外部送帧识别

`startRecognition()` 现在仅初始化 NPU 和状态机，等待业务方提供图像帧，不打开摄像头。启动成功返回 true；在工作线程调用启停。

```kotlin
GestureEngine.init(context)
// 工作线程中初始化，返回 true 后持续送帧：
val ready = GestureEngine.startRecognition()
GestureEngine.pushFrame(bitmap)
GestureEngine.pushFrame(data, width, height, FrameFormat.NV21) // 必须匹配真实格式
GestureEngine.stopRecognition()
```

支持 Bitmap、NV21/NV12/I420/RGB888/RGBA8888 byte[]、带 stride 的 YUV 平面，以及旋转和镜像。忙时丢帧；接收成功时已复制数据，返回后可立即复用原缓冲区。详见 [外部帧接入指南](gesturelib/README_FRAME_INPUT.md)。历史 Releases 的 APK/AAR 与截图尚未更新为该流程。

## ✨ 功能特性

- **NPU 实时推理**：MediaPipe 手部模型（掌检测 + 21 关键点）转 RKNN fp16，
  单帧 30~40ms，应用内预览显示骨架
- **静态姿势**：五指张开、锤子、剪刀手、张开放大、捏合缩小
- **单图验证**：点击剪刀、锤子、布核对内置样本，或点「选图验证」分析设备上的图片
- **张开/并拢自动区分**：四指伸直时按相邻指尖平均间距相对掌长判定张开还是并拢，阈值可调
- **方向快摆判定**：短窗口内速度和位移同时达标，停住或回手后触发方向滑动；慢挥不触发方向指令
- **静态/动态分离**：静态姿势需连续确认且掌心位置稳定才触发且只触发一次；
  挥动仅在五指并拢姿势下进行，稳定切到静态姿势立即取消挂起中的方向滑动
- **封装为 AAR 库**：四类 API（启停识别 / 实时回调 / 动作映射 / 算法帧输入），
  一行代码集成到任何 App
- **算法帧输入**：不接相机也能用 —— 一张 `Bitmap` 图片或外部 YUV 帧直接送 NPU，
  推理结果通过回调返回（手势 / 置信度 / 21 关键点 / 掌框 / 耗时），
  连续帧模式复用完整时序状态机
- **可配置**：每个手势可单独设为「只识别不动作」或重映射；全局动作间隔防误触
- **root 增强**：按键注入（确定/返回）、无障碍/权限自动授权
- **权限引导页**：StartActivity 统一处理 相机 / 无障碍，缺失项一键跳转授权

## 🆕 更新摘要（v1.3.0）

- **算法帧输入**：图片 / 外部 YUV 帧直接送入 NPU，结果通过回调返回（手势 / 置信度 / 21 关键点 / 掌框 / 耗时）
- **权限引导页**：新增 `StartActivity` 启动页，集中申请 文件管理、悬浮窗、无障碍、相机权限，全部就绪后「进入APP」
- **权限请求库**：接入权限请求库，无障碍服务支持主动跳转开启
- **修复**：算法帧与相机切换时 RGB 缓冲越界（同尺寸但缓冲为空导致越界写）
- **发布**：[v1.3.0](https://github.com/295173098/rk3588-air-gesture/releases/tag/v1.3.0)（APK + AAR）

## 📖 图文使用教程

### 第 1 步 · 安装与授权

从 [Releases](https://github.com/295173098/rk3588-air-gesture/releases) 下载 `app-debug.apk` 安装：

```bash
adb install -r app-debug.apk
```

首次打开 App 会进入**权限引导页**，统一检查并授权（相机 / 无障碍），
全部开启后点「**进入APP**」：

![权限引导页](docs/images/ui-permission.png)

> 无障碍服务必须开启，否则「返回 / 滑动 / 确定」等全局注入动作不会生效。

### 第 2 步 · 开始识别

点「**开始识别**」—— 只初始化 NPU 引擎，等待业务方送帧（可在 logcat 看到
`GestureNPU: init OK`）。收到外部图像帧后，底部预览才显示画面与骨架。

### 第 3 步 · 应用内预览

外部帧送入引擎后，主界面显示图像、骨架、手势状态和事件日志。悬浮窗由接入方后续自行实现。

### 第 4 步 · 对着摄像头做手势

距镜头 40~60cm，掌心正对镜头。默认手势表：

| 姿势 | 方式 | 功能 | 说明 |
|------|------|------|------|
| 四指并拢伸直，拇指向侧面张开 | 静置保持 | 放大 | Demo 当前页图片增加 25 个百分点 |
| 拇指尖与食指尖在掌外相碰 | 静置保持 | 缩小 | Demo 当前页图片减少 25 个百分点 |
| ✋ 五指张开 | 静置保持 | 静态识别回调 | 只回调不动作，`setAction` 可重映射 |
| ✊ 锤子 | 静置保持 | 确定 | 焦点 OK 键（需 root） |
| ✌️ 剪刀手 | 静置保持 | 返回 | 当前仅记录事件，可由业务处理器接管 |
| 🖐 五指并拢 | 向上快摆 | 向上滑动 | 速度、位移同时达标 + 停住/回手确认 |
| 🖐 五指并拢 | 向下快摆 | 向下滑动 | 刷视频、滚动列表 |
| 🖐 五指并拢 | 向左快摆 | 向左滑动 | 左右翻页 |
| 🖐 五指并拢 | 向右快摆 | 向右滑动 | |
| 🖐 五指并拢 | 左右往复摆动 | 挥手事件 | 只回调不动作，`setAction` 可重映射 |

**Demo 缩放**：两种姿势都能独立触发。手保持稳定至少 200 ms 且达到确认帧数后缩放一次。
同一姿势保持不连发，再次操作可先把手移出画面或稳定换姿势。全局动作间隔默认 1 秒。
图片以中心为基准，范围 75%～200%，翻页恢复 100%。五指扇形张开仍识别为「布」。
缩放帧会清除水平翻页轨迹。当前 Demo 只按掌框水平位移翻页，详见 [帧输入说明](gesturelib/README_FRAME_INPUT.md)。

> 以下是独立状态机的挥动规则。静态姿势只做姿势识别，挥动（方向滑动/挥手）
> 只在五指并拢姿势下进行。四指伸直时按相邻指尖平均间距相对掌长区分张开/并拢
> （`FINGER_SPREAD_RATIO`，张开约0.5倍掌长，并拢约一指宽）。
> 方向快摆默认检查最近180ms：主轴位移至少0.12、平均速度至少1.3画面比例/秒，
> 测速跨度至少60ms、至少两段显著移动，主轴净位移/路径长度至少0.8。
> 停住130ms或回手确认后触发；达到快摆条件的大幅往复也可能产生方向事件。
> WAVE仍按原有往复规则回调，默认不执行动作。
> 静态姿势需连续稳定至少200ms，整个确认区间横纵坐标跨度均不超过画面宽/高的2.5%，
> 并分别满足3/6/6帧确认（张开/锤子/剪刀手）；明显移动会重新等待稳定。
> 挥动期间分类器零星误判按闪断容忍不打断轨迹；同一新姿势连续达标
> （`POSE_SWITCH_MIN_FRAMES`）才切换并取消挂起中的方向滑动。
> 触发动态事件后，保持同一姿势停住不会紧接着再发静态指令，
> 需稳定切换到另一姿势或手离开后重新出现才解锁。
> 参数集中在AppConfig.java，需结合距离、送帧频率和实际掌框噪声调试；
> 手势映射可在 App 内逐项开关（关 = 只识别不动作），
> 库集成方可用 `setAction` / `setActionHandler` 任意重映射。

### 第 5 步 · 作为库集成（可选）

把 `gesturelib-1.3.0-release.aar`（见 Releases）放进你的工程：

```kotlin
dependencies { implementation(files("libs/gesturelib-release.aar")) }

GestureEngine.init(context)
GestureEngine.startRecognition()
GestureEngine.setOnGestureListener(object : GestureListener { /* 实时回调 */ })
GestureEngine.setAction(GestureId.WAVE, null)          // 只识别不动作
GestureEngine.setAction(GestureId.FIST, GestureAction.BACK)  // 重映射动作
```

完整 API 见 [INTEGRATION 文档](gesturelib/README_API.md) 或 demo 源码 `app/`。

### 第 6 步 · 算法帧输入（图片 / 外部帧 → NPU → 回调）

在 Demo 中点击「剪刀」「锤子」「布」会读取对应的内置图片，显示样图、预期匹配情况、实际手势、关键点置信度和推理耗时。
点击「选图验证」可选择任意一张照片。选图识别只显示结果，不触发翻页、截图、弹窗或缩放。
实时识别开启时也可以验图。关键点置信度表示模型检测到手部关键点的把握程度，不是手势分类准确率。

**静态缩放标定**：继续使用现有 RKNN 模型提取 21 个关键点，不需要动作视频或重新训练模型。
使用腕到中指根部的距离作为掌长。按两张参考图手工估计的关键点，拇指尖到食指尖的距离约为掌长的 1.45 和 0.09 倍。
运行 `python tools/calibrate_zoom.py` 可复现初始阈值（张开 ≥ 1.10，捏合 ≤ 0.30），两者之间不触发缩放。
分类器还会检查四指张开程度和指尖是否位于掌外，减少与布、锤子混淆。

若要按实际摄像头标定，在「选图验证」中分别记录几张张开和捏合照片的「指距 / 掌长」，
例如 `python tools/calibrate_zoom.py --open 1.35 1.40 1.45 --pinch 0.08 0.10 0.12`。
脚本按两组中位数留出中间缓冲区，只打印建议值。将结果写入 `AppConfig.java` 并重新编译即可。
以下为应用调用示例。

```kotlin
GestureEngine.init(context)

// 单帧: 图片 → NPU → 回调 (异步, 回调在后台线程)
GestureEngine.analyzeImage(bitmap) { r ->
    if (r != null && r.hasHand) {
        Log.i("Demo", "${r.gestureName} score=${r.score} ${r.inferenceMs}ms")
        val landmarks = r.landmarks      // 21×3, 图像归一化坐标
    }
}

// 同步版 (勿在主线程调用)
val result: FrameDetection? = GestureEngine.analyzeImage(bitmap)

// 连续外部帧 (业务摄像头 / 视频流)：startFrameInput 是 startRecognition 的兼容别名
GestureEngine.startFrameInput()
GestureEngine.pushFrame(bitmap)      // 每帧调用; 上一帧未处理完时自动丢帧
GestureEngine.pushYuvFrame(y, u, v, width, height,
    yStride, uStride, vStride, uPixelStride, vPixelStride)
GestureEngine.stopFrameInput()
```

回调结果 `FrameDetection`：

| 字段 | 说明 |
|------|------|
| `hasHand` | 本帧是否检测到手 |
| `gesture` / `gestureName` | 静态手势 id / 名称 |
| `score` | landmark 置信度 0..1 |
| `openFingers` | 伸直手指数 0..5 |
| `palmX/Y/W/H` | 掌心框（图像归一化） |
| `landmarks` | 21×3 关键点（x,y,z 归一化） |
| `inferenceMs` | 单帧 NPU 耗时 |

> 连续帧模式复用完整时序状态机：`onFrame` / `onGestureTriggered` 照常回调，
> 动作映射同样生效，只是帧来源从相机换成调用方。
> 所有连续识别均使用外部帧，不打开相机；`startRecognition()` 与 `startFrameInput()` 等价。
> 输入帧尺寸不限（内部 letterbox），坐标按输入帧宽高归一化。

## 🔨 自行构建

```bash
git clone https://github.com/295173098/rk3588-air-gesture.git
cd rk3588-air-gesture
./gradlew :app:assembleDebug          # Demo APK
./gradlew :gesturelib:assembleRelease # 库 AAR
```

依赖：JDK 17 · Android SDK 34 · NDK 26.3 · CMake 3.22.1（模型转换见 `tools/model_convert/`）

## 🧠 技术原理

```
相机 YUV420_888 / Bitmap 图片 / 外部 YUV 帧 → JNI: →RGB → letterbox 192
  → palm_detection.rknn (NPU) → 2016 anchors 解码 + NMS
  → 旋转 ROI → hand_landmark.rknn (NPU 224×224) → 21 关键点
  → 几何分类静态姿势 (五指张开/锤子/剪刀手/五指并拢/放大/缩小) + 掌心轨迹
  → 时序状态机 (确认帧/冷却/停止确认/折返计数)
      ├─ 方向滑动 (仅五指并拢): 短窗口速度+位移+同向性达标，停住/回手确认 → 4 方向滑动
      ├─ 挥手 (仅五指并拢): X 轴往复摆动 (折返 ≥2 次) → 事件回调
      ├─ 静态识别: 五指张开只回调 · 锤子确定 (root keyevent 23) · 剪刀手返回 (globalBack/keyevent 4)
```

相机帧与算法帧共用同一套 RGB 推理核心（JNI 内串行化），
单张图片分析独立做掌检测，完成后恢复视频跟踪 ROI，不改写连续预览。

解码数学严格对齐 MediaPipe 官方源码（SSD anchors / box decode / ROI 变换）。

## 📁 目录结构

```
gesturelib/   库模块（可单独发布 AAR）
app/          Demo App
tools/        模型转换脚本 (rknn-toolkit2)
docs/images/  教程配图
```

## 📄 许可证

本项目采用 [非商业授权 · 个人免费使用协议](LICENSE)：
个人学习、研究、爱好者使用**免费**；任何商业用途需事先取得作者书面授权。

## 🙏 致谢

[MediaPipe Hands](https://github.com/google-ai-edge/mediapipe) ·
[airockchip rknn-toolkit2](https://github.com/airockchip/rknn-toolkit2) ·
[PINTO0309 相关研究](https://github.com/PINTO0309)
