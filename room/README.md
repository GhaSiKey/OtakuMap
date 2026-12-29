# Room 升级与地点收藏

数据库名 `anime_database`，当前版本 **5**。没有表结构变化时不要增加版本号；构建使用 Room 2.7.2 和 KAPT，Room Gradle 插件会导出结构并为仪器测试提供快照。快照不含用户数据。

## 已发布结构

| 库版本 | Git 标签 | 变化 |
| --- | --- | --- |
| 1 | `v1.1` | `bookmarked_anime` |
| 2 | `v1.2` | 新增 `saved_points`；主键 `{subjectId}_{pointId}` |
| 3 | `Release-v1.3.0` | 新增 `search_history` |
| 4 | `v1.4` | 番剧收藏增加状态、已看和总集数 |
| 5 | `v1.5` | 新增 `recent_views` |

[历史快照](schemas/com.gaoshiqi.room.AppDatabase/)由上述标签中的 `AppDatabase`、Entity、DAO 在独立工程中使用同版 Room 编译器、开启 `exportSchema` 后生成。版本 1 的类名原为 `com.example.room.AppDatabase`，快照按当前类名归档。旧 APK 的应用 ID 为 `com.example.bangumi`，从 `v1.2` 才是 `com.gaoshiqi.otakumap`。验证 1 → 5 表示支持旧库结构，不代表可以跨应用沙盒直接升级或恢复已被删除的数据。

## 迁移规则

- [AppDatabase](src/main/java/com/gaoshiqi/room/AppDatabase.kt) 注册 `1 → 2 → 3 → 4 → 5`。没有迁移路径时让 Room 报错，不删除重建数据库。不得用破坏性迁移代替兼容性处理。
- 3 → 4 沿用发布版默认值：历史收藏为「在看」、进度为 0。新收藏 Kotlin 构造器默认「想看」，不改写既有状态。
- 后续结构变更要同时增加库版本、显式迁移、导出的新版本 JSON 和迁移测试。保留已发布的旧快照，不以新结构反推或覆盖历史结构。
- [迁移测试](src/androidTest/java/com/gaoshiqi/room/AppDatabaseMigrationTest.kt)通过 `MigrationTestHelper` 从独立结构快照创建随机命名的旧库，写入样例，使用与生产相同的 builder 直接打开，验证各字段及再次写入后的持久性。另有逐级结构验证及不支持的降级不会清库的检查。

## 地点收藏

地图只订阅相关番剧的收藏主键集合，不对每个地点执行 `EXISTS`。`null` 表示尚未读取或读取失败，空集合才表示已经读取且没有收藏。弹窗与全屏地图基于同一 Room 数据源，按复合主键更新，写入期间禁用该地点的按钮。新建使用 `INSERT OR IGNORE`，删除按主键执行，重复保存不覆盖原收藏时间与内容。关闭弹窗时正在处理的写入由宿主 Activity 的 ViewModel 继续执行。

## 隔离回归

```bash
./gradlew :room:assembleDebugAndroidTest :map:assembleDebugAndroidTest :map:testDebugUnitTest
# 明确选择测试模拟器，不要使用未指定设备的批量安装或 connectedAndroidTest。
adb -s "$TEST_SERIAL" install -r -t room/build/outputs/apk/androidTest/debug/room-debug-androidTest.apk
adb -s "$TEST_SERIAL" shell am instrument -w com.gaoshiqi.room.test/androidx.test.runner.AndroidJUnitRunner
adb -s "$TEST_SERIAL" install -r -t map/build/outputs/apk/androidTest/debug/map-debug-androidTest.apk
adb -s "$TEST_SERIAL" shell am instrument -w com.gaoshiqi.map.test/androidx.test.runner.AndroidJUnitRunner
```

验证输出 `OK (...)`，不能只看 ADB 退出码。地图写入测试使用 `com.gaoshiqi.map.test` 独立沙盒和随机地点 ID；Room 测试使用 `com.gaoshiqi.room.test` 独立沙盒、临时文件或内存数据库。不要用用户正在使用的数据库做迁移实验。
