# 图片加载、查看与保存 · `:image`

`:image` 封装 Glide 图片展示、场景缩略图重试、全屏查看和保存到系统相册。具体条目的图片选择、站点 URL 兼容由 `:app` 负责；对比照合成、应用私有相册及其导出走[相机模块](../camera/README.md)。

## 入口与数据流

1. **应用层**：[BangumiGlideModule](../app/src/main/java/com/gaoshiqi/otakumap/glide/BangumiGlideModule.kt) 注册全局网络加载器。[BangumiImageLoaderFactory](../app/src/main/java/com/gaoshiqi/otakumap/glide/BangumiImageLoaderFactory.kt) 将旧 `lain.bgm.tv` HTTP 链接升级为 HTTPS，并修正特定 Anitabi 缩略图参数，兼容历史收藏。不对任意主机一律改写。
2. **列表**：[ImageView 扩展](src/main/java/com/gaoshiqi/image/ImageViewExt.kt)委托 [ImageLoader](src/main/java/com/gaoshiqi/image/ImageLoader.kt) 加载封面、头像、详情或原比例图。封面和详情居中裁剪，头像圆形裁剪；默认缓存源数据，允许内存缓存。巡礼列表用 [loadSceneThumbnail](src/main/java/com/gaoshiqi/image/SceneThumbnail.kt) 同时绑定图片与状态文字。
3. **大图**：调用 [ImageViewerActivity](src/main/java/com/gaoshiqi/image/viewer/ImageViewerActivity.kt) 的 `start` 或 `startWithSharedElement`。全屏请求跳过内存缓存，默认仍缓存源数据。[查看器](src/main/java/com/gaoshiqi/image/viewer/ZoomableImageView.kt)支持双指缩放、双击放大或还原、单击退出；加载成功后可长按打开保存菜单。

## 关键规则与失败边界

- 缩略图每次绑定先移除旧重试动作。地址为空时清掉旧请求，显示占位图和缺图提示；加载失败才提供重试。缩略图和大图的手动重试仅绕过本次磁盘缓存，不清空全局缓存。大图缺失或加载失败也会结束等待转场。
- [ImageSaver](src/main/java/com/gaoshiqi/image/util/ImageSaver.kt) 在 IO 线程取回文件并复制到 `Pictures/OtakuMap`。Android 10 起通过 MediaStore 写入并解除 `IS_PENDING`；Android 9 及以下先申请[写存储权限](src/main/AndroidManifest.xml)，再写文件并通知媒体扫描。
- 保存异常通过 `Result` 返回，界面提示失败。当前按 `.jpg`、`image/jpeg` 标记，但复制的是源文件字节，**不做 JPEG 转码**。写入中断也不保证清理已插入的媒体记录或部分文件。

## 验证

站点兼容和重试测试放在 `:app`。从仓库根目录运行；设备步骤先把 `TEST_SERIAL` 设为专用模拟器序列号。

```bash
./gradlew :image:assembleDebug :app:testDebugUnitTest --tests 'com.gaoshiqi.otakumap.glide.BangumiImageUrlTest' --tests 'com.gaoshiqi.otakumap.utils.AnitabiThumbnailTest'
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
adb -s "${TEST_SERIAL:?请指定测试模拟器}" install -r -t app/build/outputs/apk/debug/app-debug.apk
adb -s "${TEST_SERIAL:?请指定测试模拟器}" install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s "${TEST_SERIAL:?请指定测试模拟器}" shell am instrument -w -e class com.gaoshiqi.otakumap.RetryPresentationTest#thumbnailRetryCanRecoverAndCannotLeakIntoEmptyRow com.gaoshiqi.otakumap.test/androidx.test.runner.AndroidJUnitRunner
```

预期 Gradle 成功且[缩略图回归](../app/src/androidTest/java/com/gaoshiqi/otakumap/RetryPresentationTest.kt)输出 `OK (1 test)`。保存路径需另测：在 API 28 和 API 29 以上的测试环境打开可加载的大图，长按保存，核对相册文件可打开；API 28 另测拒绝权限不写入。
