# ABTV 开发指南

[返回项目首页](../README.md) · [更新日志](../CHANGELOG.md) · [使用与隐私](usage.md)

## 开始开发

准备 JDK 21、Android SDK Platform 35、Build Tools 35.0.0 和 Platform Tools。设置 `JAVA_HOME` 与 `ANDROID_HOME`，在项目根目录通过 Gradle Wrapper 执行以下命令。调试包使用 Android 默认调试签名，无需发布凭据。

```bash
./gradlew :network:test :app:testDebugUnitTest :app:lintRelease
./gradlew :app:assembleDebug
```

在 `app/build/outputs/apk/debug/` 选择对应架构。使用 `adb shell getprop ro.product.cpu.abilist` 可查询设备支持的 ABI。调试签名与正式签名不同，无法直接覆盖正式版。

## 工程结构

项目使用 Gradle 8.11.1、AGP 8.9.2 和 Kotlin 2.1.21。最低支持 API 28，编译和目标 API 为 35。

| 位置 | 职责 |
| --- | --- |
| [app](../app/src/main/java/com/sarklam/abtv/) | 单 Activity 与 Compose UI、遥控焦点、触摸手势、本地存储和设备能力检测 |
| [network](../network/src/main/kotlin/com/sarklam/abtv/network/) | 独立 JVM 模块，使用 OkHttp 请求和 kotlinx.serialization 解析数据 |
| [art](../art/) | 图标、电视横幅和生成脚本 |

### 播放器

Media3 1.8.0 使用 DASH 静态清单合并独立音视频，缺少字节索引时使用合并媒体源。播放前按编码、分辨率和帧率筛选硬件支持的轨道。同画质默认优先 AVC，MediaCodec 只选择硬件视频解码器，允许切换至另一硬件解码器，无可用硬解时显示提示。音频由系统解码。媒体请求单独设置 UA 与 Referer，禁用磁盘 HTTP 缓存，校验 Range 返回值，音视频分别记住可用 CDN。持续缓冲 12 秒时改用备用线路和独立 MP4 合并播放，再超时 20 秒显示手动重试。

### 网络接口

`Endpoints.kt` 集中管理路径和签名开关，`Wbi.kt` 负责编码与签名，`Api.kt` 统一请求、访客与登录处理，`Models.kt` 解析响应。修改接口时参阅[网络维护指南](../.agents/skills/bilibili-network/SKILL.md)，重点核对请求头、访客初始化、WBI 缓存、搜索参数和 DASH 播放参数。

取用 GitHub Release 附件的逻辑位于 `Updates.kt`，使用独立的无 Cookie 客户端。

## 错误上报

Release 版使用 Sentry Android Core 7.22.6，目标组织 sarklam、项目 abtv。只保留异常类型、类名、方法、行号、时间、版本和事件标识等诊断信息。上报前重新构造事件，不传原始异常文本、请求地址、Cookie、账号、面包屑、截图或视图树。未开启性能采样与会话自动跟踪。

DSN 通过 Gradle 属性 SENTRY_DSN、同名环境变量或工程外 `../abtv-signing/sentry-dsn.txt` 按顺序提供。未配置或显式传入空值时关闭上报，Debug 始终关闭。DSN 随 Release 编译进客户端，能从 APK 提取，请勿将管理令牌或签名密码放进 BuildConfig。

## 构建与签名

```bash
./gradlew :app:assembleRelease
# 仅供持有原签名密钥的维护者执行
scripts/sign.sh ../abtv-signing
```

Release 构建输出未签名双包到 `app/build/outputs/apk/release/`。签名脚本要求传入工程外目录，使用已有 PKCS12 和权限为 600 的说明文件，并检查签名指纹。请离线备份签名材料。脚本调用 SDK 自带的 apksigner、aapt2 和 zipalign 并生成校验和。不要提交签名目录或发布包。

`scripts/sign.sh` 会调用 `scripts/verify.sh`，检查原证书、版本号、ABI、横屏、触摸屏可选、普通与电视桌面入口及 16 KiB 对齐。签名包与校验文件位于 `releases/`。自行分发的派生项目应更换应用 ID、签名指纹与更新来源。

## 版本与发布

标签由前缀 `v` 和版本名组成。版本名取自 `VERSION`，每段一位，0.0.9 后为 0.1.0，0.9.9 后为 1.0.0，9.9.9 后停止自动升级。用 `python3 scripts/version.py next` 预览，仅在上一版成功发布后准备新版本时执行 `python3 scripts/version.py bump`，然后编辑 [CHANGELOG.md](../CHANGELOG.md) 并用 `python3 scripts/notes.py` 核对当版说明。

`build.number` 记录 Android versionCode，设置页以“版本名 (构建编号)”展示。使用标准 assembleDebug、assembleRelease 或 build 任务时，每次 Gradle 调用分配一个编号，双 ABI 一致。计数在配置时预留，失败可跳号，测试及依赖准备不单独占号。保留此文件并提交，跨机器重建时应把已发布的最新编号传给 `ABTV_PREVIOUS_BUILD` 作为下限。升级关系以相同证书和更高 versionCode 为准。

[Android Release 工作流](../.github/workflows/release.yml) 仅在推送匹配 `v*` 的标签时运行。普通分支推送、PR 和手动操作均不会触发。标签必须与 `VERSION` 对应，例如 `v0.0.5`。发布前更新 CHANGELOG、核对 `python3 scripts/notes.py` 和版本号，确认提交后创建版本标签。仅在获准发布时推送标签。

工作流直接检查 `ubuntu-latest` 的预装 Android SDK。缺少组件时仅通过 `sdkmanager` 补装 `platforms;android-35` 或 `build-tools;35.0.0`。不要安装已下架的 `tools` 包。

工作流运行单测及 Release Lint，构建、签名并验证两种 ABI，在 GitHub Release 附带 arm64-v8a 和 armeabi-v7a APK、SHA256SUMS 与 build.number。CI 结合仓库计数与上一份 Release 的编号分配新的 versionCode，因此重新构建的包可能与本地交付包编号不同。已存在的 Release 不会被覆盖。

在仓库 Settings → Secrets and variables → Actions 中配置以下 Secrets。密钥库和明文凭据不入库，工作流在临时目录还原密钥库并在签名步骤结束时清理。

| Secret | 用途 |
| --- | --- |
| `KEYSTORE_BASE64` | 原签名密钥库的单行 Base64 编码 |
| `KEYSTORE_PASSWORD` | 密钥库密码 |
| `KEY_ALIAS` | 签名密钥别名 |
| `KEY_PASSWORD` | 签名密钥密码 |
| `SENTRY_DSN` | Release 构建的错误上报配置 |

发版失败且未成功发布时，修复沿用原版本号和日志章节，构建号照常递增。在修复提交上移动同一标签，重新推送该标签触发发版。禁止改动已成功发布的标签。

发布前按[发版清单](../.agents/skills/abtv-release/SKILL.md)核对标签和产物。正式版请同时提供两个 APK、`SHA256SUMS` 和 `build.number`，保持附件命名与更新客户端一致。

## 验证

单测覆盖 WBI 排序、编码及摘要，时长和数量格式，搜索与详情解析、历史进度、排行、云历史与收藏字段、DASH 选轨及清单字节范围、弹幕时间和颜色。运行 `python3 scripts/check_media.py --frame` 可抽检匿名播放地址、音视频初始化区、索引和首段 HTTP 206，并用 FFmpeg 验证视频首帧。去掉 `--frame` 可跳过解码。运行 `python3 scripts/check_api.py` 可重复匿名联测，需 Python 3 与 requests。访客会话只在内存中使用，脚本不打印 Cookie、签名参数或媒体地址。

合并前还应在授权设备上检查覆盖安装、启动、遥控器焦点、触摸手势和播放。反馈问题时请隐藏账号、二维码、Cookie、带签名的 URL 和设备标识。
