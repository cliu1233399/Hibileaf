<img src="app/src/main/res/drawable-nodpi/hibileaf.png" width="96" alt="拾日册·日々的银杏档案夹图标">

# 拾日册·日々 / Hibileaf

拾日册是一款全本地的 Android 日记应用，你可以用文字和照片记录每一天，再按月、按年翻阅自己的生活档案。

[下载最新版 APK](https://github.com/cliu1233399/Hibileaf/releases/latest) · [在爱发电支持作者](https://afdian.com/a/hibileaf)

当前版本为 1.0.5，支持 Android 8.0 及以上版本，提供简体中文、日本語和 English 三种界面语言。

## 记录与回顾

- 写下心情和天气，在信纸上自由摆放照片与贴纸。编辑时自动保存。
- 为每个月、每一年取个名字，挑选封面照片，或让应用自动选图。
- 按日期、关键词、心情和天气查找日记。删除的日记可在 30 天内从回收站找回。
- 将一段时间的日记导出为 PDF 纪念册，或创建包含照片和排版的完整备份。

## 从其他应用导入日记

在「设置 → 导入日记」中选择一个或多个 TXT、Markdown、Day One JSON 文件或 ZIP 压缩包，也可以主动粘贴剪贴板中的文字。所有解析都在本机完成。请选择文字导出，照片、音频等附件不会转入。请保留原始导出文件。

- TXT 和 Markdown 支持以日期开头的分篇标题，例如 `2024-02-29`、`# 2024/3/1 春游`、`2024年3月2日`。单篇也可使用带日期的文件名。支持 UTF-8 和带 BOM 的 UTF-16。
- Day One JSON 按创建时间和记录中的时区归档。ZIP 内可按文件夹存放支持的文件，请先解密加密压缩包。每批最多 5,000 篇，文字合计 4 MiB，解压前后均不超过 128 MiB。
- 先预览再确认。点日期可以修改，点正文可以查看全文。无日期的内容暂用今天，未来日期需改到今天或更早。已有日记和本批重复日期默认跳过，手动勾选同日记录会把文字追加到末尾，保留原有照片、排版和封面。
- 拾日册的 `.riji` 完整备份请用「恢复备份」。

## 隐私与备份

**全本地，不用登录，应用本身不联网。** 日记和导入的照片保存在设备上，不会自动上传或云端同步。应用没有申请 Android 的 `INTERNET` 权限。

在「设置 → 分享给朋友」中，可以通过系统分享面板选择两种分享方式。

- **发送安装包** 会发送手机上当前安装的 APK。若应用采用拆分安装，请改用下载链接。
- **分享下载链接** 会发送应用介绍、版本号、最新版下载链接和安装提示。

两种方式都不会附带日记或照片。

「设置 → 支持作者 → 自愿打赏」会在外部浏览器中打开爱发电，访问网页需要联网。

换手机或卸载前，请在「设置 → 完整备份」中导出 `.riji` 文件，并将副本保存到设备之外。填写密码可加密备份，留空则不加密。请妥善保管密码。恢复时，在「设置 → 恢复备份」中选择原文件。

## 从源码构建

安装 JDK 25 和 Android SDK Platform 37。可用 Android Studio 打开项目根目录，选择 JDK 25 并同步 Gradle。首次构建通常需要联网下载依赖。

在项目根目录运行单元测试并生成调试版 APK。

**Windows PowerShell**

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

**macOS / Linux**

```sh
sh ./gradlew :app:testDebugUnitTest :app:assembleDebug
```

调试包位于 `app/build/outputs/apk/debug/app-debug.apk`，无需配置正式签名。自行构建的 APK 与官方版本签名可能不同，安装前请先备份已有日记。

如需在本机构建签名版，请使用自己的密钥库，在项目根目录新建本地文件 `keystore.properties`，配置 `storeFile`、`keyAlias`、`storePassword` 和 `keyPassword`。用上面的 Gradle Wrapper 运行 `:app:assembleRelease`，产物位于 `app/build/outputs/apk/release/app-release.apk`。请勿提交密钥库或密码文件。

## 许可证与品牌

本项目源代码按 [GNU 通用公共许可证第 3 版（GPL-3.0）](LICENSE) 授权。第三方组件保留各自的许可证。

**「拾日册·日々」和「Hibileaf」的名称及应用图标是作者的品牌资产，不在 GPL 授权范围内。** 图标包括银杏档案夹图案和启动器图标的各个版本。发布衍生应用时，请使用自己的名称和图标，或另行取得作者授权。
