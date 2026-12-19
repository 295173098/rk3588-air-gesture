# gesturelib — 外部图像帧接入

> 当前 Demo 左右快摆验证规则：集合记录每个有效手掌矩形的左上角像素坐标，
> 当前点与最近300ms内最早的点比较，水平位移严格超过250px立即回调左/右，触发后清空集合。
> 不要求五指并拢，不检测上下或 WAVE。识别出静态缩放姿势时清空翻页轨迹。
> 参数为 AppConfig 的 HORIZONTAL_SWIPE_WINDOW_MS / HORIZONTAL_SWIPE_DISTANCE_PX；下文旧动态参数说明留作历史参考。

识别引擎只负责 NPU 推理、手势时序判断、结果回调和动作映射。摄像头由业务方持有；点击 Demo 的“开始识别”仅初始化引擎并等待图像帧，不打开相机，也不启动相机前台服务。

## 统一时间与阈值管理

本应用的调参入口为 `app/src/main/java/com/rk3588/airgesture/config/AppConfig.java`，参数均为带中文注释的 `public static final` 常量，覆盖界面刷新、相机输入尺寸、状态机确认/冷却/轨迹窗口、掌检测和关键点阈值、ROI比例、绘框条件、动作注入时长和root超时。

修改常量后重新编译并重启应用。`App.onCreate` 通过 `createAppGestureTuning()` 调用 `GestureEngine.init(context, tuning)`，把同一份参数传给 Kotlin 状态机及 JNI。NPU 参数会在模型初始化前注入，只有改 Java 常量而未传入 JNI 的问题已避免。

- 先画掌框：`PALM_BOX_LANDMARK_SCORE_THRESHOLD = 0` 保持开启，`PALM_BOX_MIN_WIDTH_RATIO` 控制框的最小宽度。
- 掌检测灵敏度：`PALM_DETECTION_SCORE_THRESHOLD`；降低更易检出，也可能增加误框。
- 后续关键点和手势：`LANDMARK_PRESENCE_THRESHOLD`、`GESTURE_CLASSIFY_SCORE_THRESHOLD`。
- 动作响应：`CONFIRM_FRAMES`、`ACTION_GAP_MS`、`SWIPE_STOP_CONFIRM_MS`、`WAVE_COOLDOWN_MS`。
- 方向快摆（仅五指并拢姿势下检测）：`SWIPE_MIN_SPEED_RATIO_PER_SECOND = 1.3` 与 `SWIPE_DISPLACEMENT_THRESHOLD = 0.12` 同时达标；最多回看 `SWIPE_SAMPLE_WINDOW_MS = 180` 毫秒。速度按实际输入时间计算，单位为图像宽/高比例每秒，并非物理速度。
- 测速防抖：`SWIPE_MIN_SAMPLE_DURATION_MS = 60`、`SWIPE_MIN_MOVE_INTERVALS = 2`、`SWIPE_DIRECTION_CONSISTENCY = 0.8`；通过后仍需停住或回手确认。慢挥不触发方向指令；原有 WAVE 往复回调规则独立保留。
- 静态稳定：`STATIC_GESTURE_STABLE_MIN_MS = 200`、`STATIC_GESTURE_MAX_DISPLACEMENT_RATIO = 0.025`；五指张开/锤子/剪刀手需同一姿势连续多帧、至少200ms且掌心横纵坐标跨度均不超过2.5%（确认帧数分别由 `CONFIRM_FRAMES`、`FIST_CONFIRM_MIN_FRAMES`、`VICTORY_CONFIRM_MIN_FRAMES` 控制），明显移动或送帧断档都会重新等待稳定。只回调（动作 NONE）的静态事件不占用全局动作间隔。
- 姿势与挥动分离：✋ 五指张开 / ✊ 锤子 / ✌️ 剪刀手只做静态姿势检测；方向滑动与挥手仅在 🖐 五指并拢姿势下检测（`GestureId.FLAT`）。挥动中分类器零星误判按闪断容忍，同一新姿势需连续 `POSE_SWITCH_MIN_FRAMES = 3` 帧才切换真实姿势，并取消挂起中的方向滑动。
- 张开/并拢区分：四指伸直时按相邻指尖平均间距相对掌长判定，`FINGER_SPREAD_RATIO = 0.30`（2D/3D 任一达标算张开；张开约0.5倍掌长，并拢约一指宽）。
- 动态优先：五指并拢下达到速度和位移要求时先处理方向事件。动态触发后保持原姿势不会再补发静态指令，稳定切换姿势或离开再出现后解锁。只影响时序事件，原始逐帧分类回调不变。
- 界面刷新和等待提示：`UI_PREVIEW_REFRESH_MS`、`UI_STATUS_REFRESH_EVERY_TICKS`、`UI_WAITING_FRAME_TIMEOUT_MS`。

本应用每次启动以常量为准，覆盖 SharedPreferences 中历史保存的确认帧数、滑动阈值、普通冷却和全局动作间隔；相机/镜像等布尔开关及手势启用配置照常保留。运行过程中原有四项数值调节API仍可使用，下次重启重新采用 AppConfig。

库不依赖 app 模块。`SmParams` 与 `GestureTuning` 中保留的默认值用于独立 AAR 接入兼容；本应用会完整覆盖这些值，日常调参只修改 AppConfig。模型输入形状、关键点索引、颜色和数学换算系数不作为调参项迁移。

root 命令此前的 timeout 参数没有真正限制等待；现在按配置执行超时，并并行读取输出，避免因输出缓冲写满或命令卡住而无限等待。
## 初始化与启停

```kotlin
GestureEngine.init(applicationContext)
GestureEngine.setOnGestureListener(object : GestureListener {
    override fun onFrame(result: FrameResult) {
        // 引擎后台线程；更新 UI 请切换主线程。
        // imageWidth/imageHeight 为旋转后的尺寸，坐标对应旋转、镜像后的画面。
    }
    override fun onGestureTriggered(gesture: Int, dir: Int, defaultAction: GestureAction) {
        // dir: 0无、1上、2下、3左、4右；只识别模式也会回调。
    }
})

// 在业务工作线程执行；模型加载成功返回 true，失败返回 false。
val ready = GestureEngine.startRecognition()
// ready=true 后才送帧；重复启动不会重置正在使用的状态机。


// 结束识别，在工作线程调用；等待当前推理完成并释放 NPU。
GestureEngine.stopRecognition()
```

- `isRunning` 表示引擎是否已就绪，与摄像头是否打开无关。
- `startFrameInput()` / `stopFrameInput()` 为兼容别名，与上述启停完全一致。
- 停止后不接收新帧，排队中的旧帧作废；重新启动会清空时序状态与旧识别结果。
- 相机的开启、关闭和业务后台服务生命周期由宿主管理，库不会接管或关闭宿主摄像头。
- `useFrontCamera` 为旧接口兼容配置，外部送帧模式下不参与选择摄像头。
- `startRecognition()` 返回类型现为 Boolean；更新 AAR 后需重新编译接入方。

## Bitmap 输入

```kotlin
// 业务摄像头/图像处理回调中调用，尺寸不限。
val accepted = GestureEngine.pushFrame(bitmap)

// 原图顺时针旋转90度，再按正向画面水平镜像。
GestureEngine.pushFrame(bitmap, rotation = 90, mirror = true)
```

返回 true 表示已接收，并在返回前复制完像素；随后可以修改、复用或 recycle 原图。复制过程中调用方不可同时修改原图。支持软件 Bitmap，HARDWARE Bitmap 会先复制为软件位图。

## byte[] 输入

```kotlin
// Camera1 的常见格式为 NV21，必须以实际配置为准。
GestureEngine.pushFrame(data, width, height, FrameFormat.NV21)

// Java
// GestureEngine.INSTANCE.pushFrame(data, width, height, FrameFormat.NV21);
```

支持紧密排列、无行尾 padding 的原始像素数据：

| 格式 | 数据布局 | 最小长度 |
|---|---|---|
| NV21 | Y + VU交错 | width × height × 3 / 2 |
| NV12 | Y + UV交错 | width × height × 3 / 2 |
| I420 | Y + U + V平面 | width × height × 3 / 2 |
| RGB888 | R,G,B逐像素 | width × height × 3 |
| RGBA8888 | R,G,B,A逐像素 | width × height × 4 |

YUV420 要求宽高均为正偶数。JPEG、YUYV、含 padding 的单数组帧不能冒充上述格式；需先解码，或使用下面的带 stride 平面接口。YUV 色彩转换沿用原项目的 BT.601 full-range 约定。

`rotation` 支持 0/90/180/270，`mirror` 在旋转后执行；默认 rotation=0，mirror=`GestureEngine.flipH`（默认 false）。预览、关键点和方向判定使用同一份变换后的图像。旋转和镜像参数应由业务方根据相机原始数据和预览约定提供，避免重复变换。

## Camera2 YUV_420_888 平面输入

```kotlin
try {
    val p = image.planes
    GestureEngine.pushYuvFrame(
        p[0].buffer, p[1].buffer, p[2].buffer,
        image.width, image.height,
        p[0].rowStride, p[1].rowStride, p[2].rowStride,
        p[1].pixelStride, p[2].pixelStride,
        rotation = 0, mirror = false
    )
} finally {
    image.close() // pushYuvFrame 返回前已复制，成功或丢帧均可关闭。
}
```

支持 heap/direct ByteBuffer，从各平面的 position 开始读，不修改调用方 position/limit。保留 rowStride/pixelStride，并允许最后一行没有尾部 padding。

## 帧调度与回调

- 忙时直接返回 false，不排队积压，也不复制被丢弃的帧。
- 无效尺寸、长度、stride 或旋转角度返回 false；校验前不会进入 JNI 读取像素。
- 返回 true 只表示接收成功，后续 NPU 错误输出到 `GestureFrameInput` / `GestureNPU` 日志。
- 连续送帧复用完整状态机，能够识别方向滑动、挥手（均需五指并拢姿势）与静态姿势（五指张开、锤子、剪刀手）；一次孤立图片不足以判断动态动作。
- 超过300ms没有帧，或输入尺寸/旋转/镜像变化时，重置轨迹和确认窗口，避免用旧坐标触发动作。
- 回调在引擎工作线程执行，请勿阻塞、等待主线程，或等待其他线程完成引擎启停。
- 停止会与推理和回调串行执行；不要在主线程做耗时启停。

## 单张图片分析

```kotlin
// 连续识别开启或停止时均可使用。单图不经过状态机，不执行手势动作。
GestureEngine.analyzeImage(bitmap) { result ->
    // null 表示推理失败。无手和未分类分别检查 hasHand、gesture。
    if (result != null && result.hasHand) {
        Log.d("Sample", "${result.gestureName}  ${result.inferenceMs} ms")
    }
}
```

异步接口返回前复制图片，回调在后台线程。同步版本同名重载返回 `FrameDetection?`，请在工作线程调用。单帧分析按需加载模型，使用结束可调用 `stopRecognition()` 释放模型。

单图使用原图方向，不继承摄像头水平镜像。单图推理和连续帧串行执行，共用已加载的 NPU 模型，
独立做掌检测并保留视频的跟踪区域、预览与状态机。实时识别过程中无需为单张样图启停引擎。

静态放大对应 `GestureId.ZOOM_IN`（6），静态缩小对应 `GestureId.ZOOM_OUT`（7）。
单图从 `FrameDetection.gesture` 获取结果，`thumbIndexRatio(width, height)` 可提供标定用的归一化指距。
连续输入在 `onGestureTriggered` 中处理 `GestureAction.ZOOM_IN` 和 `ZOOM_OUT`（方向 0）。
同一姿势只执行一次，宿主自行缩放内容。不要同时在 `onFrame` 中重复缩放。

## 动作与权限

```kotlin
GestureEngine.setAction(GestureId.WAVE, null) // 只回调
GestureEngine.setActionHandler { action, gesture, dir ->
    // 返回 true 表示业务已处理；false 使用内置执行器。
    false
}
```

当前仅提供应用内预览，悬浮窗由宿主自行实现。引擎本身不申请 CAMERA、存储、悬浮窗或相机前台服务权限。宿主按自己的相机业务声明权限；全局滑动需要无障碍或 root，拳头确定键需要 root。目前内置 BACK 动作仅打印日志；如需实际返回，可由业务处理器接管。

Demo 由 StartActivity 统一申请相机和无障碍权限，全部就绪后进入主界面；主界面不再检查或申请权限，选图使用系统选择器，无需文件管理权限。内置样图和系统选图都走独立单图分析，返回 Demo 时恢复选图前的识别状态。

## Demo 界面相机送帧（原生 Camera1 byte[]）

相机、无障碍及应用配置的其他权限统一在 StartActivity 处理。进入主界面后不再检查或申请权限。“打开摄像头”按钮直接使用 Android 原生 `android.hardware.Camera`，所有相机代码在 MainActivity 中，没有自定义 CameraController，也不使用 Camera2 / ImageReader。

Camera1 通过 SurfaceView 预览，通过 `setPreviewCallbackWithBuffer` 返回原始 NV21 `byte[] data`，回调中直接投喂识别引擎：

```kotlin
camera.setPreviewCallbackWithBuffer { data, source ->
    try {
        if (data != null && GestureEngine.isRunning) {
            GestureEngine.pushFrame(data, width, height, FrameFormat.NV21,
                rotation = rotation, mirror = mirror)
        }
    } finally {
        // 引擎接收成功时已复制；相机仍有效时归还缓冲以便后续回调复用。
        if (data != null) source.addCallbackBuffer(data)
    }
}
```

上面是集成核心示例；MainActivity 的实际实现还会检查本次相机会话是否仍有效，防止关闭后归还旧缓冲。

- “开始识别”只启动引擎；“打开摄像头”只启动采集，操作顺序不限。未启动引擎时可以看到原生相机预览；引擎启动并收到数据后显示推理画面、手掌框和识别状态。
- 使用3个复用回调缓冲，优先640×480，必要时选择设备支持的预览尺寸；读取实际预览宽高和格式后送帧。
- Camera.open、预览回调和释放都在同一 HandlerThread 执行；引擎忙时丢帧，不做 JPEG/Bitmap 中转。
- 停止识别不关闭相机，关闭相机也不停止引擎。重复点击相机按钮、离开界面、Surface 销毁时释放相机，返回后需重新开启。
- `setDisplayOrientation` 只影响原生预览，不改变回调数据。送帧单独传入旋转和镜像参数，前置默认镜像；开始识别后，预览、手掌框与动作方向使用相同的输入变换。
- 相机缺失、占用、错误或权限被撤销时，保留状态并记录事件；权限问题提示重新进入启动页处理，主界面不会弹出权限请求。
