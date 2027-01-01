# App · 页面与业务流程

[开发文档](../docs/README.md) · [导航图](src/main/res/navigation/main_nav_graph.xml) · [应用清单](src/main/AndroidManifest.xml)

`app` 负责把番剧、巡礼地点、收藏和照片串成用户流程。要改变“点哪里、显示什么、失败后怎么恢复”，先从下面的页面入口找；数据库迁移、地图渲染、取景和图像读写分别在独立模块维护。

## 启动与首页

[BangumiApplication](src/main/java/com/gaoshiqi/otakumap/BangumiApplication.kt) 初始化番剧收藏、地点收藏和最近浏览的 Repository，并给 Crashlytics 记录当前页面。[MainTabActivity](src/main/java/com/gaoshiqi/otakumap/MainTabActivity.kt) 绑定同一个 NavController，紧凑窗口用底部导航，中、大窗口改用侧栏。启动画面结束不代表网络数据已到达。

| 主导航 | 业务入口与行为 |
|---|---|
| [排行](src/main/java/com/gaoshiqi/otakumap/homepage/RankingFragment.kt) | 默认首页。排行和详情评论共用 [PageLoader](src/main/java/com/gaoshiqi/otakumap/utils/PageLoader.kt) 的分页规则，各自持有状态。首屏失败展示错误，后续失败保留已有内容。 |
| [放送表](src/main/java/com/gaoshiqi/otakumap/homepage/ScheduleFragment.kt) | 周一到周日，默认选中当天。七天共享宿主的 [CalendarViewModel](src/main/java/com/gaoshiqi/otakumap/schedule/CalendarViewModel.kt)，不要为各页分别请求整周。 |
| [番剧收藏](src/main/java/com/gaoshiqi/otakumap/collection/v2/viewmodel/CollectionViewModel.kt) | 全部、在看、想看、看过、搁置分别订阅本地数据。状态和观看进度由 Repository 写入；排序在各列表中按名称或收藏时间进行。 |
| [圣地收藏](src/main/java/com/gaoshiqi/otakumap/savedpoints/MySavedPointsFragment.kt) | 收藏的是作品中的地点，不等于收藏作品。跨页面一致性见 [Room 规则](../room/README.md)。 |
| [设置](src/main/java/com/gaoshiqi/otakumap/homepage/SettingsFragment.kt) | 版本号取当前安装包；隐私政策交给外部浏览器。开发工具入口受 Debug 构建条件限制，不能仅凭入口隐藏判断打包内容。 |

## 搜索：什么时候用输入框，什么时候用上次请求？

排行和放送表都能打开[正式搜索页](src/main/java/com/gaoshiqi/otakumap/search/SearchActivity.kt)。[筛选面板](src/main/java/com/gaoshiqi/otakumap/search/filter/SearchFilterBottomSheet.kt)先保存草稿，点击应用才提交；下拉关闭放弃草稿。旋转时保留动态标签、未添加的输入和各组范围。日期使用 UTC 日历日。

| 操作 | 使用的条件 |
|---|---|
| 搜索、应用筛选、删除条件 | 当前输入框文字和应用后的筛选，从第一页开始。 |
| 编辑 A 为 B，但尚未提交 | 原列表仍属于 A，重试或触底继续请求 A。 |
| 清空输入框 | 有非默认条件时只按筛选查询，否则回到历史和最近浏览。 |
| 从详情点击公共标签 | 使用 `meta_tags`；手动标签使用 `tag`，同名时保留公共标签。默认只查动画，取消所有类型表示不限。 |

[SearchViewModel](src/main/java/com/gaoshiqi/otakumap/search/SearchViewModel.kt) 保存已提交的条件，不把整页结果放入保存状态。[SearchPager](src/main/java/com/gaoshiqi/otakumap/search/SearchPager.kt) 只接收当前查询的结果。按原始返回行数推进偏移，展示时按 ID 去重；没有总数时按页长判断，空页或没有新内容就停止。追加失败重试相同偏移，不清空列表。非空关键词在首次成功时写入[历史记录](../room/src/main/java/com/gaoshiqi/room/SearchHistoryRepository.kt)，最多 25 条。

## 从作品到取景地

1. [番剧详情](src/main/java/com/gaoshiqi/otakumap/detail/BangumiDetailActivity.kt)按作品 ID 加载。成功后更新收藏按钮，写入[最近浏览](../room/src/main/java/com/gaoshiqi/room/RecentViewRepository.kt)（最多 20 条），把作品名和封面交给地点页。
2. [地点 ViewModel](src/main/java/com/gaoshiqi/otakumap/detail/viewmodel/BangumiPointsViewModel.kt)独立加载 Anitabi 数据。两个请求顺序不固定；详情晚到时重新生成列表，不能就地修改旧条目。按集数分组、按场景时间排列，缺失集数时在界面翻译为“其他”。
3. [地点页](src/main/java/com/gaoshiqi/otakumap/detail/fragment/PointsFragment.kt)交给[地图模块](../map/README.md)显示地点。缩略图和大图加载见[图片模块](../image/README.md)。地点卡片或[已收藏地点选择页](src/main/java/com/gaoshiqi/otakumap/comparison/SavedPointPickerActivity.kt)可进入[对比相机](../camera/README.md)。

## 验证

在仓库根目录执行。单测覆盖请求、重试、模型、地址转换与异步到达顺序。仪器测试只在明确指定的隔离模拟器上安装；地图画面和线上接口可用性另行验收。

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
adb -s "${TEST_SERIAL:?指定测试模拟器}" install -r -t app/build/outputs/apk/debug/app-debug.apk
adb -s "$TEST_SERIAL" install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s "$TEST_SERIAL" shell am instrument -w com.gaoshiqi.otakumap.test/androidx.test.runner.AndroidJUnitRunner
```

检查测试输出中的 `OK` 和实际执行数量。重点回归：[搜索重建与滚动](src/androidTest/java/com/gaoshiqi/otakumap/search/SearchInteractionTest.kt)、[地图窗口](src/androidTest/java/com/gaoshiqi/otakumap/MapWindowTest.kt)、[多语言与缺失数据](src/androidTest/java/com/gaoshiqi/otakumap/PresentationCompatibilityTest.kt)。
