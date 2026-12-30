# 🌸 OtakuMap 圣地巡礼

> 一款专为动漫爱好者设计的圣地巡礼Android应用，让你的日本之旅更加精彩！

[![Android](https://img.shields.io/badge/Platform-Android-green.svg)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Language-Kotlin-blue.svg)](https://kotlinlang.org)
[![API](https://img.shields.io/badge/API-24%2B-brightgreen.svg)](https://android-arsenal.com/api?level=24)
[![Version](https://img.shields.io/badge/Version-1.5.0-blue.svg)](https://github.com/GhaSiKey/Bangumi/releases)

## 📱 应用简介

OtakuMap 圣地巡礼是一款结合了动漫信息浏览和圣地巡礼地点查看的综合性Android应用。通过整合Bangumi和Anitabi的丰富数据，为用户提供完整的动漫观看和圣地探访体验。

### 🎯 主要功能
#### 🗺️ 圣地巡礼
- ✅ 圣地巡礼地点查看
- ✅ 两种地图查看模式
- ✅ 半屏弹窗单点查看
- ✅ 全屏地图全景浏览
- ✅ 按集数分组展示
- ✅ 地点收藏功能
#### 📺 动漫信息
- ✅ 当季新番信息浏览
- ✅ 每日新番放送时间表
- ✅ Bangumi番剧排行榜
- ✅ 番剧详细信息（简介、角色、评论）
- ✅ 智能搜索功能

## 📊 数据来源

感谢以下优秀的开源项目和API服务：

> 📊 **ANIME数据来源**: [Bangumi](https://github.com/bangumi/dev-docs)
> 提供番剧信息、排行榜、用户评论等丰富数据

> 🗺️ **圣地巡礼数据**: [Anitabi](https://github.com/anitabi/anitabi.cn-document)
> 提供圣地巡礼地点、坐标、图片等地理信息

## 📸 应用截图

### 🗺️ 圣地巡礼功能

#### 番剧圣地巡礼列表，按集数分组展示，方便用户按集数查看
<img src="assets/point_img_3.webp" alt="圣地巡礼列表" width="45%"> <img src="assets/point_img_4.webp" alt="圣地巡礼列表" width="45%">

#### 📍 半屏弹窗查看模式
轻触地点标记，底部弹出详情卡片，支持跳转地图导航，支持圣地巡礼合照功能✨

<img src="assets/point_img_1.webp" alt="半屏弹窗模式" width="45%"> <img src="assets/point_img_5.webp" alt="半屏弹窗模式" width="45%">
<img src="assets/point_img_6.webp" alt="半屏弹窗模式" width="45%"> <img src="assets/point_img_7.webp" alt="半屏弹窗模式" width="45%">

#### 🌍 全屏地图浏览模式
全屏展示所有巡礼地点，底部卡片支持左右滑动切换

<img src="assets/point_img_2.webp" alt="全屏地图模式" width="45%">

### 🎄 圣地收藏页面
<img src="assets/point_collection_img.webp" alt="我的收藏" width="45%">

### 📚 我的收藏页面
支持番剧收藏状态管理，点击状态角标唤起选择弹窗

<img src="assets/collection_img_1.webp" alt="我的收藏" width="45%"> <img src="assets/collection_img_2.webp" alt="我的收藏" width="45%">

### 🏆 排行榜页面
<img src="assets/trending_img.webp" alt="排行榜" width="45%">

### 🔍 搜索功能
<img src="assets/search_img.webp" alt="搜索页面" width="45%">

### 📅 时间表页面
一周新番时间表，按星期分组展示

<img src="assets/schedule_img_1.webp" alt="时间表1" width="45%"> <img src="assets/schedule_img_2.webp" alt="时间表2" width="45%">

### 📖 番剧详情页面

#### 简介页面
<img src="assets/detail_img_1.webp" alt="番剧简介" width="45%">

#### 角色页面  
<img src="assets/detail_img_2.webp" alt="番剧角色" width="45%">

#### 吐槽箱页面
<img src="assets/detail_img_3.webp" alt="用户评论" width="45%">

## 🔄 更新日志

### v1.6.0（开发中）
- 搜索时，应用或移除筛选使用输入框当前文字，重试和翻页沿用已提交条件。快速换词不再混入旧结果，重叠页按条目 ID 去重，空页或整页重复时停止加载。
- 区分详情页公共标签和手动标签；全不选类型时显示“全部类型”。筛选面板在旋转后保留草稿，应用前检查日期、评分、人数和排名范围。
- [对比相机](camera/README.md) 切换镜头后等新画面出现再启用快门；相册选图提前返回时会等待参考图，修正照片方向及重复合成时的位图回收问题。保存失败后可保留预览重试，成图中的 OP、ED 等标签不再重复添加 EP 前缀。
- 补齐[本地数据库迁移](room/README.md)，缺少迁移路径时不再删除重建收藏库。地图、弹窗与地点收藏列表同步更新，避免重复收藏覆盖原记录。
- 排行、日程、搜索、收藏、巡礼、相机和相册补齐中英文界面文案，人数、相对时间和复数按当前语言显示。
- 旧版 Bangumi 图片链接加载时自动升级为 HTTPS，应用禁用明文 HTTP。
- 修复角色和声优类型解析；封面、评分或声优缺失时使用占位图或空状态，避免列表复用时显示上一条数据。
- 修复部分 Anitabi WebP 缩略图地址，兼容旧收藏；巡礼图片加载失败时可点击重试。
- 改善深色模式的评分、日期、标签及列表对比度，隐藏重复标题。横屏地图改为可滚动的多卡侧栏，竖屏保留底部翻页。
- 公开 API 使用包含应用版本和项目主页的 User-Agent。日程、排行、搜索和巡礼区分加载失败与空结果，刷新或加载更多失败时可原地重试。

### v1.5.0 (当前版本)
- 🔍 **搜索筛选功能**: 搜索页新增多维度筛选（类型、排序、评分、标签、日期、NSFW 过滤）
- 🏷️ **标签搜索联动**: 打通番剧详情页风格标签到搜索的链路，点击标签直接搜索
- 📝 **浏览记录**: 新增最近浏览记录功能，搜索页可快速回访
- 🖼️ **兜底图优化**: 优化图片兜底图加载逻辑和清晰度
- 🔧 **Firebase Crashlytics**: 集成崩溃监控，新增开发者工具类别
- 🎨 **搜索卡片优化**: 优化搜索结果卡片展示效果，修复日夜间模式适配问题

### v1.4.0
- 📷 **新增相机模块**: 支持拍照功能，包含快门按钮动画和拍照时画面定格效果
- 🖼️ **相册多选功能**: 支持选择和删除多张照片，异步加载相册
- 🌍 **多语言支持**: 新增国际化支持
- 📚 **收藏页重构**: 全新 CollectionV2 使用 Compose 实现，新增追番状态管理
- 🎯 **状态选择仪表盘**: 优化收藏状态管理，支持点击状态角标唤起选择弹窗
- 🗺️ **地图功能增强**: 支持跳转 Google Map 导航
- 🔍 **时间表搜索**: 时间表页面新增搜索按钮
- 🐛 **修复问题**: 修复首次打开地图弹窗崩溃问题，优化搜索历史标签样式

### v1.3.0
- ✨ 新增图片加载器ImageLoader
- 🔄 搜索页接口替换，采用新搜索API

### v1.2.0
- ✨ 优化番剧详情页简介布局，采用卡片式设计
- ✨ 评分可视化展示（进度条 + 大字号评分）
- ✨ 收藏统计网格化展示
- ✨ 放送信息图标化展示
- 🔍 新增搜索功能入口
- 🐛 修复收藏功能相关问题

### v1.1.0
- ✨ 新增启动动画
- 🔍 新增番剧搜索功能
- 🐛 Bug修复与性能优化

### v1.0.0
- 🎉 首次发布
- 📺 番剧信息浏览
- 🗺️ 圣地巡礼地图功能
- 📚 收藏管理功能

## 🤝 贡献指南

欢迎任何形式的贡献！

### 贡献方式
1. 🐛 **Bug报告**: 发现问题请提交Issue
2. 💡 **功能建议**: 欢迎提出新功能想法
3. 🔧 **代码贡献**: Fork项目并提交Pull Request
4. 📝 **文档完善**: 改进README和代码注释

### 开发计划
- [x] **搜索功能增强**: 支持多维度筛选条件（类型、排序、评分、标签等）
- [ ] **离线缓存**: 支持离线查看收藏内容
- [ ] **深色模式**: 支持系统深色模式
- [ ] **微信小程序版**: 基于微信云开发的轻量版本

## 📄 开源协议

本项目采用 [MIT License](LICENSE) 开源协议。

## 📞 联系我们

- 📧 **邮箱**: 526822901@qq.com

---

### 🙏 特别感谢

感谢所有为这个项目贡献代码、提出建议和反馈的开发者和用户！

**Made with ❤️ for Anime Lovers**

*持续更新中... ！* 🌟
