# Big Sight 同图纠正与分镜复测

2026-11-27，Android 主工程 `ui/anime-visual-redesign`。线上 Sites 第 14 版，后端提交 `fa2af18`。

## 作品候选

- 真机选中同一张东京国际展示场照片。Seed 2.1 Lite 首次返回地点，作品卡为 0。同图先前一次曾返回《LoveLive! Superstar!!》，用户确认正确作品是《虹咲学园学园偶像同好会》。
- 历史 Big Sight 手动纠正保存在 `correction_record`，待审核且没有图片指纹。新版用账号与图片指纹读取最近可用的作品纠正。公共学习仍走原审核流程。
- 15:34 真机提交并再次识别，作品出现在首位，卡片显示「来自你对这张照片的纠正」。D1 核对记录 10，待审核且已有指纹。安装保留原登录与应用数据。当前候选卡的来源文字是功能状态，美化时需保留其可读性和作品选择按钮。

## 分镜

- Bangumi 作品为 `296659`。现有点位样例 `4s6dzr90z` 的点位名为「2F 会議棟下」，展馆名位于备注标签。已允许用完整地标标签匹配「东京 Big Sight／東京ビッグサイト」，并验证提到展馆的普通句子不会建立匹配。
- 15:35 真机调用 `/bangumi/296659/points/detail?haveImage=true`。Sites 网关 HTTP 502，内层 Anitabi HTTP 403。手机直接请求官方数据域名也返回 HTTP 403。桌面用官方示例作品和截图得到同样结果。

| 官方端点 | HTTP | CF-Ray |
| --- | --- | --- |
| `api.anitabi.cn/bangumi/115908/lite` | 403 | `a60f67f12af3845a-AMS` |
| `api.anitabi.cn/bangumi/296659/points/detail?haveImage=true` | 403 | `a60f67f80c69fea0-AMS` |
| `api.anitabi.cn/bangumi/296659/lite` | 403 | `a60f73645b03c0f7-AMS` |
| `image.anitabi.cn/points/296659/4s6dzr90z.jpg?plan=h360` | 403 | `a60f736aa9a306e9-AMS` |

[官方开放 API](https://navi.anitabi.cn/docs/api/) 公布了数据接口和图片域名，分镜保留来源标注、跳转及 CC BY-NC-SA 4.0 条款。若需服务方协查，可在 [Anitabi 官方问题区](https://github.com/anitabi/anitabi.cn-document/issues) 附时间、路径和 CF-Ray，询问移动端直连、Worker 出口所适用的访问规则，或维护方可提供的授权数据接入。回归验收还需用真实响应确认点位列表、Big Sight 分镜图和来源信息均能加载。
