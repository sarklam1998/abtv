---
name: abtv-release
description: 发布 ABTV 新版本时使用。升级版本、编写中文日志、测试和签名双 ABI APK、创建 v* 标签、核查 GitHub Actions 产物、交接 bundle 及验证覆盖安装。
---

# ABTV 发版

在项目根目录操作。先查看 VERSION、build.number、CHANGELOG.md、README.md、gradle/version.gradle 和 .github/workflows/release.yml。常规仓库使用 git。本机若存在 .local-git 且原 .git 只读，将下文所有 git 命令替换成 scripts/local-git。由监督方恢复和推送时，只提交本地代码、创建本地标签并交接 bundle。

## 版本

- versionName 取自 VERSION，格式为单个十进制数字组成的 x.y.z。按主版本、次版本、补丁版本理解发布影响，中文日志标注兼容性。项目按每轮交付顺序递增，固定进位规则优先于常规 SemVer 自由跳号。首版 0.0.1，下一版 0.0.2。0.0.9 → 0.1.0，0.9.9 → 1.0.0，9.9.9 后先重新确定规则。
- 每轮新交付执行一次 `python3 scripts/version.py next` 预览，再用 `python3 scripts/version.py bump` 更新 VERSION 和 README。已为本轮递增后重试构建时不要再次 bump。检查文档链接、APK 文件名和更新日志。标签必须精确等于 v 加 versionName，如 v0.0.2。
- build.number 记录 versionCode。每次标准 APK 构建调用预留一个新号，两种 ABI 共享，失败允许跳号，测试和 Lint 不占号。不得回退。跨机器时把上一 Release 附件 build.number 作为环境变量 ABTV_PREVIOUS_BUILD 的下限。CI 再构建会分配新号，发布验收以附件编号为准。

## 中文更新日志

用 `git describe --tags --abbrev=0 --match 'v*' HEAD` 找前一版。执行 `git log --no-merges --format='%s' 上一标签..HEAD` 和 `git diff --stat 上一标签`，再看未提交修改。没有旧标签时查看上一交付提交或首版全部记录。合并同一功能的重复提交，按新增、修复、优化分类。写用户能看到的变化、入口、默认值与影响，移除空分类、内部名称、敏感内容和未经验证的承诺。

在 CHANGELOG.md 顶部添加唯一版本章节。模板如下。

```markdown
## vX.Y.Z

### 新增
- 功能、位置及默认值。

### 修复
- 原先什么场景会遇到什么问题，现在怎样。

### 优化
- 哪一步更方便，有何限制。

### 安装与限制
最低系统、架构选择、覆盖升级和未验证项。
```

示例

```markdown
## v0.0.2

### 新增
- 在设置中开启空降助手，可提示或自动跳过社区标记的广告。默认关闭。

### 修复
- 解除横屏锁定，平板竖屏也能浏览视频。

### 优化
- 播放时横滑可预览位置，松手后再跳转。
```

## 签名配置

在 GitHub 仓库 Settings → Secrets and variables → Actions → New repository secret 中配置。仅填入仓库 Secret，禁止放进源码、日志或构建附件。

| 名称 | 内容 |
| --- | --- |
| KEYSTORE_BASE64 | 已有 PKCS12 签名库的单行 Base64 |
| KEYSTORE_PASSWORD | 密钥库密码 |
| KEY_ALIAS | 原签名别名 |
| KEY_PASSWORD | 别名对应的私钥密码 |
| SENTRY_DSN | Sentry 组织 sarklam、项目 abtv 的 DSN |

本机签名目录 /home/hatch/workspace/abtv-signing 位于工程外。密钥库和说明文件权限 600。缺失或证书不符时停止签发，禁止更换证书。Sentry 为空时关闭上报，正式发版核对注入状态，禁止输出值。

## 发布清单

1. 确认上版提交、标签及编号，按上述规则升级并写日志。运行 `python3 scripts/notes.py`，确认只输出本版中文内容。
2. 执行 `./gradlew --no-daemon --max-workers=2 :network:test :app:testDebugUnitTest :app:lintRelease :app:assembleRelease`。本机离线可用 scripts/build-cached.sh。
3. 执行 `scripts/sign.sh /home/hatch/workspace/abtv-signing`。该命令调用 scripts/verify.sh，检查版本、ABI、入口、zipalign、apksigner、证书，并写 SHA256SUMS 和 build.number。更新 releases/verification.txt，记录测试结果和未覆盖项。
4. 检查 git status，逐项暂存实现、文档、VERSION 和 build.number。运行 `git diff --cached --check`，提交并确认工作区干净。核对标签未被占用，禁止覆盖已发布标签。
5. 在提交上创建标签，交接时包含标签引用。

```bash
tag="v$(cat VERSION)"
python3 scripts/version.py check-tag "$tag"
git tag -a "$tag" -m "ABTV $tag"
git bundle create releases/abtv-main.bundle main "refs/tags/$tag"
git bundle verify releases/abtv-main.bundle
```

6. 仅在获准远程发布时，从正式仓库执行 `git push origin main` 和 `git push origin "refs/tags/$tag"`。只有推送 v* 标签触发发布。普通分支推送和 PR 不触发。检查 Actions 的 Android Release 任务。工作流校验标签和重复 Release，计算编号，执行测试与 Lint、构建和签名，发布 arm64-v8a 与 armeabi-v7a 两个 APK、SHA256SUMS 和 build.number。签名步骤结束后清理临时密钥库。
7. 失败时查看对应步骤。先核对签名配置、上版编号和日志章节。未发布的同一提交可重跑失败任务。已发布版本发现问题时发布下一版本。

## 发版后验证

用 `gh release view "$tag"` 比对标签、中文说明和四个附件，执行 `gh release download "$tag" -D "$dir"` 下载至预先创建的空目录。在该目录运行 `sha256sum -c SHA256SUMS`。逐包检查 aapt2 dump badging、apksigner verify --print-certs。确认 com.sarklam.abtv、最低 API 28、versionName 与标签对应、versionCode 等于附件编号且高于上版、单一 ABI、原证书、LAUNCHER 与 LEANBACK_LAUNCHER 均存在。

设备验收由监督方在匹配 ABI 的授权设备上完成。检查首次安装和覆盖安装成功，系统设置中的版本正确，电视与普通桌面可见并能启动。复核旧偏好、遥控焦点、手机与平板及电视的横屏锁定、触摸播放和错误上报脱敏。当前本机不运行模拟器，未测项目明确标注。

## 应用内更新验收

自 0.0.3 起，客户端通过 network 的 Updates.kt 访问 sarklam1998/abtv 正式版。保持公开 latest/download/SHA256SUMS 可用，每行是 64 位十六进制摘要、两个空格和 abtv-x.y.z-ABI.apk，不带目录。两个 ABI 各一行且版本一致。download/vx.y.z/ 下必须同时提供纯数字 build.number 和相应的 APK。更新要求版本名不降低、构建号严格增加、签名证书与已安装包一致。更改命名、签名或地址前先为旧客户端安排兼容方案。

发布后从直连及 Updates.kt 中每个镜像前缀分别取上述附件，核对 HTTP 状态、哈希和实际内容，排除 HTML 错误页与过期缓存。记录日期和失效线路。由监督方用旧版验证检查、按 ABI 下载、镜像失败回退、安装授权与覆盖安装。校验失败时不得绕过签名或降级检查。禁止在客户端嵌入签名私钥或 GitHub 写入凭证。
