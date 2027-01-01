# 地图与地点收藏 · `:map`

`:map` 接收巡礼地点，在 Google Maps 上展示单点弹窗或全屏地图，联动地点卡片、收藏和外部地图。它不请求番剧详情或 Anitabi 点位，也不负责照片合成。

## 入口与数据流

- **应用取数**：[BangumiPointsViewModel](../app/src/main/java/com/gaoshiqi/otakumap/detail/viewmodel/BangumiPointsViewModel.kt) 丢弃空 ID，规范化缩略图，并在番剧信息到达后重新绑定点位。[PointsFragment](../app/src/main/java/com/gaoshiqi/otakumap/detail/fragment/PointsFragment.kt) 处理空结果、接口失败与重试；点击地点打开弹窗，点击地图按钮传入不含分组标题的点位列表。
- **单点**：[MapBottomSheetFragment.show](src/main/java/com/gaoshiqi/map/MapBottomSheetFragment.kt) 用 Fragment 参数保存 [LitePoint](src/main/java/com/gaoshiqi/map/data/LitePoint.kt)。仅传经纬度和名称的重载不提供收藏或拍照。完整点位有参考图时可进入[对比相机](../camera/README.md)。
- **全屏**：[MapActivity.start](src/main/java/com/gaoshiqi/map/MapActivity.kt) 通过 Intent 接收点位，空列表直接退出。竖屏底部翻页，横屏[侧栏](src/main/java/com/gaoshiqi/map/widget/PointSidePanel.kt)可点选或在滚动停止时更新选择。卡片与标记共用原列表下标，重建时恢复选中位置。

## 关键规则与失败边界

- `geo` 顺序为纬度、经度。`hasValidGeo()` 只检查长度为 2，不验证坐标范围。全屏地图保留缺坐标的卡片，但不生成标记；选中该卡片只清除原高亮。不能用过滤后的标记序号索引原列表。
- [收藏状态](src/main/java/com/gaoshiqi/map/PointBookmarkViewModel.kt)以 [Room](../room/README.md) 返回的 `{subjectId}_{pointId}` 集合为准。无有效主键时隐藏按钮；未读到数据、读取失败或该键写入中时禁用。缺坐标不能新增收藏，已收藏仍可取消。写入失败会提示并解除该键的锁定；关闭弹窗不取消宿主 Activity 已接收的写入。
- [外部地图](src/main/java/com/gaoshiqi/map/utils/GoogleMapUtils.kt)先尝试 Google Maps 应用，无法解析时改用浏览器，浏览器启动失败则提示。外部跳转不能证明内嵌底图加载成功。

## 验证

在仓库根目录运行；设备部分只对专用模拟器执行，先把 `TEST_SERIAL` 设为该模拟器序列号。

```bash
./gradlew :map:testDebugUnitTest :map:assembleDebugAndroidTest
adb -s "${TEST_SERIAL:?请指定测试模拟器}" install -r -t map/build/outputs/apk/androidTest/debug/map-debug-androidTest.apk
adb -s "${TEST_SERIAL:?请指定测试模拟器}" shell am instrument -w com.gaoshiqi.map.test/androidx.test.runner.AndroidJUnitRunner
```

确认 Gradle 成功且仪器输出 `OK (...)`。[收藏同步测试](src/androidTest/java/com/gaoshiqi/map/BookmarkSyncTest.kt)检查弹窗关闭、重建与外部写入；[侧栏测试](src/androidTest/java/com/gaoshiqi/map/widget/PointSidePanelTest.kt)检查选中位置和局部刷新。另用配置好 Maps 的应用手动核对底图、点击标记与卡片联动，以及外部地图跳转。
