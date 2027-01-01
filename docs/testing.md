# 测试与回归指南

[开发入口](README.md) · [Google Play 提交前检查](../GOOGLE_PLAY_CHECKLIST.md)

从仓库根目录执行。先按改动选择最小测试集，跨模块改动再做完整回归。不要把历史通过数当作新版本的结果。

## 选择测试范围

| 改动 | 先跑 | 还要确认什么 |
|---|---|---|
| 搜索、详情标签 | [请求、分页与筛选单测](../app/src/test/java/com/gaoshiqi/otakumap/search/) + [页面交互](../app/src/androidTest/java/com/gaoshiqi/otakumap/search/SearchInteractionTest.kt) | 搜 A 后输入 B：重试仍用 A，应用筛选改用 B。滚动遇重复页应停止，旋转保留草稿。 |
| 排行、评论、放送 | [重试测试](../app/src/test/java/com/gaoshiqi/otakumap/utils/RequestRetryTest.kt) + [界面回归](../app/src/androidTest/java/com/gaoshiqi/otakumap/RetryPresentationTest.kt) | 断网首屏能重试；追加失败不丢旧行、不跳页。空响应与请求失败有不同提示。 |
| 数据库、收藏 | [Room 迁移](../room/README.md) + [地图收藏](../map/README.md) | 从历史快照升级并重新打开；同一地点在地图、弹窗、列表状态一致。快照测试不代替旧 APK 覆盖升级。 |
| 巡礼、图片、窗口 | [App 回归](../app/README.md) + [图片测试](../image/README.md) | 详情和地点颠倒返回顺序，旧收藏缩略图、空图、失败重试与列表复用；横屏切地点后重建保留选择。 |
| 对比相机 | [相机测试](../camera/README.md) | 大图与 EXIF、切镜头首帧、重拍、双击确认、写入失败后重试。虚拟镜头不证明真机自拍方向。 |
| 播放器实验 | [播放器](../player/README.md) | 使用有权使用的测试素材核对播放、暂停、退出和重新进入。示例测试不代表播放链路通过。 |
| 仅文档 | `git diff --check`，另检查新增文档 | 在仓库文件范围内核对相对路径、图片、章节链接、命令和示例。 |

## 构建与 JVM 测试

```bash
# 搜索示例：只执行指定范围
./gradlew :app:testDebugUnitTest --tests 'com.gaoshiqi.otakumap.search.*'
# 候选版本：不要带上面的 --tests 过滤条件
./gradlew test :app:assembleDebug :app:assembleRelease :app:lintDebug
# 按受影响模块追加检查
./gradlew :map:lintDebug :room:lintDebug :camera:lintDebug :image:lintDebug :player:lintDebug
```

按模块和变体查看 `build/test-results/test*UnitTest/` 的 XML 与 `build/reports/` 的 Lint 报告。`NO-SOURCE` 不代表执行了测试。构建通过不代表包已签名。区分原有和新增警告，失败或跳过须注明原因。

## 设备回归

只在可丢弃的测试环境中运行。先用 `adb devices -l` 选定模拟器；下面仅核对设备，不会安装应用。保持同一终端，按上表模块文档操作，禁止向所有连接设备批量安装。

```bash
export TEST_SERIAL=emulator-5560  # 示例，替换为实际模拟器序列号
adb -s "$TEST_SERIAL" emu avd name
adb -s "$TEST_SERIAL" shell getprop ro.boot.qemu  # 应为 1，否则停止
```

- **常规**：手机横竖屏各一次，核对应用与受影响模块各自的 runner 输出。应用测试不自动包含库模块的仪器测试。既看 `OK (...)`，也要确认目标类实际执行、无意外忽略。相机两项专用用例需要显式启用，前后镜头均须配置为虚拟设备。
- **兼容性**：最低支持 API 24；图片存储覆盖 API 28 与 29 的权限分界；候选包另测目标 API、大屏或分屏。中英文、浅深色、大字号、键盘与 TalkBack 重点检查长文本、日期选择和可点击区域。
- **外部验收**：在目标地区网络核对三个服务、图片及带正确签名限制的 Maps 底图。真机相机和相册测试须事先取得授权。不要把拦截响应、虚拟取景或地图卡片测试当作这些验收的替代品。

## 如何报告结果

记录提交、构建变体、设备/API、方向、语言、网络环境、执行命令和通过/失败/忽略数。附上失败步骤和脱敏证据。对未测场景写“未验证”，不要把 Debug 和 Release 的同一用例算作两个不同用例。
