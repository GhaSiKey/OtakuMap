# OtakuMap 开发文档

[产品首页](../README.md) · [更新记录](../CHANGELOG.md) · [中文隐私政策](PRIVACY_POLICY.md) · [English privacy policy](PRIVACY_POLICY_EN.md)

## 第一次构建

1. 用 Android Studio 打开仓库根目录，使用 JDK 17 运行 Gradle，安装 Android SDK 36。Java/Kotlin 编译目标为 11，最低支持 Android 7.0。
2. 在根目录的 `local.properties` 配置本机 SDK 路径和自己的 Google Maps 密钥，键名参考 [配置模板](../local.defaults.properties)。使用包名 `com.gaoshiqi.otakumap` 注册 Firebase Android 应用，将下载的 `google-services.json` 放入 `app/`。不要提交个人配置或签名材料。
3. 从仓库根目录运行：

```bash
./gradlew :app:assembleDebug
./gradlew test :app:lintDebug
```

构建配置见 [app](../app/build.gradle.kts)，依赖声明见 [版本目录](../gradle/libs.versions.toml)。构建不需要访问番剧服务；首次解析 Gradle 依赖需要网络。

## 按任务找代码

| 任务 | 入口 | 关键约定 |
|---|---|---|
| 调整首页、详情与搜索 | [App 业务流程](../app/README.md) · [搜索交互测试](../app/src/androidTest/java/com/gaoshiqi/otakumap/search/SearchInteractionTest.kt) | 页面收集用户操作，ViewModel 管理状态；重试与翻页复用已提交条件。 |
| 修改收藏、追番进度或数据库 | [Room 迁移与回归](../room/README.md) | 保留历史结构快照，不用删除数据库来解决升级问题。 |
| 调整地图和地点卡片 | [地图与地点联动](../map/README.md) | 地点收藏与列表共享 Room 数据，不能只更新卡片图标。 |
| 调整图片加载和查看 | [图片加载与保存](../image/README.md) · [应用图片适配](../app/src/main/java/com/gaoshiqi/otakumap/glide/) | 兼容旧图片地址，不要恢复全局明文访问。 |
| 修改取景、合成或相册 | [相机说明与隔离测试](../camera/README.md) | 参考图、拍摄帧与合成图的生命周期不同，合成器不回收输入。 |
| 查看播放器实验 | [player](../player/README.md) | 实验模块，不代表正式产品提供在线播放。 |

## 网络接口

[服务定义](../app/src/main/java/com/gaoshiqi/otakumap/data/api/) · [数据模型](../app/src/main/java/com/gaoshiqi/otakumap/data/bean/) · [搜索请求契约测试](../app/src/test/java/com/gaoshiqi/otakumap/search/SearchContractTest.kt)

| 服务 | 用途 |
|---|---|
| [Bangumi](https://github.com/bangumi/api) | 放送表、详情、角色、搜索。`POST /v0/search/subjects` 的 `limit` 和 `offset` 放在 URL；详情公共标签用 `filter.meta_tags`，手动标签用 `filter.tag`。 |
| Bangumi Next | 排行与评论使用公开接口，不内置个人 Token。 |
| [Anitabi](https://github.com/anitabi/anitabi.cn-document) | 取景地点、场景图和坐标。 |

## 验证与分发

- [测试与回归指南](testing.md)：按改动选择测试集，区分本地响应、模拟器与实机验证。
- [Google Play 提交前检查](../GOOGLE_PLAY_CHECKLIST.md)：核对版本、签名、权限、数据安全和候选包。GitHub 发布不代表已上架。

## 提交改动

通过 [Issues](https://github.com/GhaSiKey/OtakuMap/issues) 说明复现步骤、系统版本及预期表现。提交 PR 时列出改动范围和实际测试结果；涉及界面时附上横竖屏截图。设备测试请明确指定测试模拟器，不要在日常使用的设备上执行数据迁移或相机实验。

[历史版本说明](https://github.com/GhaSiKey/OtakuMap/blob/v1.6/README.md)提到 MIT，但仓库根目录尚无独立许可文本。使用或分发前请向维护者确认授权范围；第三方数据、图片和地图另受各自条款约束。
