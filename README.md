# 瞬记 · Quick Recorder

[English](README.en.md)

面向 Android 16 的本地计数器。用一次点击记录时间，之后可补备注、查看统计和导出记录。使用 Material Design 3，支持 Android 13 及以上版本。

## 功能

- 首页点击 **添加计数器** 创建多个用途各异的计数器，也可快速修改名称和用途。
- 点击计数器卡片上的 **＋** 或详情页的 **记录一次**，立即保存一条记录；可添加或修改备注，也能删除误触。
- 每个计数器及首页汇总显示今日、近 7 天和累计次数，并提供时间线。
- 在详情页的 **删除计数器** 操作中确认删除。该计数器及其全部记录会一并删除，相关快捷设置绑定会解除。
- 可添加最多 3 个系统快捷设置按钮；点击后立即记录，无需打开应用。
- 支持导入 JSON 备份、导出可恢复的 JSON，以及方便阅读的 Markdown 报告。
- 数据保存在本机。卸载应用会删除本地数据；换机或卸载前请先导出 JSON。

## 快捷设置按钮

在应用的 **设置 → 快捷按钮 1/2/3** 中选择要绑定的计数器。按系统提示添加按钮；若没有弹出提示，可从快捷设置面板进入编辑并添加“瞬记”按钮。不同手机的操作和按钮外观可能略有差异。

## 构建 APK

在 GitHub 打开 **Actions → Build Android APK → Run workflow**，选择 `feat/android16-quick-recorder` 分支，然后下载运行结果中的 `quick-recorder-apk-*` 附件。解压后安装 `quick-recorder-android16.apk`。提交到该分支时也会自动构建。

这是开发测试版，使用仓库内固定的开发签名，可覆盖安装本分支的后续版本。发布到应用商店前需改用自己的私有发布签名。

## 本地构建

需要 JDK 21、Android SDK Platform 36 和 Build Tools 35.0.0。设置 `ANDROID_HOME` 或 `local.properties` 中的 `sdk.dir` 后运行：

```sh
bash ./gradlew assembleDebug
```

APK 输出位置：`app/build/outputs/apk/debug/app-debug.apk`。
