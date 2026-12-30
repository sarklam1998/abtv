---
name: bilibili-network
description: 维护 abtv 独立网络模块，按 PiliBTRTV 核对 B 站接口、访客会话、WBI、二维码登录、播放地址和 CDN。适用于上游同步、请求失败和加载缓慢排查。
---

# abtv 网络维护

只参照 [PiliBTRTV](https://github.com/gordonpow/PiliBTRTV) 的接口行为。本机只读参考目录为 `/home/hatch/workspace/abtv-refs/PiliBTRTV`，起始快照 `b84e969`。未见许可文件，独立实现，勿搬运源码。bv 用于界面与播放器。

## 查找修改点

- 在 `:network` 的 `network/src/main/kotlin/com/sarklam/abtv/network/` 维护协议。路径与签名开关在 `Endpoints.kt`，参数、超时和重试在 `Api.kt`，签名在 `Wbi.kt`，响应和 DASH 轨道在 `Models.kt`。
- 对照上游 `lib/services/api/{base,video,auth,playback,fav}_api.dart` 和 `lib/services/btr/btr_cdn.dart`。需要查签名变动时按 `signWithWbi` 找定义。不要将账号、临时 URL、请求头转储或二维码数据写入日志和测试夹具。
- 保持 JVM 模块不依赖 Android。应用通过 `Storage.kt` 实现 ApiSession，`Hardware.kt` 注入硬件能力判断，`Dash.kt` 保留分段字节范围和接口给出的备用 URL。

## 请求清单

常规接口基址为 `https://api.bilibili.com/x/`。统一浏览器 UA 和 `https://www.bilibili.com/` Referer。首次缺少访客状态时用 `frontend/finger/spi` 建立 buvid3/4，限制等待时间，复用 OkHttp 连接池。只有 API 和 passport 两个 HTTPS 主机可携带会话，封面、弹幕和 CDN 独立请求。

| 功能 | 路径与注意点 |
| --- | --- |
| 首页和排行 | `web-interface/popular` 用 pn、ps，另有 `web-interface/popular/precious` 和签名的 `web-interface/ranking/v2` |
| 搜索 | `web-interface/wbi/search/type`，WBI，keyword、search_type=video、page、pagesize=20、order=totalrank |
| 详情和相关 | `web-interface/view` 获取 pages 的 cid，`web-interface/archive/related` 使用 bvid |
| 播放和弹幕 | `player/wbi/playurl`，WBI，bvid、cid、qn、fnval=4048、fnver=0、fourk=1。弹幕 `https://comment.bilibili.com/{cid}.xml` |
| 登录 | 在 passport.bilibili.com 的 `/x/passport-login/web/qrcode/` 下调用 generate、poll，用 nav 核验身份 |
| 个人内容 | `web-interface/history/cursor`、`v3/fav/folder/created/list-all`、`v3/fav/resource/list` |

WBI 从 `web-interface/nav` 取 wbi_img，访客 code=-101 也可能有数据。取文件名去扩展，拼接后按 Wbi 的位置表混排取 32 字符。加入秒级 wts，按键排序，过滤值中的 `!'()*`，以 UTF-8 编码，空格用 %20。查询串与混排结果拼接后计算 MD5 小写摘要作 w_rid。缓存两小时，签名失败只刷新重试一次，持续受限时展示错误并交给用户选择重试。

## 播放与 CDN

- 对照 UGC playurl。对照 play_params.dart 和 prefetch_service.dart，默认 qn=80，快速模式 qn 不高于 32，不额外传 platform。保留 voice_balance=0、web_location=1315873、游客 try_look=1。签名前在 Endpoints.kt 的 playbackFields 生成 gaia_source、isGaiaAvoided 与 dm_img 系列参数。-351、-352 或 -403 时刷新 WBI 并重新生成字段，最多一次。
- 对照 btr_cdn.dart 和 btr_config.dart 更新 Media.kt。沿用 API 的主备完整 URL，只为普通 bilivideo.com 的 upgcxcode 增补镜像。不得改签名查询串或移植 Akamai、mcdn、资源中继签名。保持媒体无 Cookie、HTTP/1.1、UA、Referer 和 identity 编码，连接与读超时分别为 4 秒和 5 秒。
- 每条轨道独立选择节点，Range 要求 206 与对应 Content-Range。确认空响应、断流、错误字节范围能换节点。Dash.kt 处理 SegmentBase 和备用合并源，播放器负责限时恢复。此处没有引入上游的本机多线程代理。
- 排查播放时执行 `python3 scripts/check_media.py --frame`。核验音视频头和首段的 206、ftyp、sidx、moof、mdat 以及 FFmpeg 首帧。只记录状态、范围与编码，区分媒体可读与设备实际出画。

PlaybackRequests.kt 用 bvid、cid、目标画质、编码偏好和音频模式匹配一次性预取结果，60 秒失效。Media.kt 只回传节点主机名用于本地调试，IPv4 过滤和附加镜像选项只影响媒体请求。

## 同步与回归

1. 在参考仓库用 `git rev-parse --short HEAD` 记录目标快照，对照上次记录执行 `git diff <旧提交> HEAD -- lib/services/api lib/services/btr`。只读目录不做 pull。逐项检查 URL、参数、签名、响应、超时和登录状态差异。
2. 在 Endpoint 和 Api 收敛变更，更新对应解析器和 `scripts/check_api.py`。保留旧字段兼容和匿名路径，给修改增加合成数据测试。
3. 执行 `./gradlew :network:test :app:testDebugUnitTest`。优先用离线样例核对请求参数、签名、解析与失败重试，本地验收无需联网或启动设备。
4. 把新快照、变更和验证情况写进本文件或更新日志。不要向 Sentry 传入原始请求或异常文本。

## 空降助手

对照 BilibiliSponsorBlock/plugin c027e79 的 src/requests/background/segmentRequest.ts、src/utils/hash.ts、config.json.example 及官方节点列表。Endpoint.segments 以 BV 号一次 SHA-256 的前四位十六进制字符请求 GET https://bsb.prts.cc/api/skipSegments/{prefix}。独立无 Cookie 客户端，关闭时不请求。Sponsor.kt 过滤同桶其他 BV、不同 CID、未选类别、非 skip 动作、重复和无效时间。接口失败不影响播放。更新时跑 SponsorTest，并用公开样本比对实际响应。bdFun 9520bd8 只用于参考本地片段交互、弹幕过滤、移动画质与手势，B 站主接口继续对照 PiliBTRTV。
