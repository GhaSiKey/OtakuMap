# OtakuMap · Google Play 提交前检查

[开发文档](docs/README.md) · [回归指南](docs/testing.md) · [更新记录](CHANGELOG.md)

这是一份可重复使用的检查模板，不是某个版本的审核记录。每次发布复制后填写。下列项目包含工程建议，不代表全部都是平台硬性要求；以提交时的 [Play Console](https://play.google.com/console/) 和[开发者政策](https://play.google.com/about/developer-content-policy/)为准。

## 先区分已有实现与发布验证

| 仓库中已有 | 每次仍需独立确认 |
|---|---|
| [应用版本配置](app/build.gradle.kts)：包名 `com.gaoshiqi.otakumap` | 目标渠道版本代码未使用；候选包实际版本、最低系统和目标 SDK 符合预期。 |
| [隐私入口](app/src/main/java/com/gaoshiqi/otakumap/homepage/SettingsFragment.kt)与[中](docs/PRIVACY_POLICY.md)、[英](docs/PRIVACY_POLICY_EN.md)文政策 | [实际链接](app/src/main/res/values/config.xml)无需登录可读，与控制台一致。仓库有 Markdown 不等于网页已上线。 |
| [应用清单](app/src/main/AndroidManifest.xml)禁用明文流量、移除广告标识相关权限 | 检查最终合并清单、第三方 SDK 行为与实际数据流，不能仅看源码声明。 |
| [Firebase 集成](app/build.gradle.kts)及[崩溃页面记录](app/src/main/java/com/gaoshiqi/otakumap/BangumiApplication.kt) | 确认正式项目、事件接收、数据披露与留存设置。 |
| 已有中英文资源、侧栏布局与窗口测试 | 对本次候选包重做设备和语言验收。 |

## 1. 版本与签名

- [ ] 记录候选提交、版本名、版本代码、发布轨道和构建环境。检查依赖及原生库与目标系统的兼容性。
- [ ] 核对应用签名与上传证书，更新已有应用时沿用正确的签名链。不要把密钥、口令或个人配置提交到仓库。
- [ ] 使用受控签名流程生成并验证 Release AAB。`./gradlew :app:bundleRelease` 是构建任务，不保证已签名。GitHub 附件和 Debug APK 不代替商店包。
- [ ] 检查实际分发包不可调试，排除不应发布的测试页面、测试资源和开发工具。使用商店分发证书核对 Maps 的包名、证书与 API 限制。
- [ ] 如启用 R8 或资源压缩，复测反序列化、数据库、图片、地图和相机，并确认崩溃映射文件与版本匹配。

## 2. 隐私与内容

- [ ] 从应用设置和匿名浏览器分别打开隐私政策，检查正文、联系渠道、数据删除方式与商店链接。不能只看 HTTP 状态码。
- [ ] 核对相机授权、系统选图、旧系统存储权限、拒绝授权和主动导出。区分作品取景地坐标与用户设备位置；展示地图不等于读取 GPS。
- [ ] 按当前数据流核对数据安全表单：本地收藏与历史、发送给第三方的搜索条件、地图请求、Crashlytics 和 Analytics 等分别评估。核实广告标识、目标受众、广告、内容分级及访问说明。
- [ ] 检查[备份规则](app/src/main/res/xml/backup_rules.xml)和[数据迁移规则](app/src/main/res/xml/data_extraction_rules.xml)的实际效果。文件存在不代表已经排除照片或数据库。
- [ ] 确认依赖、数据来源、截图、图标与宣传素材的使用条件。检查最终产物中无私人长期凭据。

## 3. 候选包与上架

- [ ] 按[回归矩阵](docs/testing.md)记录通过、失败、跳过和未测项。覆盖新装、同渠道旧版升级、收藏与照片保留、弱网重试及前后台切换。
- [ ] 在内部测试轨道核对应用启动、地图底图、图片、搜索、对比拍照和分享或导出路径；检查预发布报告。涉及真实设备和相册须先获授权。
- [ ] 准备图标、功能图、手机及适用的大屏截图、简短与完整介绍、多语言更新说明和支持渠道。尺寸、数量按当期控制台校验。
- [ ] 核对地区、轨道、上线比例、审核状态与发布授权。上线后记录实际可下载版本，观察崩溃与 ANR；异常时暂停扩大范围并评估修复版。

应用内更新、增加语言、宣传视频等按产品规划单独评估，不作为本清单默认阻塞项。
