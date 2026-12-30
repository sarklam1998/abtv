# ABTV 开发约定

## 协作与交接

- 每次只提交一个可独立审查的改动，完成一小步就检查差异并本地提交。不要把所有改动攒到最后一次提交。
- 开发中不推送。全部开发和验证完成后，仅在获得推送授权时推送分支和指定标签。由监督方发布时只交付本地提交、标签、APK 和 Git bundle。
- 换电脑先读 [开发指南](docs/development.md)，检查当前分支、标签、工作区、`VERSION`、`build.number` 和 GitHub Release 的实际发布状态。通常使用标准 Git。若本机原 `.git` 只读且已有 `.local-git`，使用 `scripts/local-git` 操作该副本。
- 开发前按任务阅读 [网络维护技能](.agents/skills/bilibili-network/SKILL.md) 或 [发版技能](.agents/skills/abtv-release/SKILL.md)。若只读工作区未检出技能，可用 `scripts/local-git show HEAD:.agents/skills/abtv-release/SKILL.md` 等命令查看。

## 实现边界

- 网络请求参考 [PiliBTRTV](https://github.com/gordonpow/PiliBTRTV) 的端点、签名、请求头、重试和 CDN 行为。上游参考版本无项目级 LICENSE，独立实现。协议放在 `:network`，集中管理端点和签名，避免在 UI 中拼请求。
- 电视界面、焦点、设置与播放器参考 [bv](https://github.com/fantasytyx/bv)。使用 Media3 ExoPlayer 和硬件视频解码。借鉴 [bdFun](https://github.com/QxTeak/bdFun) 的手势、移动网络画质与弹幕过滤。
- 空降助手使用 [BilibiliSponsorBlock](https://github.com/BilibiliSponsorBlock/plugin) 公开接口，默认关闭。保留类别、提示与自动跳过设置，查询失败时继续播放。
- 最低 Android 9（API 28），手机、平板与电视锁定横屏。保留触摸与遥控操作、普通桌面和电视桌面入口。触摸屏可选。分别构建 `arm64-v8a`、`armeabi-v7a` 两个 APK。

## 版本、验证与密钥

- 正式版本从 0.0.1 开始，`x.y.z` 各位为 0–9，逢 9 进 1。0.0.9 后为 0.1.0，0.9.9 后为 1.0.0。每次打包递增 `build.number` 作为 versionCode，双 ABI 同号。
- 发版失败或尚未成功发布，修复时不升版本号，在新提交上移动同一个 `vX.Y.Z` 标签重试。成功发布的标签不可改动。Actions 只在推送 `v*` 标签时触发，普通推送和 PR 不触发。
- 交付前执行 `:network:test`、`:app:testDebugUnitTest` 和 `:app:lintRelease`。发版时按技能构建签名、核验两个 APK，更新日志、校验和与验证报告。
- GitHub Actions Secrets 使用 `KEYSTORE_BASE64`、`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD` 和 `SENTRY_DSN`。本地签名库、说明文件和 DSN 保存在项目外的 `../abtv-signing/`，禁止提交或打印其内容。沿用原证书。错误上报不得包含 Cookie、账号或请求地址。
