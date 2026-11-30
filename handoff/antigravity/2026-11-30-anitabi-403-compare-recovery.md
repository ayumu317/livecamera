# Anitabi 403 与对照台恢复

2026-11-30，Android 主工程 `ui/anime-visual-redesign`。11:53:16 已覆盖安装 2.0 调试包到 PJZ110。手机端 APK 的 SHA-256 与本地构建一致。安装为原应用升级，用户自行复测。

## 复现记录

| 北京时间 | 请求 | 状态 | Cloudflare Ray ID |
| --- | --- | --- | --- |
| 11:53–11:54 | `api.anitabi.cn/bangumi/296659/points/detail?haveImage=true` | 403，HTML | `a626e8929be8c23f-AMS` |
| 11:53–11:54 | `image.anitabi.cn/points/296659/4s6dzr90z.jpg?plan=h360` | 403，HTML | `a626e897be1123e3-AMS` |
| 11:55:16 | `api.anitabi.cn/bangumi/126461/points/detail`，文档示例 | 403，HTML | `a626ea61de94fe9a-AMS` |
| 11:55:17 | `image.anitabi.cn/points/115908/qys7fu.jpg?plan=h160`，文档示例 | 403，HTML | `a626ea659dae270e-AMS` |
| 11:55:18 | 同一示例图，`plan=h360` | 403，HTML | `a626ea6adff6b35c-AMS` |

本机按公开文档发出 GET 请求。响应包含 Cloudflare 拒绝访问提示，未带 `cf-mitigated: challenge`。Bangumi 对作品 `296659` 的查询和巡礼 API 健康检查都返回 200。当天稍早的线上网关复测返回 HTTP 502，错误消息为 `Anitabi HTTP 403`。具体触发规则及受影响的访问范围需由站点维护者查 Ray ID。

官方文档列出数据域和图片域，分镜应保留 `origin`、`originURL` 及文档所列 CC BY-NC-SA 4.0 条件。公开资料中未查到可替代这两个域的第三方 API 或公开申请 Key 的入口。给维护者反馈时可提供上表、Android 直连和网关的现象，询问两类请求适用的接入方式、访问频率以及图片展示授权。本次仅整理复现记录，尚未对外提交。

[Anitabi 官方 API](https://github.com/anitabi/anitabi.cn-document/blob/main/api.md) · [官方问题区](https://github.com/anitabi/anitabi.cn-document/issues) · [Cloudflare 403 文档](https://developers.cloudflare.com/support/troubleshooting/http-status-codes/4xx-client-error/error-403/)

## 建议由 Antigravity 配合的改动

在动漫巡礼结果区提供「选取本地参考图」。检测到点位服务拒绝、同地暂无分镜、已有点位但图片加载失败时，都留出这个入口，并给出各自的状态说明。用户选择参考图后标记「本地参考图」，再用已选实拍图打开现有拉帘／叠图面板。两张图解码成功后启用滑块和模式按钮。

- Android 为参考图使用独立的系统照片选择器，参考图 URI 只用于当前结果的本地对照。取消选择保留当前结果和已选参考图。切换实拍、作品或点位时清理旧参考图，异步回调检查所属结果。
- 保留 `SceneCompareView` 的拉帘、透明叠图、手势和滑块，以及 `dialog_scene_compare.xml` 现有控件 ID。当前 `openFullscreenSceneCompare` 要求存在 `currentSceneReference`，其图片加载器已经支持本地 `Uri`。新增本地入口可与自动分镜入口共用加载和绘制逻辑。
- 自动分镜恢复后继续展示点位、集数／时码和来源链接。用户手动选的图使用独立来源标记，作品封面仍留在作品档案。已确认的作品、地点及候选列表与参考图选择互不影响。

验收使用两张允许使用的本地测试图片。分别覆盖断网时手选参考图后打开拉帘与叠图、取消／更换参考图、切换结果时清理旧图，以及点位 JSON 成功但图片失败。自动分镜的线上验收用东京 Big Sight 作品 `296659`、点位 `4s6dzr90z`，确认点位数据、图片、来源及手机端两种对照模式。

当前状态为安装完成、问题已复现，以上恢复改动待实现。
