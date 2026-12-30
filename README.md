# ABTV 0.0.3

![ABTV](app/src/main/res/drawable-xhdpi/banner.png)

非官方哔哩哔哩 Android TV 与平板客户端，包名 `com.sarklam.abtv`。支持横竖屏、简体中文及六套主题。支持 Android 9（API 28）及以上，电视桌面和普通桌面均有入口。无需触摸屏。

## 安装与操作

从 `releases/` 选择一个 APK。用 `adb shell getprop ro.product.cpu.abilist` 查询系统支持的 ABI。部分 64 位芯片使用 32 位系统，应以系统报告为准。

| 安装包 | 适用系统 |
| --- | --- |
| `abtv-0.0.3-arm64-v8a.apk` | 支持 arm64-v8a 的电视、盒子、手机和平板 |
| `abtv-0.0.3-armeabi-v7a.apk` | 只提供 32 位 ARM 运行环境的设备 |

两个包共用签名与版本号，分别只包含对应架构的原生库。校验文件为 `releases/SHA256SUMS`。例如，在仓库根目录执行 `adb install -r releases/abtv-0.0.3-arm64-v8a.apk`。

- 用上下键选择左侧栏目，按右键或确定进入。返回键从内容区回到导航，再回到首页，最后退出。
- 首页为分页热门流，滚动至底部自动加载。顶部可刷新，失败时可重试。排行支持热门前 50 条按播放、点赞或投币排序，另有入站必刷、全站榜。
- 搜索使用系统输入法，可重用或清除最近 16 条关键词。详情提供封面、作者、播放量、点赞、投币、弹幕数、完整简介、选集和相关推荐。
- 播放中左右键默认每次调整 10 秒，可长按。确定键控制播放或暂停。上下键切换进度条和控制栏，在控制栏左右选择功能并确定，列表用上下键选择。返回键按层关闭选择列表、控制栏，然后退出播放。
- 设置分为播放、弹幕、界面、网络、存储、账号、设备与关于、空降助手八组。修改立即保存，播放中临时调整的画质和倍速只影响当前播放。

### 触摸与平板

支持 Android 9 以上 ARM 手机、平板及电视。窄屏使用顶部导航和横向设置分类，宽屏保留电视侧栏。竖屏详情页将封面排在简介上方。屏幕旋转和分屏调整由当前 Activity 处理，播放器沿用原播放实例。

播放时轻触画面展开或收起控制栏，双击暂停或继续，横滑预览进度并在松手时定位。进度条支持点按和拖动。画质、倍速、弹幕、选集、下一 P、返回均可触控。移动网络可单独设置起播清晰度，默认跟随通用画质。网络状态权限用于判断蜂窝连接。

### 空降助手

在设置的空降助手页选择关闭（默认）、提示跳过或自动跳过。可分别选广告、推广、三连提醒、片头、片尾、预告、填充、闲聊和音乐外片段，默认仅选广告。进度条使用橙色标记。提示模式下可触摸跳过或保留，遥控器在控制栏隐藏或只显示进度时用确定键跳过。已处理的片段在本次分 P 播放中不会反复触发。

开启后从 [BilibiliSponsorBlock](https://github.com/BilibiliSponsorBlock/plugin) 的公开服务 `https://bsb.prts.cc/api/skipSegments/{prefix}` 异步读取社区标注。prefix 是 BV 号 SHA-256 的前四位十六进制字符。第三方可见连接 IP 和前缀，客户端不发送完整 BV 号、CID、B 站 Cookie 或观看进度。在本机核对 BV 号、CID、类别和时间范围，只处理 skip 片段。查询失败或无标注时继续正常播放，不提交片段或投票。

### 播放与设置

| 分类 | 可调项目 |
| --- | --- |
| 播放 | 清晰度、移动网络清晰度、硬解编码偏好、音频码率、倍速、起播位置、画面比例、快进和快退步长、自动下一 P、单集循环、末集退出、进度条隐藏时间、常驻进度条、调试信息 |
| 弹幕 | 开关、不透明度、字号、行数、滚动时长、统一白色、去重、屏蔽彩色弹幕和关键词（逗号或换行分隔） |
| 界面 | 启动栏目、界面主题、缩放、卡片列数、精简侧栏、焦点放大、播放量、作者、播放前详情页 |
| 网络 | 详情页预取、起播画质、最大缓冲时长、媒体仅 IPv4、官方镜像补充 |
| 存储 | 观看与搜索记录开关、观看记录上限、清空记录、清理图片缓存、重置设置 |
| 账号和设备 | 登录与退出、设备系统和内存、显示参数、存储、解码器、版本和许可、更新线路、检查更新 |

在 **设置 → 界面 → 界面主题** 选择深海夜色、B站粉、云朵浅色、极光蓝、松林绿或纯黑。预览卡片展示每套主题的背景、文字和焦点色，选中后立即生效并保存在本机。升级时保留旧版纯黑偏好，其他用户默认使用深海夜色。云朵浅色下的视频浮层沿用深色衬底与亮色文字。

默认画质与 PiliBTRTV 的 initialQn 一致（80，即 1080P）。预取只在详情页请求当前分 P 的播放地址，最多复用一分钟，不下载正片。快速起播将初始目标限制在 480P 以内，播放中仍可手动切换可用画质。常规和快速模式的起播缓冲目标分别为 900 ms 和 400 ms，再缓冲目标为 1800 ms。最大缓冲时间默认 30 秒，实际受可用内存和网络影响。

左下角的起播调试信息默认开启，可在播放设置中关闭并保存。首帧出现并持续播放约 1.8 秒后自动隐藏，暂停或打开控制栏时保持隐藏。地址时间含签名、请求与 JSON 读取，选轨时间含 DASH 解析与硬解能力筛选，首帧时间从进入播放器或重试计起。V 和 A 表示实际返回视频与音频的节点，码率为轨道标称值。仅显示主机名，不显示查询串、Cookie 或签名。

## 账号与隐私

访客可以使用公开内容。打开“我的”或“设置”中的扫码登录，用手机哔哩哔哩扫一扫并确认网页登录。二维码失效后可刷新，每两秒检查一次状态。会话保存在应用私有 SharedPreferences 中，关闭系统备份。图片和音视频客户端不使用账号 Cookie。仅在可信设备上登录。退出登录清除本机会话，过期后需重新扫码。

登录后支持用户信息、最近 30 条云端视频历史和收藏夹分页浏览。仅提供读取，不上传本地观看记录。本地历史按分 P 保存最近 150 项（默认上限，可调），约每 10 秒、暂停离开及播放结束时保存，距片尾不足 3 秒按已看完处理。账号退出后仍保留本地记录，可在“我的”单独清除。

Release 版使用 Sentry Android Core 7.22.6，目标组织 sarklam、项目 abtv。只保留异常类型、类名、方法、行号、时间、版本和事件标识等诊断信息。上报前重新构造事件，不传原始异常文本、请求地址、Cookie、账号、面包屑、截图或视图树。未开启性能采样与会话自动跟踪。

DSN 通过 Gradle 属性 SENTRY_DSN、同名环境变量或工程外 `../abtv-signing/sentry-dsn.txt` 按顺序提供。未配置或显式传入空值时关闭上报，Debug 始终关闭。DSN 随 Release 编译进客户端，能从 APK 提取，请勿将管理令牌或签名密码放进 BuildConfig。

## 版本和发版

当前版本对应的标签命名为 `v0.0.3`。版本名取自 `VERSION`，每段一位，0.0.9 后为 0.1.0，0.9.9 后为 1.0.0，9.9.9 后停止自动升级。用 `python3 scripts/version.py next` 预览，在准备下一版时执行 `python3 scripts/version.py bump`，然后编辑 [CHANGELOG.md](CHANGELOG.md) 并用 `python3 scripts/notes.py` 核对当版说明。

`build.number` 记录 Android versionCode，设置页以“版本名 (构建编号)”展示。使用标准 assembleDebug、assembleRelease 或 build 任务时，每次 Gradle 调用分配一个编号，双 ABI 一致。计数在配置时预留，失败可跳号，测试及依赖准备不单独占号。保留此文件并提交，跨机器重建时应把已发布的最新编号传给 `ABTV_PREVIOUS_BUILD` 作为下限。升级关系以相同证书和更高 versionCode 为准。

[Android Release 工作流](.github/workflows/release.yml) 仅在推送匹配 `v*` 的标签时运行。普通分支推送、PR 和手动操作均不会触发。标签必须与 `VERSION` 对应，例如 `v0.0.3`。发布前更新 CHANGELOG、核对 `python3 scripts/notes.py` 和版本号，确认提交后创建版本标签。仅在获准发布时推送标签。

工作流运行单测及 Release Lint，构建、签名并验证两种 ABI，在 GitHub Release 附带 arm64-v8a 和 armeabi-v7a APK、SHA256SUMS 与 build.number。CI 结合仓库计数与上一份 Release 的编号分配新的 versionCode，因此重新构建的包可能与本地交付包编号不同。已存在的 Release 不会被覆盖。

在仓库 Settings → Secrets and variables → Actions 中配置以下 Secrets。密钥库和明文凭据不入库，工作流在临时目录还原密钥库并在签名步骤结束时清理。

| Secret | 用途 |
| --- | --- |
| `KEYSTORE_BASE64` | 原签名密钥库的单行 Base64 编码 |
| `KEYSTORE_PASSWORD` | 密钥库密码 |
| `KEY_ALIAS` | 签名密钥别名 |
| `KEY_PASSWORD` | 签名密钥密码 |
| `SENTRY_DSN` | Release 构建的错误上报配置 |

## 应用内升级

在 **设置 → 设备与关于 → 更新线路** 选择 GitHub 直连（默认）或 gh.ddlc.top、ghproxy.vip、ghproxy.net。选择保存在本机。第三方镜像能看到 IP 和请求路径，更新请求不携带 B 站 Cookie。镜像检查或下载失败时自动尝试直连，仍失败可切换线路重试。

选择 **检查更新** 后，应用从 [ABTV 最新正式版](https://github.com/sarklam1998/abtv/releases/latest) 的 SHA256SUMS 读取版本和适用架构，再按标签获取 build.number 和所选 APK。仅提供版本名不低于当前版本且构建号更高的更新。公开 Release 缺少附件时无法检查。下载后核对 SHA-256、包名、版本、架构及签名证书。选择 **安装更新** 后按系统要求授权并确认安装。

维护说明见 [网络 skill](.agents/skills/bilibili-network/SKILL.md) 和 [发版 skill](.agents/skills/abtv-release/SKILL.md)。本机 .agents 只读，两个文件已纳入 Git 树，可在恢复后的仓库查看。本地交付目录 releases/skills/ 另存一份副本。

## 工程与构建

使用 JDK 21、Gradle 8.11.1、AGP 8.9.2、Kotlin 2.1.21、compileSdk / targetSdk 35。单 Activity，AndroidX TV Material 1.1.0、TV Foundation 1.0.0 与 Compose Foundation 网格。OkHttp、kotlinx.serialization、Coil、ZXing 分别负责请求、数据、图片和二维码。Media3 1.8.0 使用 DASH 静态清单合并独立音视频，缺少字节索引时使用合并媒体源。播放前按编码、分辨率和帧率筛选硬件支持的轨道。同画质默认优先 AVC，MediaCodec 只选择硬件视频解码器，允许切换至另一硬件解码器，无可用硬解时显示提示。音频由系统解码。媒体请求单独设置 UA 与 Referer，禁用磁盘 HTTP 缓存，校验 Range 返回值，音视频分别记住可用 CDN。持续缓冲 12 秒时改用备用线路和独立 MP4 合并播放，再超时 20 秒显示手动重试。

独立 JVM 模块 `:network` 负责协议。Endpoints.kt 集中管理路径和签名开关，Wbi.kt 负责编码与签名，Api.kt 统一请求、访客与登录处理，Models.kt 解析响应。参考 PiliBTRTV 的浏览器 UA、Referer、访客初始化、WBI 缓存、搜索参数和 DASH 播放参数。应用层提供 Android 存储、设备能力和播放器。

以下路径适用于交付机器。其他环境改为对应的 JDK 和 Android SDK，确保已安装 platform 35、build-tools 35.0.0 及 platform-tools。

```bash
export JAVA_HOME=/home/hatch/workspace/tools/jdk
export ANDROID_HOME=/home/hatch/workspace/tools/android-sdk
export GRADLE_USER_HOME=/home/hatch/workspace/tools/gradle-home
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$PATH"
export JAVA_TOOL_OPTIONS="-Djava.net.preferIPv4Stack=true"
./gradlew --no-daemon --max-workers=2 :network:test :app:testDebugUnitTest :app:lintRelease :app:assembleRelease
scripts/sign.sh /home/hatch/workspace/abtv-signing
scripts/verify.sh
```

Release 构建输出未签名双包到 `app/build/outputs/apk/release/`。签名脚本要求传入工程外目录，使用已有 PKCS12 和权限为 600 的说明文件，并检查签名指纹。请离线备份签名材料。脚本调用 SDK 自带的 apksigner、aapt2 和 zipalign 并生成校验和。不要提交签名目录或发布包。

## 验证

单测覆盖 WBI 排序、编码及摘要，时长和数量格式，搜索与详情解析、历史进度、排行、云历史与收藏字段、DASH 选轨及清单字节范围、弹幕时间和颜色。运行 `python3 scripts/check_media.py --frame` 可抽检匿名播放地址、音视频初始化区、索引和首段 HTTP 206，并用 FFmpeg 验证视频首帧。去掉 `--frame` 可跳过解码。运行 `python3 scripts/check_api.py` 可重复匿名联测，需 Python 3 与 requests。访客会话只在内存中使用，脚本不打印 Cookie、签名参数或媒体地址。

此前匿名样本为热门 20 条、搜索“安卓”20 条、详情 BV1cv1ZzeER8 共 1 P、DASH 视频 6 条和音频 3 条、相关推荐 40 条、榜单样本 50 条、入站必刷 98 条、XML 弹幕 1,200 条。匿名 nav 返回 -101 且包含签名所需公开图片地址，属正常行为。实际条数随时间变化。

## 选择与限制

- 最低版本为 Android 9（minSdk 28）。使用 Compose 标准 Lazy 网格和自绘焦点样式。图标采用原创粉色电视与播放三角，由 Pillow 绘制，源图和可重生成脚本位于 `art/`。重绘需 Pillow 和 DejaVu Sans Bold。
- 分区榜接口连续返回 -352，因此采用热门样本排序、入站必刷和独立全站榜入口。全站榜曾返回 100 条，也可能受限。非官方公开接口可能变更或触发风控。清晰度、地区、会员和付费限制以平台实际返回为准。仅支持返回可用 DASH 的普通视频。
- 弹幕来自 XML 接口，按播放时间最多显示七行滚动弹幕，密集时会丢弃过量消息。未实现高级特效、完整分段弹幕或弹幕发送。不同设备解码能力和 CDN 连通性可能影响播放。
- 本次完成单测、Lint 和签名包静态验收，记录见 `releases/verification.txt`。安装、启动、遥控器焦点和播放效果留待监督方在云手机上验证。

## 参考与许可

[bdFun](https://github.com/QxTeak/bdFun) 用于了解移动网络画质偏好、手势分工、弹幕过滤顺序和空降提示交互。PiliBTRTV 只用于了解接口行为、WBI、网页扫码、DASH、弹幕和 CDN，参考目录未见 LICENSE，未复制其实现。bv（MIT）用于了解导航、卡片焦点、设置布局和 ExoPlayer 渲染器选择，界面独立编写。Gradle Wrapper、AndroidX、Kotlin、kotlinx.serialization、OkHttp、Coil、Sentry Android 和 ZXing 等遵循各自许可，主要为 [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0)。平台名称仅用于说明服务兼容性，视频、封面和弹幕权利归原权利人。项目与平台无隶属关系。

## 本机交付补充

这台云电脑的 Java 代理连接和内存受限。通过系统代理从 Gradle、Google Maven 和 Maven Central 获取构建文件，Gradle 发行包校验值固定在 Wrapper 配置中。依赖副本位于 `$GRADLE_USER_HOME/abtv-maven`，不进入工程。可用 `scripts/build-cached.sh` 进行本机离线构建，采用单 worker、920 MB 堆并先单独合并第三方 DEX。构建完成后执行前述签名命令。离开这台机器后使用普通在线构建方式。

原工作区中的 `.git` 以只读方式挂载，无法创建 index.lock。此次在独立的 `.local-git/` 中按阶段提交到 main，未配置远程或推送。使用 `scripts/local-git status` 和 `scripts/local-git log --oneline` 检查。原仓库的普通 git 命令不会显示这段历史。另附 `releases/abtv-main.bundle`。在空目录恢复独立副本可使用以下命令，全程不需要远程仓库。

```bash
git init -b main
git fetch --tags /home/hatch/workspace/abtv/releases/abtv-main.bundle main
git merge --ff-only FETCH_HEAD
```

本次 `:network:test` 与 `:app:testDebugUnitTest` 合计 13 项，包含隐私过滤和硬解筛选。
