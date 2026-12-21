# JM3 Miuix

JM3 Miuix 是 JM Comic（18comic）的第三方 Android 客户端。应用基于 Jetpack Compose 构建，提供漫画阅读、社区互动与离线下载。应用不含广告、热更新与充值支付。当前版本 2.1.0（versionCode 20100）。

## 功能

| 模块 | 说明 |
| :--- | :--- |
| 首页与发现 | 固定搜索栏、连载更新、热门标签、随机推荐、最新上架与每周必看。 |
| 搜索与浏览 | 关键词搜索、车号直达、多类型筛选、分类浏览与榜单排行。 |
| 漫画与小说 | 简介折叠、章节分组、首章前 6 页预览、章节阅读、创作者书库与主页。 |
| 阅读器 | 纵向长图与横向翻页切换、横屏双页、分割图片还原、离线阅读、音量键与边缘翻页。 |
| 阅读偏好 | 三档画质、预取页数、邻页预加载、独立亮度与保持亮屏。 |
| 社区与账号 | 论坛发帖回帖、登录自动续期、收藏夹、签到、信箱、观看记录、连载追踪与称号勋章。 |
| 离线下载 | 多章节并发队列、断点续传、失败重试、前台进度通知与本地书架。 |
| 外观与线路 | HyperOS 与 ColorOS 双界面风格、HyperOS 动态取色、600 dp 与 840 dp 断点自适应、自定义线路与延迟诊断。应用内更新校验安装包 SHA-256。 |

## 系统要求

- 运行系统：Android 12（API 31）及以上。
- 网络：在线浏览、搜索与阅读需要网络连接。
- 存储：离线下载需要足够的可用空间。

## 下载安装

1. 前往 [GitHub Releases](https://github.com/137458/jmcomic-miuix/releases) 下载最新正式版 APK。
2. 在系统提示中允许安装未知来源应用，完成侧载安装。
3. 启动后可在设置中切换 HyperOS 或 ColorOS 界面风格。
4. 登录账号后可启用收藏、连载追踪与签到。

后续版本可在应用内检查更新并下载安装，安装前校验安装包 SHA-256。

## 使用说明

- 首页：搜索框固定在顶部，发现流提供连载更新、热门标签、随机推荐与最新上架。
- 搜索：支持关键词检索；输入纯数字时按车号直达作品详情。
- 阅读：阅读器可切换纵向长图与横向翻页；音量键与屏幕边缘均可翻页。
- 偏好：设置页可调整画质档位、预取页数、阅读亮度与保持亮屏。
- 下载：作品详情页可发起离线下载，进度显示在通知栏，完成后进入本地书架。
- 线路：线路页面可切换自动选线与固定节点，并对节点测速诊断延迟。

## 免责声明

应用为非官方客户端，与 18comic 无隶属关系。应用不提供任何内容与账号服务，内容均来自第三方站点。使用者应年满 18 周岁，或达到所在地区的法定成年年龄。使用者应遵守当地法律法规。因使用本应用产生的风险与后果由使用者自行承担。

## 致谢

协议实现与界面组件参考以下开源项目。

- [JMComic-Crawler-Python](https://github.com/hect0x7/JMComic-Crawler-Python)——协议行为的参考实现。
- [JMComic-Api-Java](https://github.com/JUKOMU/JMComic-Api-Java)——Java 协议实现，应用经 jmcomic-api 接入。
- [Miuix](https://github.com/compose-miuix-ui/miuix)——HyperOS 风格 Compose 组件库。
- [COUI-Kit](https://github.com/ItosEO/COUI-Kit)——ColorOS 风格 Compose 组件库。
- Lucide（`lucide-static v1.70.0`）——部分图标的路径来源。

## 许可

源码采用 [MIT](LICENSE) 许可。标注为 Apache-2.0 或 ISC 的文件除外，明细见 [NOTICE](NOTICE)。协议实现依赖 jmcomic-api，遵循该库自身许可。分发或修改源码时需保留上述许可声明。

## 附录 源码构建

以下步骤面向从源码构建 Android 安装包的开发者。仓库只发布 Android 应用，不提供 Windows/Desktop 产品目标；命令按当前主机的 Gradle wrapper 执行。

### 环境准备

- JDK 21。`:core` 以 Java 17 编译，`:app` 以 Java 21 编译。
- Android SDK：Platform 37.2（`android-37.2`）与对应版本的 Build-Tools。
- 在根目录 `local.properties` 写入 `sdk.dir`，指向本机 SDK 路径。
- 仓库地址：`git@github.com:137458/jmcomic-miuix.git`。

### 常用命令

```powershell
# 构建调试包
.\gradlew.bat :app:assembleDebug

# 构建正式包
.\gradlew.bat :app:assembleRelease

# 运行全仓单元测试
.\gradlew.bat :core:test :app:testDebugUnitTest
```

### 发布签名

签名四项仅从根目录 `local.properties` 读取，该文件不入库：

```properties
storeFile=path/to/keystore.jks
storePassword=your_store_password
keyAlias=your_key_alias
keyPassword=your_key_password
```

四项齐全但 keystore 文件缺失时，配置阶段直接失败。缺少任意一项则回退至 debug 签名，回退产物不可用于正式发布。

### 模块与测试规模

| 模块 | 职责 | 测试规模 |
| :--- | :--- | :--- |
| `:core` | 纯 Kotlin JVM，协议与领域逻辑，无 Android 依赖 | 82 个测试类、791 个用例 |
| `:app` | Jetpack Compose 界面，HyperOS 与 ColorOS 双界面风格 | 142 个测试类、1,273 个用例 |

全仓合计 224 个测试类与 2,064 个用例，当前全部通过。`:core` 测试运行于 JVM，无需设备。

### 技术栈

| 类别 | 组件 |
| :--- | :--- |
| 语言与构建 | Kotlin 2.4.21、AGP 9.4.1、Gradle 9.8.2、JDK 21 |
| 界面 | Jetpack Compose（BOM 2026.09.00）、Miuix 0.9.5-rc06、COUI-Kit 17.0.2-alpha2 |
| AndroidX | core-ktx 1.19.1、lifecycle 2.11.0、activity-compose 1.13.0 |
| 协议 | jmcomic-api v1.1.12 |
| 图片 | Coil 3.6.3、telephoto 0.19.0 |
| 数据与网络 | Room 2.8.5、KSP 2.3.12、DataStore 1.3.0、OkHttp 4.12.0 |
| 序列化与并发 | kotlinx-serialization 1.12.0、kotlinx-coroutines 1.11.0 |
| SDK 目标 | minSdk 31、targetSdk 36、compileSdk android-37.2 |
