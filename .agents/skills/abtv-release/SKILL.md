---
name: abtv-release
description: 为 abtv 准备版本、构建编号、更新日志、双 ABI Android 签名包和 v* 标签发布，核对 GitHub Release、证书、Sentry 与发版后检查。
---

# abtv 发版

## 版本与编号

- 首版 `0.0.1` 对应标签 `v0.0.1`。`VERSION` 中每段一位，十进制逢 9 进 1。`0.0.9 → 0.1.0`，`0.9.9 → 1.0.0`。到 `9.9.9` 停止自动进位，需重新确定规则。
- `python3 scripts/version.py next` 预览，发下一版时只执行一次 `python3 scripts/version.py bump`。核查 VERSION、README 和 CHANGELOG，重打同版本不 bump。
- `build.number` 是已分配的 versionCode。APK 构建每次调用递增一次，两种 ABI 共享编号。配置阶段预留，失败可跳号，禁止回退。测试和依赖准备不占号。保留最终计数并随版本提交。跨机器构建前用已发布 build.number 设 `ABTV_PREVIOUS_BUILD` 下限。

## 更新日志

用 `git describe --tags --abbrev=0 --match 'v*' HEAD` 找上一标签，运行 `git log --no-merges --format='%s' <上一标签>..HEAD`。首版直接列出 HEAD 历史。按用户可见变化整理，移除内部信息、敏感内容和无关提交。在 CHANGELOG.md 顶部增加唯一章节，例如

```markdown
## v0.0.1

### 新增
- 写明新增功能及入口。

### 改进
- 描述修正的问题和使用影响。

### 安装与限制
写明最低系统、ABI 选择、升级兼容性和未覆盖的验证。
```

使用 `python3 scripts/notes.py` 检查本版说明，与构建版本不匹配时停止发版。

## 构建与发布

1. `./gradlew --no-daemon --max-workers=2 :network:test :app:testDebugUnitTest :app:lintRelease :app:assembleRelease`。本机低内存时可用 `scripts/build-cached.sh`。最低 Android 9（API 28）。本地只做静态验收，设备测试由监督方安排。Release 只保留 arm64-v8a 和 armeabi-v7a。
2. 本机执行 `scripts/sign.sh /home/hatch/workspace/abtv-signing`，复用现有证书。保持签名材料在仓库外，说明文件和密钥库权限 600。不要在命令行参数、日志、缓存归档或提交中泄露密码。GitHub Actions 签名步骤从 Secrets 读取  KEYSTORE_BASE64（PKCS12 单行编码）、KEYSTORE_PASSWORD、KEY_ALIAS、KEY_PASSWORD。缺少密钥或指纹不符时停止，禁止自动换证。
3. Sentry 组织 sarklam，项目 abtv。SENTRY_DSN 通过 GitHub Secret 或本机工程外文件注入。空值关闭上报，正式发版检查注入状态，勿打印值。禁传 Cookie、账号、请求 URL、截图、二维码和异常消息。
4. 运行 `scripts/verify.sh`，比对 aapt2 的版本、包名、双入口和单一 ABI，核对 zipalign、apksigner、两包证书和 SHA256SUMS。对比上版包名、签名证书和 versionCode，确认满足覆盖升级条件。
5. 确定发布提交后用 `python3 scripts/version.py check-tag "v$(cat VERSION)"` 核对。授权发布时创建同名 Git 标签，仅推送该标签。当前工作区由监督方负责恢复与推送，遵守移交安排。只有推送 v* 标签会触发 .github/workflows/release.yml，普通分支推送、PR 与手动触发均未启用。工作流核对 VERSION 和标签，读取上一 Release 编号，执行单测、Lint、双 ABI 构建和验签，再发布两份 APK、SHA256SUMS 和 build.number。不覆盖已有 Release，不移动已发布标签。

## 发版后

在 GitHub 比对标签目标、更新说明和附件。下载两份 APK、SHA256SUMS、build.number 至干净目录，运行 `sha256sum -c SHA256SUMS`，重新核对目标系统、架构、编号、证书。确认 Sentry 版本归属及隐私过滤。记录未覆盖项。

将来实现应用内更新时，按系统 ABI 选包，以 versionCode 判新旧，校验包名、签名连续性、可靠来源和完整性。考虑分批、失败重试、降级保护与 Android 安装授权。当前版本不加入更新客户端。
