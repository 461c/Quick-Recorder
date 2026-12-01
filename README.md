# 瞬记 · Quick Recorder

面向 Android 16 的本地多用途点击记录器。使用官方 **Material Design 3** 组件：`Theme.Material3.DayNight`、`MaterialCardView`、`MaterialButton`、`TextInputLayout`、底部导航、扩展悬浮按钮、Bottom Sheet 和 Snackbar，自动跟随系统浅色 / 深色模式。

界面预览：[浅色首页](docs/screenshots/home-light.png) · [深色首页](docs/screenshots/home-dark.png) · [时间线](docs/screenshots/timeline.png) · [设置](docs/screenshots/settings.png) · [160% 大字体](docs/screenshots/large-font.png)。截图来自应用自动化渲染，示例数据仅用于测试。

## 1.1.4 快速操作优化

- 首页计数器列表标题下方始终显示“添加计数器”按钮；详情页把“快速修改”和“删除计数器”直接放在统计下方，记录按钮固定在底部。删除需二次确认，并显示将清除的记录数量。
- 首页三项统计统一排列，卡片次数独占一行，长名称与大字体不再挤压统计；应用图标配色统一为绿色。
- 连续记录、保存备注、返回详情、切换页面时保留滚动位置和已加载的记录数量；首页记录反馈及备注入口位于卡片内，避免提示浮层挡住底部卡片。
- 长备注在列表中预览最多四行，打开编辑仍保留完整内容；日期明确区分今天、昨天和跨年记录。
- 控制中心绑定集中在一个分组，导入导出改为简洁列表项；绑定选择框标出当前绑定。
- 新建／编辑记录器草稿也可在屏幕旋转后恢复，编辑面板收窄到适合阅读的最大宽度。
- 首页改用一次聚合查询获取各记录器统计，时间线批量取得记录器名称，减少重复数据库查询。
- 新增滚动位置、长备注、记录器草稿、空记录器统计及窄屏 160% 字体检查。小屏字体检查在 JVM 渲染环境进行，其余操作回归同时运行于 Android 16 模拟器。

项目、测试和构建工作流全部位于 `feat/android16-quick-recorder` 分支。仓库原为空仓库，该分支是首个分支，因此 GitHub 自动将其设为默认分支；没有向其他分支提交代码。

## 功能

- MD3 首页采用绿色调、今日概览、紧凑计数器卡片与圆形记录按钮；底部“记录器／时间线／设置”导航将记录与设置分开。“添加计数器”按钮始终显示在计数器列表上方。
- 首页创建多个独立记录器，分别设置名称与用途，例如喝水、症状、运动、灵感、工作中断。
- 点击卡片右侧 ＋ 或详情页的“记录一次”立即持久化时间；不弹窗打断连续记录。刚记录的卡片中“添加备注”可打开底部编辑面板，之后也可在详情或时间线点击记录补充。关闭面板仍保留点击，旋转屏幕会恢复备注草稿。
- 备注支持中文、表情和多行文本，可随时编辑。
- 每个记录器及首页汇总显示今日、近 7 个自然日（含今天）和累计次数；统计按手机当前时区计算。
- 记录列表显示秒级时间、来源与备注，新记录在前，每次加载 50 条。
- 在记录卡片的更多菜单中确认删除任意误触；次数立即更新。
- 在每个计数器详情页，统计数字下方可直接“快速修改”或“删除计数器”；确认框会显示名称与记录数量。取消保留全部数据，确认会删除该计数器的记录，并解除相关磁贴绑定。
- SQLite 持久化保存，关闭应用或重启手机后保留。无账户、无网络权限、无广泛文件读写权限。

## 控制中心 / 快捷设置按钮

通过官方 `TileService` API 提供 **3 个可独立绑定**的系统快捷磁贴。首页记录器数量不受这 3 个槽位限制；每个磁贴可以随时改绑到任意记录器。

1. 创建记录器，然后打开首页的“设置控制中心按钮”。
2. 选择按钮 1、2 或 3，再选择要记录的用途。
3. 接受系统添加提示。也可下拉控制中心 → 编辑磁贴 → 添加“瞬记 1 / 2 / 3”。
4. 以后每点一次就立即记录时间，无需打开应用；锁屏时要求先解锁。
5. 在应用中进入对应记录器，补充备注或删除误触。

按钮名称与副标题会显示绑定的记录器和今日次数。厂商系统可能保留初始“瞬记”标签或不显示副标题，磁贴外观由系统控制。没有绑定的磁贴点击后打开应用设置。解除绑定不会擅自移除系统磁贴，可在控制中心编辑页手动移除。

## 导入、导出与数据恢复

通过 Android 系统文件选择器选择本地文件或用户已有的文档提供程序，不需要存储权限。

- **JSON 备份**：UTF-8、缩进可读、保留 UUID、ISO 8601 UTC 时间、来源和完整备注，可重新导入。
- **Markdown 报告**：UTF-8，按记录器分组，包含用途、累计次数、带时区的时间和备注，可用文本编辑器或 Markdown 阅读器打开。报告中的用户输入会转义，不作为 HTML 执行。Markdown 仅供阅读，恢复请使用 JSON。
- 导入先显示数量，确认后合并；先校验完整备份，再通过 SQLite 事务一次性写入，失败整体回滚。
- 相同 UUID 不重复计数，保留本机已经修改的名称、用途与备注。相同名称但不同 UUID 视为不同记录器。
- 导入旧备份会恢复曾经手动删除的条目；文件导入不是删除同步。磁贴绑定保留本机设置，不从备份覆盖。
- 为限制异常文件的内存占用，单次导入最多 32 MiB、1000 个记录器和 50000 条记录；超出时明确报错，可拆分为多个完整格式文件导入。每个名称最多 80 字、用途 500 字、备注 20000 字。
- 时间按绝对时间保存，切换手机时区只影响显示与按日统计，不改变事件本身。
- 卸载应用会删除本地数据。请在卸载或换机前导出 JSON；系统云备份已关闭，备份位置由你选择。

格式示例见 [JSON](docs/sample-backup.json) 和 [Markdown](docs/sample-report.md)。

## 手动生成 APK

1. 打开仓库 **Actions → Build Android APK**。
2. 点击 **Run workflow**，选择 `feat/android16-quick-recorder` 分支。
3. `run_device_tests` 默认开启：在 Android 16 模拟器运行数据完整性与 MD3 界面测试。可以取消勾选以跳过模拟器；JVM 测试、Lint 与编译仍会执行。
4. 运行后，在该次运行底部 **Artifacts** 下载 `quick-recorder-apk-运行序号`。
5. 解压并安装 `quick-recorder-android16.apk`；系统首次安装时可能要求允许该安装来源。
6. 同目录 `SHA256SUMS.txt` 可校验文件完整性，`validation-reports-运行序号` 包含检查报告。

工作流保留 `workflow_dispatch` 手动触发，同时在本分支提交时自动构建。自动构建必须完成 Android 16 模拟器测试后才上传 APK；手动运行可选择是否测试设备。报告附件中包含真实界面截图与设备 logcat。附件保留 30 天。

输出是可直接安装的开发测试 APK，包名 `io.github.quickrecorder.debug`。源码中包含专用固定开发签名，后续本分支构建可覆盖安装并保留数据；这是公开的测试签名，商店发布需换成自己的私有发布签名。工作流不依赖仓库 Secrets。

## 本地构建与验证

需要 JDK 21、Android SDK Platform 36 和 Build Tools 35.0.0。项目使用 Gradle 8.11.1（含官方 wrapper 及下载 SHA-256）、AGP 8.10.1、Material Components 1.13.0。

```sh
# 配置 ANDROID_HOME，或在 local.properties 写入 sdk.dir=你的SDK目录
bash ./gradlew lintDebug testDebugUnitTest assembleDebug assembleDebugAndroidTest
# 有 Android 16 手机或模拟器时：
bash ./gradlew connectedDebugAndroidTest
```

JVM 测试通过 Robolectric 在 API 36 环境运行（需要 JDK 21）。1.1 新增新建记录器、实际填写备注、保存后重新打开、删除记录、草稿旋转恢复、连续点击以及浅色／深色截图测试。修复了 TextInputLayout 子视图使用错误 LayoutParams 引起的 ClassCastException。同一组测试也编译为真机测试，检查真实 SQLite 下的计数、级联删除、磁贴绑定、Unicode 往返、重复导入、非法引用、事务回滚、Markdown 转义、旧记录统计，以及 MD3 首页按钮实际写入记录。测试不覆盖厂商控制中心，需要在目标手机上按上面的步骤添加并点击磁贴验证。

## 结构

- `app/src/main/java/io/github/quickrecorder/MainActivity.java`：MD3 界面、文件选择与后台导入导出。
- `RecorderStore.java`：共享 SQLite 数据库、记录、统计、磁贴绑定、事务合并。
- `BackupCodec.java`：严格备份校验与可读 Markdown 报告。
- `RecorderTileService.java`：3 个系统快捷磁贴，使用 Android 14+ 的 PendingIntent 启动接口。
- `app/src/androidTest/`：共享于 JVM 和设备的自动化测试。
- `.github/workflows/build-apk.yml`：手动构建、检查、APK 与报告上传。

官方接口资料：[TileService](https://developer.android.com/reference/android/service/quicksettings/TileService)、[添加磁贴](https://developer.android.com/reference/android/app/StatusBarManager#requestAddTileService(android.content.ComponentName,java.lang.CharSequence,android.graphics.drawable.Icon,java.util.concurrent.Executor,java.util.function.Consumer))、[Material Components](https://github.com/material-components/material-components-android/releases/tag/1.13.0)。
