---
name: abtv-release
description: 发布 ABTV 新版本或修复未成功的发版时使用。选择版本与标签、编写中文日志、测试和签名双 ABI APK、创建 v* 标签、核查 GitHub Actions 产物、交接 bundle 及验证覆盖安装。
---

# ABTV 发版

在项目根目录操作。先查看 VERSION、build.number、CHANGELOG.md、README.md、gradle/version.gradle 和 .github/workflows/release.yml。常规仓库使用 git。本机若存在 .local-git 且原 .git 只读，将下文所有 git 命令替换成 scripts/local-git。由监督方恢复和推送时，只提交本地代码、创建本地标签并交接 bundle。

## 版本

- versionName 取自 VERSION，格式为单个十进制数字组成的 x.y.z。按主版本、次版本、补丁版本理解发布影响，中文日志标注兼容性。项目按成功发布的版本顺序递增，固定进位规则优先于常规 SemVer 自由跳号。首版 0.0.1，下一版 0.0.2。0.0.9 → 0.1.0，0.9.9 → 1.0.0，9.9.9 后先重新确定规则。
- 仅在上一版本已成功发布、准备下一正式版本时执行一次 `python3 scripts/version.py next` 预览，再用 `python3 scripts/version.py bump` 更新 VERSION 和 README。发版失败或尚未发布成功，修复时不升版本号，不执行 bump。沿用同一个标签和日志章节。检查文档链接、APK 文件名和更新日志。标签必须精确等于 v 加 versionName，如 v0.0.2。
- build.number 记录 versionCode。每次标准 APK 构建调用预留一个新号，两种 ABI 共享，失败允许跳号，测试和 Lint 不占号。不得回退。跨机器时把上一 Release 附件 build.number 作为环境变量 ABTV_PREVIOUS_BUILD 的下限。CI 再构建会分配新号，发布验收以附件编号为准。

## 中文更新日志

先用 `gh release list --exclude-drafts --exclude-pre-releases` 核对目标版本之前是否已有成功公开的正式版。内部构建、本地标签、草稿、预发布和失败的发版均不计入。查询失败时改查 GitHub Releases 页面。

- **内容范围**　CHANGELOG 与 GitHub Release 只写用户可见的功能与修复。排除文档、README、截图、技能、开发规范、构建脚本、CI、内部重构及发版过程。纯文档修改不新增日志条目。
- **首次公开发布**（ABTV 为 v0.0.5）面向第一次接触产品的线上用户，完整介绍该版本可用的全部功能。按使用场景归类，写明适用设备、最低系统、操作方式、关键设置和各 ABI 的下载选择。对照实际功能、README 和使用指南核查。不要与内部版本比较，也不要罗列内部提交、构建故障或发版过程。首发示例见 CHANGELOG.md 的 v0.0.5 条目。
- **后续正式发布**只写相对上一个成功公开正式版的变化。用 `git log --no-merges --format='%s' 上一公开标签..HEAD` 和 `git diff --stat 上一公开标签` 核对范围，再检查未提交修改。合并同一功能的重复提交，按功能、修复归类，说明入口、默认值及影响。省略未变功能和空分类。
- 两种日志都用中文，避免敏感信息和未经验证的承诺。每版只保留一个 `## vX.Y.Z` 章节，正文小标题从 `###` 开始，避免被 `scripts/notes.py` 误识别为版本边界。重试沿用原有章节和日志类型。线上文案经人工修订后，同步回对应章节并核对提取结果，保留已发布标签。

后续版本模板如下。

```markdown
## vX.Y.Z

### 功能
- 功能、位置及默认值。

### 修复
- 原先什么场景会遇到什么问题，现在怎样。
```

后续版本示例（假设变更）

```markdown
## vX.Y.Z

### 功能
- 在设置中开启空降助手，可提示或自动跳过社区标记的广告。默认关闭。

### 修复
- 修复使用遥控器返回列表后焦点丢失的问题。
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

1. 确认上版发布状态、提交、标签及编号。先判断是新版本还是未发布修复，再按规则确定版本并写日志。运行 `python3 scripts/notes.py`，确认只输出本版中文内容。
2. 执行 `./gradlew --no-daemon --max-workers=2 :network:test :app:testDebugUnitTest :app:lintRelease :app:assembleRelease`。本机离线可用 scripts/build-cached.sh。
3. 执行 `scripts/sign.sh /home/hatch/workspace/abtv-signing`。该命令调用 scripts/verify.sh，检查版本、ABI、入口、zipalign、apksigner、证书，并写 SHA256SUMS 和 build.number。更新 releases/verification.txt，记录测试结果和未覆盖项。
4. 检查 git status，逐项暂存实现、文档、VERSION 和 build.number。运行 `git diff --cached --check`，提交并确认工作区干净。开发过程中分小步提交，全部验证完成后再推送。禁止覆盖已发布标签。
5. 首次创建标签时按下方命令操作。若同名标签已存在且发版失败，按下文的重试步骤移动标签，然后重新生成并验证 bundle。

```bash
tag="v$(cat VERSION)"
python3 scripts/version.py check-tag "$tag"
git tag -a "$tag" -m "ABTV $tag"
git bundle create releases/abtv-main.bundle main "refs/tags/$tag"
git bundle verify releases/abtv-main.bundle
```

6. 仅在获准远程发布时，从正式仓库执行 `git push origin main` 和 `git push origin "refs/tags/$tag"`。只有推送 v* 标签触发发布。普通分支推送和 PR 不触发。检查 Actions 的 Android Release 任务。工作流校验标签和重复 Release，计算编号，执行测试与 Lint、构建和签名，发布 arm64-v8a 与 armeabi-v7a 两个 APK、SHA256SUMS 和 build.number。签名步骤结束后清理临时密钥库。
7. 失败时先读失败步骤日志并确认是否已产生 Release。已成功发布的版本发现问题时发布下一版本。

## 发版失败或未发布成功

- 例如 v0.0.5 构建失败且没有成功发布，修复后仍是 0.0.5。确认 GitHub Release 和对应 Actions 运行状态。仅有标签不代表发布成功。网络或权限错误不能当作未发布的证据。若有草稿或残缺的 Release，先核对并处理该记录，避免与工作流的重复发布保护冲突。
- 仅重试同一提交的临时故障可重跑原任务。改了代码或工作流时，更新原日志章节与同版 APK 文件名，按清单重新测试、构建、签名，提交修复。每次构建都递增 build.number，换机器时将此前最高构建号传入 ABTV_PREVIOUS_BUILD。误升版本时只还原版本名和文档，保留修复及构建号。
- 对确认尚未成功发布的标签，在最终提交上执行以下本地操作。交接时核对解引用后的提交，并提醒接手者显式更新其已有的同名标签。

```bash
tag="v$(cat VERSION)"
python3 scripts/version.py check-tag "$tag"
git tag -fa "$tag" -m "ABTV $tag ($(cat build.number))" HEAD
test "$(git rev-parse "$tag^{}")" = "$(git rev-parse main)"
git bundle create releases/abtv-main.bundle main "refs/tags/$tag"
git bundle verify releases/abtv-main.bundle
```

- 由监督方推送时到此交接。若已明确授权自行发布，先用 `git ls-remote --refs origin "refs/tags/$tag"` 核实远端旧标签对象 ID。远端没有标签则按首次推送处理。已有未发布标签时，核实对象与预期一致，先推送 main，再使用 `git push --force-with-lease="refs/tags/$tag:$old" origin "refs/tags/$tag:refs/tags/$tag"` 移动同一标签重新触发 Actions。`old` 必须是已核实的远端旧标签对象 ID，不可用提交 ID 代替。若远端已变化，重新核对发布状态，禁止强推其他标签或分支。

## 发版后验证

用 `gh release view "$tag"` 比对标签、中文说明和四个附件，执行 `gh release download "$tag" -D "$dir"` 下载至预先创建的空目录。在该目录运行 `sha256sum -c SHA256SUMS`。逐包检查 aapt2 dump badging、apksigner verify --print-certs。确认 com.sarklam.abtv、最低 API 28、versionName 与标签对应、versionCode 等于附件编号且高于上版、单一 ABI、原证书、LAUNCHER 与 LEANBACK_LAUNCHER 均存在。

设备验收由监督方在匹配 ABI 的授权设备上完成。检查首次安装和覆盖安装成功，系统设置中的版本正确，电视与普通桌面可见并能启动。复核旧偏好、遥控焦点、手机与平板及电视的横屏锁定、触摸播放和错误上报脱敏。当前本机不运行模拟器，未测项目明确标注。

## 应用内更新验收

自 0.0.3 起，客户端通过 network 的 Updates.kt 访问 sarklam1998/abtv 正式版。保持公开 latest/download/SHA256SUMS 可用，每行是 64 位十六进制摘要、两个空格和 abtv-x.y.z-ABI.apk，不带目录。两个 ABI 各一行且版本一致。download/vx.y.z/ 下必须同时提供纯数字 build.number 和相应的 APK。更新要求版本名不降低、构建号严格增加、签名证书与已安装包一致。更改命名、签名或地址前先为旧客户端安排兼容方案。

发布后从直连及 Updates.kt 中每个镜像前缀分别取上述附件，核对 HTTP 状态、哈希和实际内容，排除 HTML 错误页与过期缓存。记录日期和失效线路。由监督方用旧版验证检查、按 ABI 下载、镜像失败回退、安装授权与覆盖安装。校验失败时不得绕过签名或降级检查。禁止在客户端嵌入签名私钥或 GitHub 写入凭证。
