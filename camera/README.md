# Camera 模块

基于 CameraX + Jetpack Compose 实现的相机模块，采用 MVI 架构，提供拍照、相册浏览、图片查看等功能。

## 功能特性

### 拍照功能
- 4:3 比例拍摄，预览与成片一致
- 前后摄像头切换（带画面定格过渡）
- 点击对焦 + 聚焦框动画
- 双指缩放
- 拍照反馈：快门按钮缩放动画 + 画面定格 + 黑闪效果

### 相册功能
- 网格布局浏览已拍照片
- 长按进入多选模式，支持批量删除
- 照片按时间倒序排列

### 图片查看器
- 左右滑动切换图片
- 双指缩放查看细节
- 单指拖拽浏览放大后的图片
- 智能边缘检测：图片拖到边缘后继续滑动可切换图片
- 双击快速切换缩放状态

## 语言与无障碍

默认资源 `src/main/res/values/strings.xml` 使用英文，`values-zh/strings.xml` 提供中文。普通相机、参考图合成、相册和图片预览的按钮及错误提示均使用资源。多选删除使用 `plurals`，快门提供按钮语义，缩略图提供选择状态。系统照片选择器的语言由 Android 决定。

回归时分别检查中英文的相机授权、参考图加载失败、预览和删除 1 张/多张照片的提示。`app` 的 `PresentationCompatibilityTest` 会检查两种语言的相机入口与删除复数资源，不涉及真机拍摄或删除真实照片。

## 架构设计

```
camera/
├── CameraActivity.kt              # Activity 入口
├── viewmodel/
│   ├── CameraIntent.kt            # 用户意图（MVI - Intent）
│   ├── CameraState.kt             # UI 状态（MVI - State）
│   └── CameraViewModel.kt         # ViewModel（MVI - Model）
├── ui/
│   ├── CameraScreen.kt            # 主屏幕路由
│   ├── CameraPreview.kt           # 相机预览组件
│   ├── CameraControls.kt          # 底部控制栏
│   ├── PhotoPreviewScreen.kt      # 拍照后预览确认
│   ├── GalleryScreen.kt           # 相册网格
│   └── PhotoViewerScreen.kt       # 图片查看器
└── util/
    └── PhotoManager.kt            # 照片存储管理
```

### MVI 数据流

```
用户操作 → CameraIntent → ViewModel.handleIntent() → 更新 CameraUiState → UI 重组
```

## 使用方式

### 启动相机

```kotlin
// 方式1：直接启动 Activity
CameraActivity.start(context)

// 方式2：预热相机（可在 Application 或 Splash 页调用，加速首次打开）
CameraActivity.warmUp(context)
```

### 集成到项目

```kotlin
// app/build.gradle.kts
dependencies {
    implementation(project(":camera"))
}
```

## 技术栈

| 组件 | 技术选型 |
|-----|---------|
| 相机 | CameraX 1.4.1 |
| UI | Jetpack Compose + Material3 |
| 权限 | Accompanist Permissions |
| 图片加载 | Glide Compose |
| 架构 | MVI (Intent → ViewModel → State → UI) |

## 手势交互说明

### 相机预览页
| 手势 | 行为 |
|-----|------|
| 单击画面 | 点击对焦 |
| 双指捏合 | 缩放预览 |

### 图片查看器
| 手势 | 图片状态 | 行为 |
|-----|---------|------|
| 单指左右滑 | 未放大 | 切换图片 |
| 单指左右滑 | 已放大，未到边缘 | 拖拽查看细节 |
| 单指左右滑 | 已放大，到达边缘 | 切换图片 |
| 双指捏合 | 任意 | 缩放图片 |
| 双击 | 未放大 | 放大到 2.5x |
| 双击 | 已放大 | 恢复原始大小 |

## 对比拍照（1.6.0）

- 竖屏上下排列相机与参考图；横向可用空间充足时左右排列。两幅图均保持 16:9，快门获取的同一帧用于定格和合成，前置照片沿用相对冻结帧水平翻转一次的策略，后置及相册照片不额外翻转。预览视图宽度上限为 1920px，保存的是取景帧而非传感器全尺寸 RAW。普通相机仍使用独立的 CameraX 拍照流程。
- [ComparisonImages](src/main/java/com/gaoshiqi/camera/comparison/ComparisonImages.kt) 通过 Glide 处理 EXIF 旋转和镜像、等比缩小，并限制宽高：相册选图 1920×1920、参考图 1280×1280、封面 240×320。小图不放大，选中照片不写入 Glide 内存/磁盘缓存。仅保留有尺寸上限的独立软件位图，释放请求时不会将 UI 正在使用的图片交回位图池。
- [BitmapComposer](src/main/java/com/gaoshiqi/camera/util/BitmapComposer.kt) 直接将源图裁剪区域绘制到目标画布，不回收调用方提供的位图。拍立得默认成图为 1080×1393；封面无法读取时仍可合成。相册选图的「原图」指纠正方向、按上述上限缩放后重新编码的照片，不是源文件的逐字节副本，原文件不会被修改。
- 相册返回早于参考图时，当前会话暂存选图 URI；参考图加载或重试成功后自动合成。退出时清除等待中的选图，URI 已失效则提示重新选择。选图不要求镜头已经出帧。
- 集数去除首尾空白后，只给纯数字加 `EP`。保留 `OP`、`ED`、`MV`、`EP10 ED` 等标签；空值或字符串 `null` 不显示，也不额外添加分隔符。
- 合成期间禁止重复拍照、选图和切换镜头。确认后先进入 `Saving`，保存中不能重拍、重复确认或返回。失败保留当前预览，可直接重试；成功才回传两个文件路径。Activity 配置变化保留预览，不保证进程被杀后恢复。
- [嵌入式入口](src/main/java/com/gaoshiqi/camera/ComparisonCameraModule.kt) 在宿主内为每次打开单独管理 ViewModel 和图片选择回调。宿主配置重建时保持当前会话，关闭后重开同一地点或原地切换地点则开始新会话。保存成功时先交付一组路径，再通知关闭；取消只通知关闭。

## 照片存储

- 存储位置：应用私有目录 `filesDir/camera_photos/`。系统相册导出仍需用户主动选择。
- 普通照片命名为 `IMG_yyyyMMdd_HHmmss.jpg`。对比照按同组唯一前缀分别保存 `_comparison.jpg` 和 `_original.jpg`，JPEG 质量 95。
- [ComparisonPhotoWriter](src/main/java/com/gaoshiqi/camera/util/ComparisonPhotoWriter.kt) 先写两个 `.tmp` 文件并检查压缩结果和长度，再发布为 JPEG。发布和相册列表读取使用同一把锁，失败或检测到取消时只清理本次创建的文件，不覆盖同名旧照片。这是进程内的失败回滚，不是断电或进程被强杀时的文件系统事务。
- [PhotoManager](src/main/java/com/gaoshiqi/camera/util/PhotoManager.kt) 在保存对比照或读取相册列表时尝试清理，进程内同一私有目录每小时至多扫描一次。只清理直接子项中符合新旧暂存命名、修改时间有效且已超过 24 小时的普通单链接文件。写入期间跳过；不跟随符号链接，不清理目录、其他 `.tmp` 或任何 JPEG，即使只剩一张 JPEG 也不会猜测其归属。
- 无需存储权限（Android 10+）
- 注意：卸载应用时照片会被删除

## 对比拍照回归测试

`camera/src/androidTest` 使用独立的 `com.gaoshiqi.camera.test` 测试包。默认测试只读取生成的图片、私有临时目录和测试专用内容 URI；检查 JPEG 的 8 种 EXIF 方向、长图采样、重复合成、回收、保存失败、重试和同名冲突。

[VirtualCameraTest](src/androidTest/java/com/gaoshiqi/camera/comparison/VirtualCameraTest.kt) 按应用自己开放快门的时刻立即取帧，核对重拍、切镜头、双击确认及前后摄像素方向；[EmbeddedCameraTest](src/androidTest/java/com/gaoshiqi/camera/comparison/EmbeddedCameraTest.kt) 使用 Compose 点击和测试图片回调，验证重建后预览仍在、关闭重开和替换点位后不会重放旧结果。两个用例默认不启用摄像头。仅在自建测试 AVD 使用 `-camera-front emulated -camera-back emulated` 启动、确认未关联真实摄像头后，显式指定模拟器并传入 `-e emulatedCamera true`。例如：

```bash
./gradlew :camera:assembleDebugAndroidTest
adb -s "$TEST_SERIAL" install -r -t camera/build/outputs/apk/androidTest/debug/camera-debug-androidTest.apk
adb -s "$TEST_SERIAL" shell pm grant com.gaoshiqi.camera.test android.permission.CAMERA
adb -s "$TEST_SERIAL" shell am instrument -w -e emulatedCamera true com.gaoshiqi.camera.test/androidx.test.runner.AndroidJUnitRunner
adb -s "$TEST_SERIAL" shell pm revoke com.gaoshiqi.camera.test android.permission.CAMERA
```

可附加 `-e expectedOrientation portrait` 或 `-e expectedOrientation landscape` 核对实际 Activity 方向。检查 `VirtualCameraTest` 和 `EmbeddedCameraTest` 确实执行，且测试报告无失败，不要只依赖 ADB 退出码。真实手机前后摄画面方向、低内存和系统图片选择器授权仍需实机验收。

## 权限要求

```xml
<uses-permission android:name="android.permission.CAMERA" />
<uses-feature android:name="android.hardware.camera" android:required="false" />
```

## 关键实现细节

### 拍照画面定格
使用 `PreviewView.bitmap` 在拍照瞬间捕获当前帧，覆盖在预览上方，避免用户看到拍照后的画面卡顿。

### 摄像头切换过渡
对比相机切换时保留旧帧用于过渡，为新镜头创建独立的 `PreviewView`，使用 `COMPATIBLE` 模式。只有新视图收到 `STREAMING` 且参考图就绪时才允许拍照，绑定完成、旧视图回调或超时都不能启用快门。切换失败或等待超过 10 秒时允许切回其他镜头。

### 图片查看器边缘检测
```kotlin
val atLeftEdge = offsetX >= maxOffsetX   // 图片已拖到最左
val atRightEdge = offsetX <= -maxOffsetX // 图片已拖到最右
val shouldPassToPager = (atLeftEdge && swipingRight) || (atRightEdge && swipingLeft)
```
当图片到达边缘且继续向外滑动时，不消费事件，让 HorizontalPager 处理页面切换。
