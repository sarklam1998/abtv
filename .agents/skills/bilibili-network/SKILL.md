---
name: bilibili-network
description: 维护 abtv 独立网络模块，按 PiliBTRTV 核对 B 站接口、访客会话、WBI、二维码登录、播放地址和 CDN。适用于上游同步、请求失败和加载缓慢排查。
---

# abtv 网络维护

只参照 PiliBTRTV 的接口行为。本机只读参考目录为 `/home/hatch/workspace/abtv-refs/PiliBTRTV`，起始快照 `b84e969`。未见许可文件，独立实现，勿搬运源码。bv 用于界面与播放器。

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

## 同步与回归

1. 在参考仓库用 `git rev-parse --short HEAD` 记录目标快照，对照上次记录执行 `git diff <旧提交> HEAD -- lib/services/api lib/services/btr`。只读目录不做 pull。逐项检查 URL、参数、签名、响应、超时和登录状态差异。
2. 在 Endpoint 和 Api 收敛变更，更新对应解析器和 `scripts/check_api.py`。保留旧字段兼容和匿名路径，给修改增加合成数据测试。
3. 执行 `./gradlew :network:test :app:testDebugUnitTest`。需要时运行一次 `python3 scripts/check_api.py`，仅记录状态和数量。检查首页、搜索、详情、错误重试和返回焦点。模拟器无需跑播放性能。
4. 把新快照、变更和验证情况写进本文件或更新日志。不要向 Sentry 传入原始请求或异常文本。
