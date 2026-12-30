<div align="center">
  <img src="art/icon.png" width="112" height="112" alt="粉色电视与播放键">
  <h1>ABTV</h1>
  <p>为遥控器和触摸操作设计的非官方哔哩哔哩客户端，在电视、手机和平板上横屏看视频。</p>
  <p>
    <a href="https://github.com/sarklam1998/abtv/releases"><img alt="版本 v0.0.6" src="https://img.shields.io/badge/version-v0.0.6-FB7299"></a>
    <a href="LICENSE"><img alt="MIT 许可证" src="https://img.shields.io/badge/license-MIT-3776AB"></a>
    <img alt="Android 9 及以上" src="https://img.shields.io/badge/Android-9%2B-238664">
    <img alt="arm64-v8a 与 armeabi-v7a" src="https://img.shields.io/badge/ABI-arm64--v8a%20%7C%20armeabi--v7a-52657A">
  </p>
  <p>
    <a href="https://github.com/sarklam1998/abtv/releases/latest"><b>下载最新版</b></a> ·
    <a href="docs/screenshots.md">界面预览</a> ·
    <a href="docs/usage.md">使用与隐私</a> ·
    <a href="docs/development.md">开发文档</a> ·
    <a href="CHANGELOG.md">更新日志</a>
  </p>
</div>

## 功能

- **浏览与续播**　看热门、查排行、搜索视频，按分 P 记住播放位置。扫码登录后还可浏览收藏夹和云端历史。
- **横屏播放**　支持硬件解码、画质切换、倍速和连续播放。电视用方向键选集，触屏可双击暂停、横滑定位。
- **弹幕与空降**　调整弹幕大小、密度和透明度，按关键词过滤。空降助手可提示或自动跳过社区标记的片段，默认关闭。
- **个性化**　六套主题可即时切换，还能调整卡片列数、界面缩放和焦点放大效果。

## 下载与安装

从 [GitHub Releases](https://github.com/sarklam1998/abtv/releases/latest) 下载与设备系统匹配的 APK。需要 Android 9 或更高版本。

| 设备系统 | 安装包 |
| --- | --- |
| 64 位 ARM | `abtv-0.0.6-arm64-v8a.apk` |
| 32 位 ARM，包括运行 32 位系统的部分电视盒子 | `abtv-0.0.6-armeabi-v7a.apk` |

在设备上打开 APK，按系统提示允许当前来源安装。电视可用 U 盘转存后从文件管理器打开。安装后可在 **设置 → 设备与关于 → 检查更新** 获取新版。

## 致谢

- [PiliBTRTV](https://github.com/gordonpow/PiliBTRTV) — 参考请求、签名与 CDN 切换行为。参考版本未提供项目级 LICENSE，ABTV 独立实现网络层，未复制其代码。
- [bv](https://github.com/fantasytyx/bv)（MIT）— 参考电视导航、卡片焦点、设置布局与播放器交互。
- [bdFun](https://github.com/QxTeak/bdFun) — 借鉴触摸手势、移动网络画质偏好与弹幕过滤方式。
- [BilibiliSponsorBlock](https://github.com/BilibiliSponsorBlock/plugin) — 空降助手使用其公开接口与社区片段标注。

## 许可

ABTV 采用 [MIT 许可证](LICENSE)，© 2026 Sark Lam。第三方组件遵循各自许可。项目与哔哩哔哩无隶属关系，视频、封面和弹幕归相应权利人所有。
