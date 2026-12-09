---
name: 巡礼相机 · Pilgrim Journey Design System
version: 2.0.0
scope: Full Android APP (MainActivity, AgentAssistantActivity, MyPaWorkspace, PilgrimDiaryActivity, TravelPlanActivity, SettingsActivity, AgentSettingsActivity, AccountActivity, FeatureGuideActivity)
shadcn_style_match: rhea
colors:
  background: "#F4F7FF"
  foreground: "#181D31"
  card: "#FFFFFF"
  card-foreground: "#181D31"
  popover: "#FFFFFF"
  popover-foreground: "#181D31"
  primary: "#5B6CFF"
  primary-foreground: "#FFFFFF"
  secondary: "#ECEFFF"
  secondary-foreground: "#3A49D6"
  muted: "#F8FAFF"
  muted-foreground: "#56627F"
  accent: "#FFF0F6"
  accent-foreground: "#C81E68"
  destructive: "#D92D20"
  destructive-foreground: "#FFFFFF"
  border: "#DCE3FA"
  input: "#DCE3FA"
  ring: "#5B6CFF"
  success: "#0F7B58"
  success-surface: "#E3F9F3"
  warning: "#9A5400"
  warning-surface: "#FFF7E6"
  dark:
    background: "#0E1324"
    surface: "#171E35"
    surface-elevated: "#1E2744"
    border: "#2F3B63"
    foreground: "#F2F5FF"
    body: "#CBD5F2"
    muted-foreground: "#9BA7C9"
    primary: "#7C8CFF"
    primary-foreground: "#0B1024"
    accent: "#FF7AB6"
rounded:
  xs: "6px"
  sm: "10px"
  md: "12px"
  lg: "16px"
  xl: "20px"
  2xl: "24px"
  pill: "9999px"
spacing:
  unit: "4px"
  page-x: "16px"
  section-gap: "20px"
  card-padding: "16px"
  control-gap: "8px"
typography:
  sans: "Inter Variable, PingFang SC, Noto Sans SC, Roboto, system-ui, sans-serif"
  mono: "JetBrains Mono Variable, ui-monospace, monospace"
---

# Design System: 巡礼相机（Pilgrim Journey APP）

> 单一设计真源，覆盖全 APP 8 大页面（首页识图、`巡礼助手`、`我的 PA`、巡礼手帐、待出行计划、应用设置、助手设置、账号与引导），并作为 `shadcn` 交互规范沙盒与 Android Material 3 原生实现的统一基准。

---

## 1. Visual Theme & Atmosphere

**巡礼相机**的视觉气质是 **「晴空手帐 · 液态玻璃 · 轻快弹跳」**（Airy Anime Travelogue + Frosted Glass + Brisk Spring Motion）。页面底层并非冷硬纯白，而是一张带有极光天蓝与樱粉微晕、淡雅路线弧线与纸飞机轨迹的晴空画布（`#F4F7FF`）；夜间自动过渡为 **「星夜巡礼」** 深邃靛蓝夜空（`#0E1324`）点缀柔和星芒。

前景内容以极轻的 1dp 细描边浮层、半透明毛玻璃胶囊与无边框编辑流呈现，避免厚重黑影与多余嵌套框线。所有交互遵循 **120Hz 轻快弹簧物理手感**（仅操作 `alpha` / `translationY` / `scale`，时长 170–300ms，支持无障碍动效关闭降级），让每一次识图、切换模型、打卡盖章、确认行程都像在精装圣地手帐上轻快落印。

---

## 2. Color Palette & Roles

### 2.1 Primary Foundation（晴空天蓝 · 默认主题 `default`）
| 语义角色 | 名称 | 色值 | 用途 |
| :--- | :--- | :--- | :--- |
| `background` | **晴空画布（Luminous Sky Canvas）** | `#F4F7FF` | 全页底层画布（配晴空极光矢量底纹） |
| `card` / `surface` | **云白纸面（Cloud Paper）** | `#FFFFFF` | 分组卡片、底部输入坞、侧边栏、BottomSheet 主表面 |
| `muted` / `surface-elevated` | **薄雾蓝面（Mist Surface）** | `#F8FAFF` | 内嵌子卡、快捷意图卡、搜索框、代码/思考链区块 |
| `border` / `input` | **柔靛细线（Soft Indigo Hairline）** | `#DCE3FA` | 1dp 卡片边框、分割线、次级按钮描边 |
| `glass-surface` | **液态玻璃（Liquid Glass）** | `rgba(255,255,255,0.86)` | 顶栏圆形按钮、悬浮输入坞、图片角标 |

### 2.2 Accent & Interactive
| 语义角色 | 名称 | 色值 | 用途 |
| :--- | :--- | :--- | :--- |
| `primary` | **晴空靛蓝（Periwinkle Indigo）** | `#5B6CFF` | 主 CTA、选中 Tab 文字、侧边栏活跃竖条、链接、主图标 |
| `primary-hover` / `pressed` | **深靛按压（Pressed Indigo）** | `#4758EB` | 主按钮按压态 / 高对比文字替补色（对比度 > 5.2:1） |
| `secondary` / `soft-primary` | **浅靛柔底（Soft Indigo Wash）** | `#ECEFFF` | 次级胶囊按钮、选中会话底色、标签柔底 |
| `accent` | **樱粉徽章（Sakura Accent）** | `#FF6B9D` | 巡礼徽章渐变尾色、手帐点缀、星夜副强调 |

### 2.3 Typography & Text Hierarchy
| 语义角色 | 名称 | 色值 | 用途 |
| :--- | :--- | :--- | :--- |
| `foreground` | **深墨夜蓝（Deep Ink Navy）** | `#181D31` | 主标题、卡片标题、输入正文、主标签 |
| `body` | **沉静蓝灰（Calm Slate Body）** | `#3E4863` | 助手 Markdown 长文正文、设置项详细描述 |
| `muted-foreground` | **雾灰次文（Muted Slate）** | `#56627F` | 副标题、时间戳、未选 Tab、辅助说明（较旧 `#64708D` 略深，确保在 `#F8FAFF` 表面达 AA 4.5:1+） |

### 2.4 Functional States
| 语义角色 | 名称 | 文本色 / 描边 / 背景 | 用途 |
| :--- | :--- | :--- | :--- |
| `success` | **巡礼翠绿（Match Emerald）** | `#0F7B58` / `#86EFAC` / `#E3F9F3` | `● PA 已联通`、`✓ 已打卡`、已写入行程印章、桌面 PA 在线 |
| `warning` | **琥珀提醒（Amber Caution）** | `#9A5400` / `#F4D49C` / `#FFF7E6` | 临近闭馆、上下文 60–84%、备用识图模型、待确认提案 |
| `destructive` | **警示朱红（Alert Crimson）** | `#D92D20` / `#FECDC9` / `#FFF1F0` | 停止生成按钮、上下文 ≥85%、删除/撤销操作、表单校验错误 |

### 2.5 Dark Mode（星夜巡礼 · `dark`）与多主题变体
- **星夜巡礼（`dark`）**：Canvas `#0E1324` · Surface `#171E35` · Elevated `#1E2744` · Border `#2F3B63` · Primary `#7C8CFF`（按钮文字建议使用 `#0B1024` 深墨以达 >6.5:1 对比度，或暗底深主色 `#4F5FEF` 配白字）· Text `#F2F5FF` / `#CBD5F2` / `#9BA7C9` · Sakura `#FF7AB6`。
- **薄荷海风（`mint`）**：Primary `#0FA39B`（高对比文字色 `#0B7A74`）· Soft `#E0F7F5` · Elevated `#F5FCFB` · Border `#C7EAE6` · Text `#132A2E` / `#4A666C`。
- **夕阳暖橘（`warm`）**：Primary `#E86A33`（高对比文字色 `#B84A1B`）· Soft `#FFF0E6` · Elevated `#FFF9F3` · Border `#F0DCC8` · Text `#2C1D15` / `#6E5344`。

---

## 3. Typography Rules

| Token | 尺寸 / 行高 | 字重 | 字距 | 适用场景 |
| :--- | :--- | :--- | :--- | :--- |
| `type-display-hero` | `21px / 1.3` | `700` | `-0.015em` | 巡礼助手欢迎页主标题、首页品牌标题 |
| `type-title-page` | `18px / 1.3` | `700` | `-0.01em` | 二级页顶栏标题、BottomSheet 标题 |
| `type-title-card` | `15px / 1.35` | `600–700` | `0` | 卡片主标题、设置项标题、Markdown H2/H3 |
| `type-body` | `14.5px / 1.6` | `400` | `0` | 助手编辑流 Markdown 正文、用户气泡正文、表单输入 |
| `type-label` | `13px / 1.35` | `600` | `0` | 按钮文字、Tab 切换标签、分组小标题、底部模型胶囊 |
| `type-caption` | `12px / 1.4` | `400–500` | `0.01em` | 设置项副标题、机位距离、思考链摘要、Trace 活动行 |
| `type-micro` | `10.5px / 1.2` | `700` | `0.02em` | 徽章（`✓ 已打卡`、`第 03 话`、`草稿`、`PA 已联通`） |
| `type-mono` | `12.5px / 1.55` | `400` | `0` | Markdown 代码块、设备指纹/票据、基线哈希、上下文 Token 计数 |

**排版铁律**：
- 正文行高保持 `1.55–1.65`，确保移动端中文长回复阅读不拥挤。
- 禁止用全大写生硬英文装饰标签（如旧版 `ROUTE SYNC`）替代中文语义标签。

---

## 4. Radius, Spacing, Elevation & Control Heights

### 4.1 统一 6 阶圆角体系（替代各页漂移的 15/18/22/26dp）
| Step | 数值 | 映射组件 |
| :--- | :--- | :--- |
| `xs` | `6px` | 侧边栏活跃竖条、行内代码微底 |
| `sm` | `10px` | 紧凑工具行、菜单项、小徽标、停止按钮变形态 |
| `md` | `12px` | 卡片内小按钮（`导航`/`＋ 候选`）、搜索框、列表选中行 |
| `lg` | `16px` | 快捷意图卡、弹窗表单输入、代码块、思考链容器、次级操作按钮 |
| `xl` | `20px` | 标准分组设置卡、机位横滑卡、路线草稿卡、行程提案票据卡、`我的 PA` 任务卡 |
| `2xl` | `24px` | 底部悬浮玻璃输入坞、浮动 Popover 面板、BottomSheet 顶部圆角（`28px`） |
| `pill` | `9999px` | 顶栏圆形玻璃图标按钮、分段滑块 Tab、状态徽章、发送圆形按钮、追问建议胶囊 |

### 4.2 统一控件高度阶梯（同排控件严格等高）
| 档位 | 高度 | 适用控件 |
| :--- | :--- | :--- |
| **Compact** | `34dp` | 卡片内操作按钮（`导航`/`＋ 候选`）、底部输入坞附属图标/模型胶囊 |
| **Default** | `38dp` | 顶栏圆形玻璃按钮（`38×38`）、侧边栏底栏操作按钮、`我的 PA` 快捷操作按钮 |
| **Standard** | `44dp` | 表单单行输入框、搜索框、主要提交按钮、底部弹窗主 CTA、设置开关行最小触控高度 |

### 4.3 Elevation 策略
- **Flat（0dp）**：画布、无边框编辑流助手回答、空气感欢迎页。
- **Hairline（0dp + 1dp `border`）**：所有分组设置卡、机位卡、路线卡、提案票据、`我的 PA` 任务卡（靠 1dp 细描边与表面明度差分层，不叠重阴影）。
- **Soft Floating（4–8dp 柔光阴影 + 1dp 玻璃描边）**：底部悬浮输入坞、回到底部悬浮球、浮动推理/上下文 Popover。

### 4.4 Motion 动效规范（120Hz 轻快弹簧）
| 动效 Token | 时长 | 曲线 | 用途 |
| :--- | :--- | :--- | :--- |
| `press-down` | `90ms` | `Decelerate` | 按压缩放至 `0.965` |
| `press-release` | `170ms` | `Overshoot(1.6)` | 松手回弹 + 轻触觉 `CLOCK_TICK` |
| `tab-slide` | `260ms` | `Overshoot(1.3)` | 顶栏分段滑块水平滑动 |
| `popover-reveal` | `260ms` | `Overshoot(1.45)` | 底部锚定 Popover 弹起 |
| `card-pop` | `300ms` | `Overshoot(1.35)` | 新卡片/消息/错峰列表（步进 `45–65ms`） |
| `stamp-seal` | `320ms` | `Overshoot(2.0)` | 确认写入行程印章落印 + 琥珀微闪 |

---

## 5. Component Recipes & Domain Primitives

1. **Glass Header + Spring Segmented Tabs**：单行 38dp 圆形玻璃图标按钮 + 居中双段弹簧滑块，顶栏高度控制在 ~52dp 以内。
2. **Editorial Chat Flow（对标 `shadcn` `MessageScroller` / `Message` / `Bubble`）**：
   - 用户消息：右侧非对称柔和胶囊气泡（圆角 `18/5/18/18`）。
   - 助手回答：无外框直接落在画布上的编辑流排版，22dp 品牌头像 + Markdown 排版 + 底部轻交互栏（`复制` / `重新生成`）+ 追问胶囊。
3. **Assistant Activity `Trace`（Phase 2 目标）**：思考链、圣地检索、手帐读取、待出行校验统一为 `TraceLine` + `TraceCollapsible` 折叠轨迹行（`检索中 → 已检索 6 处机位`），取代零散横幅。
4. **System `Marker`（Phase 2 目标）**：日期分隔与 `/compact` 上下文压缩记录改为极简居中横线 `Marker`，减少对话流打断。
5. **Pilgrimage Ticket & PA Confirmation（对标 `shadcn` `Confirmation`）**：顶部 3dp 主题渐变条 + 清晰差异预览 + 主/次分离操作区 + 落印反馈；所有云端写入与桌面派单强制两步确认。
6. **Floating 2-Row Composer Dock（对标 `shadcn` `InputGroup`）**：24dp 悬浮玻璃坞，Row 1 图标按钮 + 多行无框输入，Row 2 `● PA 已联通` + Codex 圆环上下文 + 满载才现的 `压缩` + 模型推理胶囊 + 变形发送/停止按钮。

---

## 6. Do's and Don'ts（硬约束）

- **DO**：每组操作区域只保留 **1 个主强调按钮**（`primary`），其余用 `secondary` 或 `outline` 区分层级。
- **DO**：暗黑模式与多主题全部走语义 Token（`AppThemeStyler.Palette` / CSS variables），不得在业务组件写死 `#FFFFFF` 或 `#000000` 文本。
- **DO**：所有弹窗表单用分组 `Field` + 行内错误提示，不只依赖瞬间消失的 Toast。
- **DON'T**：禁止在卡片内继续套厚边框卡片（双层强描边），子项一律使用无框或 `surface-elevated` 轻底。
- **DON'T**：禁止把主按钮文字放在对比度低于 `4.5:1` 的浅色高亮底上；实测 `#5B6CFF` / `#0FA39B` / `#E86A33` / `#7C8CFF` 配白字在小字号下均低于 `4.5:1`，需在 `primary` 实心按钮采用深一阶安全色或 `dark.primary-foreground: #0B1024`。
- **DON'T**：禁止对同一页重复放两个等权主入口（如顶栏已有「我的 PA」分段 Tab，侧边栏底栏只保留弱化辅助跳转）。

---

## 7. Known Gaps（全 APP 审计发现，直接指导 Phase 2–4）

1. **按钮与文本对比度缺口**（实测将在 `shadcn` 规范页自动标红）：
   - `default` 主题 `#5B6CFF` 上白字为 `4.35:1`（接近 4.5:1，将实心按钮主色微调至 `#4B5CF0` 即可稳过 `5.0:1`）。
   - `dark` 主题 `#7C8CFF` 上白字仅 `3.28:1`，改为深墨字 `#0B1024` 可升至 `6.8:1`；`mint`（`#0FA39B`）与 `warm`（`#E86A33`）同理需配深一阶按钮色或深墨文字。
   - `muted-foreground` 旧值 `#64708D` 在 `#F8FAFF` 表面为 `4.77:1`，但在带透明度玻璃底上偏轻，收紧到 `#56627F` 更稳健。
2. **全 APP 跨页一致性缺口（Phase 2–4 逐项修复）**：
   - `MainActivity` 顶栏按钮尺寸（`46dp`/`15dp` 圆角）与二级页玻璃顶栏（`38dp` 圆形）未对齐。
   - `TravelPlanActivity` 仍残留英文 `✦ ROUTE SYNC` 徽章与 `26dp` 非标空态卡。
   - `PilgrimDiaryActivity` 操作栏按钮高度在 `40dp` / `48dp` 混用。
   - `MyPaWorkspaceController` 头部与审批卡片存在多个等权按钮竞争视觉焦点，空态卡片未统一。
   - `AgentAssistantController` 思考链、工具调用步骤、压缩摘要与代码块尚未完全升级为 `Trace` / `Marker` / `CodeBlock` 规范。
