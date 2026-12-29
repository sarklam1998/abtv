# abtv 1.0.0

![abtv](app/src/main/res/drawable-xhdpi/banner.png)

非官方哔哩哔哩 Android TV 客户端，包名 `com.sarklam.abtv`。横屏、简体中文、深色界面。支持 Android 7.0（API 24）及以上，电视桌面和普通桌面均有入口。无需触摸屏。

## 安装与操作

从 `releases/` 选择一个 APK。用 `adb shell getprop ro.product.cpu.abilist` 查询系统支持的 ABI。部分 64 位芯片使用 32 位系统，应以系统报告为准。

| 安装包 | 适用系统 |
| --- | --- |
| `abtv-1.0.0-arm64-v8a.apk` | 支持 arm64-v8a 的电视、盒子 |
| `abtv-1.0.0-armeabi-v7a.apk` | 只提供 32 位 ARM 运行环境的盒子 |

两个包共用签名与版本号，分别只包含对应架构的原生库。校验文件为 `releases/SHA256SUMS`。例如，在仓库根目录执行 `adb install -r releases/abtv-1.0.0-arm64-v8a.apk`。

- 用上下键选择左侧栏目，按右键或确定进入。返回键从内容区回到导航，再回到首页，最后退出。
- 首页为分页热门流，滚动至底部自动加载。顶部可刷新，失败时可重试。排行支持热门前 50 条按播放、点赞或投币排序，另有入站必刷、全站榜。
- 搜索使用系统输入法，可重用或清除最近 16 条关键词。详情提供封面、作者、播放量、点赞、投币、弹幕数、完整简介、选集和相关推荐。
- 播放中左右键每次调整 10 秒，可长按。确定键控制播放或暂停。上下键切换进度条和控制栏，在控制栏左右选择功能并确定，列表用上下键选择。返回键按层关闭选择列表、控制栏，然后退出播放。
- 设置中可循环切换默认清晰度、倍速、自动下一 P、弹幕显示与不透明度、网格列数。播放时调整只影响本次播放。关于页提供版本和开源组件说明。

## 账号与隐私

访客可以使用公开内容。打开“我的”或“设置”中的扫码登录，用手机哔哩哔哩扫一扫并确认网页登录。二维码失效后可刷新，每两秒检查一次状态。会话保存在应用私有 SharedPreferences 中，关闭系统备份。图片和音视频客户端不使用账号 Cookie。仅在可信设备上登录。退出登录清除本机会话，过期后需重新扫码。

登录后支持用户信息、最近 30 条云端视频历史和收藏夹分页浏览。仅提供读取，不上传本地观看记录。本地历史按分 P 保存最近 150 项，约每 10 秒、暂停离开及播放结束时保存，距片尾不足 3 秒按已看完处理。账号退出后仍保留本地记录，可在“我的”单独清除。

## 工程与构建

使用 JDK 21、Gradle 8.11.1、AGP 8.9.2、Kotlin 2.1.21、compileSdk / targetSdk 35。单 Activity，AndroidX TV Material 1.1.0、TV Foundation 1.0.0 与 Compose Foundation 网格。OkHttp、kotlinx.serialization、Coil、ZXing 分别负责请求、数据、图片和二维码。Media3 1.8.0 使用 DASH 静态清单合并独立音视频，缺少字节索引时使用合并媒体源。优先 AVC，过滤不支持的编码，网络失败时尝试接口提供的备用 CDN。

以下路径适用于交付机器。其他环境改为对应的 JDK 和 Android SDK，确保已安装 platform 35、build-tools 35.0.0 及 platform-tools。

```bash
export JAVA_HOME=/home/hatch/workspace/tools/jdk
export ANDROID_HOME=/home/hatch/workspace/tools/android-sdk
export GRADLE_USER_HOME=/home/hatch/workspace/tools/gradle-home
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$PATH"
export JAVA_TOOL_OPTIONS="-Djava.net.preferIPv4Stack=true"
./gradlew --no-daemon --max-workers=2 testDebugUnitTest assembleRelease
scripts/sign.sh /home/hatch/workspace/abtv-signing
scripts/verify.sh
```

Release 构建输出未签名双包到 `app/build/outputs/apk/release/`。签名脚本要求传入工程外目录，首次自动生成 PKCS12 文件和权限为 600 的说明文件。后续版本须使用同一份签名，请离线备份该目录。脚本调用 SDK 自带的 apksigner、aapt2 和 zipalign 并生成校验和。不要提交签名目录或发布包。

## 验证

单测覆盖 WBI 排序、编码及摘要，时长和数量格式，搜索与详情解析、历史进度、排行、云历史与收藏字段、DASH 选轨及清单字节范围、弹幕时间和颜色。运行 `python3 scripts/check_api.py` 可重复匿名联测，需 Python 3 与 requests。访客会话只在内存中使用，脚本不打印 Cookie、签名参数或媒体地址。

本次匿名样本为热门 20 条、搜索“安卓”20 条、详情 BV1cv1ZzeER8 共 1 P、DASH 视频 6 条和音频 3 条、相关推荐 40 条、榜单样本 50 条、入站必刷 98 条、XML 弹幕 1,200 条。另测热门第 2 页返回 20 条，网页登录二维码生成返回 0，未扫码轮询返回 86101。匿名 nav 返回 -101 且包含签名所需公开图片地址，属正常行为。实际条数随时间变化。

## 选择与限制

- 保留 minSdk 24 以兼容旧盒子。使用 Compose 标准 Lazy 网格和自绘焦点样式。图标采用原创小写 a、播放三角与橙色光点，由 Pillow 绘制，源图和可重生成脚本位于 `art/`。重绘需 Pillow 和 DejaVu Sans Bold。
- 分区榜接口连续返回 -352，因此采用热门样本排序、入站必刷和独立全站榜入口。全站榜曾返回 100 条，也可能受限。非官方公开接口可能变更或触发风控。清晰度、地区、会员和付费限制以平台实际返回为准。仅支持返回可用 DASH 的普通视频。
- 弹幕来自 XML 接口，按播放时间显示七行滚动弹幕，密集时会丢弃过量消息。未实现高级特效、完整分段弹幕或弹幕发送。不同设备解码能力和 CDN 连通性可能影响播放。
- 构建环境没有已连接的 Android 设备或可用模拟器。未完成真机遥控器、硬解音画同步、真实扫码授权和登录后数据验收。安装后建议复核搜索输入、从相关推荐返回、长按快进、切清晰度、下一 P、后台暂停、续播、退出登录及清除历史。

## 参考与许可

PiliBTRTV 只用于了解接口行为、WBI、网页扫码、DASH、弹幕和 CDN，参考目录未见 LICENSE，未复制其实现。bv（MIT）用于了解导航、卡片焦点和设置布局，界面独立编写。Gradle Wrapper、AndroidX、Kotlin、kotlinx.serialization、OkHttp、Coil 和 ZXing 等遵循各自许可，主要为 [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0)。平台名称仅用于说明服务兼容性，视频、封面和弹幕权利归原权利人。项目与平台无隶属关系。

## 本机交付补充

这台云电脑的 Java 代理连接和内存受限。通过系统代理从 Gradle、Google Maven 和 Maven Central 获取构建文件，Gradle 发行包校验值固定在 Wrapper 配置中。依赖副本位于 `$GRADLE_USER_HOME/abtv-maven`，不进入工程。可用 `scripts/build-cached.sh` 进行本机离线构建，采用单 worker、920 MB 堆并先单独合并第三方 DEX。构建完成后执行前述签名命令。离开这台机器后使用普通在线构建方式。

原工作区中的 `.git` 以只读方式挂载，无法创建 index.lock。此次在独立的 `.local-git/` 中按阶段提交到 main，未配置远程或推送。使用 `scripts/local-git status` 和 `scripts/local-git log --oneline` 检查。原仓库的普通 git 命令不会显示这段历史。另附 `releases/abtv-main.bundle`。在空目录恢复独立副本可使用以下命令，全程不需要远程仓库。

```bash
git init -b main
git fetch /home/hatch/workspace/abtv/releases/abtv-main.bundle main
git merge --ff-only FETCH_HEAD
```

本次 `testDebugUnitTest` 共 9 项，全部通过。另以 HEAD 请求样本的两路媒体初始化范围，视频、音频均返回 HTTP 206 且范围与 playurl 一致。该项不包含解码测试。
