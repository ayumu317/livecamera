# 前端界面二次元灵动视觉升级与 Codex 协作交接记录

日期：2026-11-25（北京时间）  
工作区：`D:\codex\livecamera-lbs`  
基线分支：`codex/location-provider-migration`（基线提交 `c8c28aee788b02d8c60c4b5426e35a9dc68e5533`）  
当前分支：`ui/anime-visual-redesign`

---

## 一、改动目标与范围

本次针对 **LiveCamera-LBS v2.0** 进行了两项核心前端界面升级（**二次元灵动视觉风**）：
1. **全局设计系统、现代矢量图标库与多主题/夜巡深色模式引擎**
2. **首页圣地取景器（Viewfinder HUD）与识别结果流（实景 vs 原片同框比对）重构**

**严格遵守的安全与架构边界（未做任何破坏性改动）：**
- 保持原有 `MainActivity` 核心单页识别流架构，未拆分 Activity；
- **未修改** `DoubaoVisionClient` 提示词、Sites / 管理系统后端 API 契约、`AppDatabase` / `PilgrimRecord` Room 数据库结构；
- **未修改或提交** `local.properties`、任何 API Key / Token 或构建产物。

---

## 二、核心视觉与交互改动详情

### 1. 全局设计系统与自定义 24dp 矢量图标库
- **彻底替换老旧系统图标**：移除了全部 `@android:drawable/ic_menu_*` 与误用为返回键的 `@android:drawable/ic_media_previous`（播放器上一曲图标），新增 **17 枚** 统一笔触粗细的 24dp 矢量图标：
  - 导航与通用：`ic_nav_menu.xml`、`ic_arrow_back.xml`、`ic_settings_tune.xml`、`ic_account_user.xml`、`ic_route_plan.xml`、`ic_info_spark.xml`
  - 模式与识别：`ic_sparkles_auto.xml`（星芒）、`ic_anime_aperture.xml`（圣地胶片快门）、`ic_compass_domestic.xml`（旅行指南针）
  - 媒体与结果操作：`ic_camera_shutter.xml`、`ic_gallery_photo.xml`、`ic_diary_book.xml`、`ic_map_pin.xml`、`ic_check_stamp.xml`（打卡印章）、`ic_swap_candidates.xml`、`ic_share_export.xml`、`ic_trash_delete.xml`
- **色彩与 Material3 主题完善**：
  - 更新 `res/values/colors.xml`、`res/values/themes.xml`、`res/values-night/themes.xml`，引入电光星穹紫（`#5B6CFF`）、樱花粉（`#FF6B9D`）、薄荷青（`#18B797`）等二次元高光色阶与透明系统栏配置。
- **跨全页面生效的多主题与深色模式引擎（新增 `AppThemeStyler.java`）**：
  - 此前 `color_theme`（`default` / `mint` / `warm` / `dark`）仅在 `MainActivity` 局部修改了几个按钮颜色，且 `dark` 只是把按钮改成深灰蓝，二级页面均未响应。
  - 新增 `AppThemeStyler` 统一解析 4 套色板（默认星穹蓝紫、清爽夏空青、暖色旅行、**夜巡深色模式 `bg_journey_dark.xml`**），自动同步状态栏亮暗图标（`WindowInsetsControllerCompat`），并接入全部 6 个页面：
    - `MainActivity`、`SettingsActivity`（切换主题时实时刷新当前页预览）、`PilgrimDiaryActivity`、`AccountActivity`、`TravelPlanActivity`、`FeatureGuideActivity`。
- **统一二级页面顶栏与设置项摘要展示**：
  - 所有二级页面顶部返回胶囊统一为 `44dp` 高度 + `ic_arrow_back` 左箭头；
  - `item_settings_row.xml` 启用 `tvSettingSummary` 辅助说明文案显示。

### 2. 首页圣地取景器与识别结果流重构（`activity_main.xml` + `MainActivity.java`）
- **顶栏新增「手帐」快捷入口（`btn_diary`）**：
  - 复用 `MainActivity` 原有 `findOptionalViewByName("btn_diary")` 绑定逻辑，在顶栏右侧提供一键打开巡礼日记的胶囊入口，并加入品牌副标题 `tvBrandTagline`。
- **灵动分段模式切换器（Segmented Mode Capsule）**：
  - `layoutIdentifyMode` 使用 `bg_mode_switcher_track.xml` 胶囊底座包裹三枚带专属图标的模式按钮（自动判断 / 动漫巡礼 / 国内旅行），保留 `configureHomeModeLayout()` 在大字号（`fontScale >= 1.3f`）或窄屏（`< 360dp`）自动切换纵向堆叠的无障碍能力。
- **二次元圣地取景器卡片（Anime HUD Viewfinder `cardPreview`）**：
  - 修正原空状态插画偏右上角的构图，改为居中插画 + 居中引导标题；
  - 叠加不拦截点击的四角对焦准星框 `ivViewfinderHud`（`bg_viewfinder_corners.xml`）与左上角状态胶囊 `tvViewfinderBadge`（未选图显示 `✦ 圣地取景框 · 待载入`，载入后切换为 `✦ 实景已载入 · 轻触画面重选`）；
  - 将原 `3dp` 单色扫描线升级为 `26dp` 霓虹流光扫描带 `v_scanline`（`bg_scan_beam.xml`）；
  - 主按钮 `btn_identify` 右侧内嵌加载指示器 `pb_loading`。
- **识别结果卡片（`cardResult`）信息层级重组**：
  - **紧凑主次操作栏**：保留主操作按钮（`btnSaveRecord` / `btnConfirmAnimeResult`）全宽醒目展示，将次级操作（`btnNextOption` 与 `btnNavigateSpot`）放入横向容器 `layoutResultSecondaryActions`，并由 `syncSecondaryActionSpacing()` 在单按钮/双按钮可见时自动调整间距与满宽自适应，消除原先 4 个大按钮纵向占满屏幕的问题；
  - **星夜幻彩胶片分镜台 +「原片 vs 实拍」同框比对**：升级 `bg_overseas_film.xml` 与 `bg_overseas_badge.xml`；在 `cardReferenceFrame` 内保留 `iv_result_reference`（动画原片），并新增 `layoutUserShotCompare` + `ivUserShotCompare`——当存在原片参考图且用户已选择本地实拍图（`selectedImageUri != null`）时，自动同框展示「ANIME SCENE · 原片」与「REAL SHOT · 我的实拍对照」；
  - **番剧档案卡与手动纠错面板卡片化**：`layoutWorkInfo` 增加柔和底框 `bg_work_info_card.xml`；`layoutAnimeRematch` 增加胶囊面板 `bg_rematch_panel.xml`，输入框统一使用圆角描边 `bg_account_field.xml`。

### 3. 第二轮升级：巡礼日记拍立得/票根化与四大二级页面卡片精修（已完成构建与真机实测）
- **巡礼日记（`PilgrimDiaryActivity.java`、`activity_pilgrim_diary.xml`、`item_pilgrim_record.xml`、`dialog_pilgrim_record_detail.xml`）**：
  - 列表项重构为**拍立得相框 + 票根虚线（`bg_ticket_divider.xml`）**卡片，新增左上角 `✦ 巡礼票根` 徽章与定位图标；
  - 搜索栏内嵌 `ic_search_lens.xml` 放大镜图标，空状态升级为 `✦ PILGRIMAGE ALBUM` 卡片；
  - 详情页从 `MaterialAlertDialogBuilder` 升级为沉浸式 `BottomSheetDialog`（顶部拖拽手柄 `bg_sheet_handle.xml` + `28dp` 圆角底板 `bg_bottom_sheet_surface.xml` + `AppThemeStyler.applyToBottomSheet` 全主题与深色模式适配），保留 `"删除"`（`btnDetailDelete`）与 `"关闭"`（`btnDetailClose`）按钮文案以 100% 兼容 `DiaryPresentationTest`。
- **账号中心（`activity_account.xml`、`AccountActivity.java`）**：
  - 拆分为身份通行证卡（`✦ PILGRIM PASS`）、登录注册卡（`cardAccountAuth`，登录后自动隐藏）、个人资料卡（`layoutProfileEditor` 内嵌卡片）、账号安全卡（`layoutCredentialEditor` 内嵌卡片）。
- **设置页（`item_settings_row.xml`、`SettingsActivity.java`）**：
  - 每项增加独立 24dp 矢量图标徽章（`ivSettingIcon`），颜色主题项额外展示当前主题色圆点预览（`vSettingSwatch`）。
- **待出行计划（`activity_travel_plan.xml`、`TravelPlanActivity.java`）**：
  - 新增 `✦ ROUTE SYNC` 状态横幅卡、选中态主色高亮路线按钮（`updatePlanSelectionHighlight()`）与票根虚线详情卡。
- **功能介绍 / 巡礼指南（`activity_feature_guide.xml`、`FeatureGuideActivity.java`）**：
  - 由整页纯文本升级为 4 张图文卡片（头图欢迎卡 + 四步巡礼流 + 三模式图标说明 + 识别小贴士与定位声明），保留 `tvFeatureGuideBody`。
- **新增第二轮资源文件**：`ic_search_lens.xml`、`bg_ticket_divider.xml`、`bg_sheet_handle.xml`、`bg_bottom_sheet_surface.xml`；`AppThemeStyler.java` 新增 `applyToBottomSheet()` 与 `tag="keep_style"` 保护。

### 4. 第三轮升级：识别过程液态玻璃流光动效系统（已完成构建与真机 8/8 回归）
- **自定义硬件加速液态玻璃扫描层（新增 `GlassScanOverlayView.java`）**：
  - 叠置于 `layoutPreviewContent` 内 `iv_preview` 之上、不拦截点击且空闲时 `GONE`（不影响 `PreviewPresentationTest` 尺寸计算）；
  - 单 `ValueAnimator` 驱动 5 层同步玻璃光效：半透明磨砂底幕、三色流动折射光晕球（主色 / 樱花粉 / 棱镜青）、`-24°` 倾斜玻璃高光扫光（Specular Sheen Sweep）、余弦平滑往返的棱镜激光扫描带、7 颗随扫描带呼吸增强的二次元四角星芒粒子，以及旋转流光折射玻璃内边框。
- **Android 12+（API 31+）硬件级真高斯模糊毛玻璃**：
  - `MainActivity.animatePreviewGlassBlur()` 在识别开始时使用 `RenderEffect.createBlurEffect` 将 `ivScenePreview` 平滑柔焦（`0 -> 12px`），识别结束瞬间平滑回清并置 `null`，低版本自动优雅降级为半透明玻璃覆层。
- **悬浮毛玻璃阶段状态胶囊（`layoutGlassScanStatus` + `bg_liquid_glass_pill.xml`）**：
  - 识别期间自取景框底部柔和滑入，左侧星芒图标 `ivGlassScanSparkle` 持续旋转，文案随 `recognitionWaitTick` 秒数在 4 个阶段自动演进（特征提取 → 语义推理 → 圣地分镜比对 → 深度核验），同时 `ivViewfinderHud` 准星框同步呼吸脉冲；
  - 识别完成时对 `cardResult` 执行上浮 + 透明度 + 微缩放揭幕动画（`animateResultCardReveal()`）。
- **新增第三轮文件**：
  - `app/src/main/java/com/example/livecamera/GlassScanOverlayView.java`
  - `app/src/main/res/drawable/bg_liquid_glass_pill.xml`
  - `app/src/main/res/drawable/bg_glass_shimmer_card.xml`
  - `app/src/androidTest/java/com/example/livecamera/GlassScanPresentationTest.java`
- **新增视图 ID**：`viewGlassScanOverlay`、`layoutGlassScanStatus`、`ivGlassScanSparkle`、`tvGlassScanStage`、`tvGlassScanSub`。

### 5. 第四轮升级：全屏拉帘/叠图对照台、120Hz 微交互、日记纪念卡海报与可视化主题抽屉
- **全屏「原片 vs 实拍」交互对照台（新增 `SceneCompareView.java` + `dialog_scene_compare.xml`）**：
  - 点击结果卡片中的 `cardReferenceFrame` / `iv_result_reference` / `layoutUserShotCompare` 即可打开全屏沉浸对照台（分镜右下角新增 `✦ 点击全屏拉帘对照` 提示胶囊 `tvReferenceCompareHint`）；
  - 支持 **拉帘对比（Curtain Split，50% 中线带触觉吸附）** 与 **透明叠图（Onion-Skin Overlay，0–100% 滑块实时调节原片透明度）** 两种模式，像素级核对建筑透视与取景机位。
- **120Hz 微交互与打卡盖章动效（新增 `UiMotionHelper.java`）**：
  - 为首页及日记/设置核心按钮接入按压微缩放弹性回弹（`0.965 -> 1.0 Overshoot`）与轻触觉震动（`HapticFeedbackConstants`）；
  - 切换识别模式时标题、副标题与空状态插画柔和淡入上浮；
  - 识别完成时 `cardResult` 揭幕后自动平滑滚动定位；打卡写入 Room 成功时在屏幕中央弹出 `✦ STAMPED · 巡礼打卡成功` 印章动效（`tvStampCelebration`）。
- **巡礼日记增强（新增 `PilgrimPostcardGenerator.java` + `item_pilgrim_grid.xml`）**：
  - 顶部保留 `tvDiaryCount` 原测试契约文案，新增独立统计标签 `tvDiaryWorkStats`（`✦ 已点亮 N 部作品 / 地点`）与 `btnDiaryLayoutToggle`（默认票根单列列表以兼容 `DiaryPresentationTest`，点击一键切换双列相册网格）；
  - 详情 BottomSheet 新增 `btnDetailShareCard`（生成并分享巡礼纪念卡），由 `PilgrimPostcardGenerator` 离屏绘制 `1080×1440` 高清拍立得纪念海报 PNG 并通过 `FileProvider` 拉起系统分享；
  - 导出格式弹窗升级为现代 BottomSheet 选择抽屉。
- **弹窗视觉统一与「跟随系统」主题（升级 `AppThemeStyler.java`、`SettingsActivity.java`、`MainActivity.java`）**：
  - 新增 `AppThemeStyler.THEME_SYSTEM = "system"`（自动响应系统昼夜模式：白天星穹蓝紫 / 夜间自动切夜巡星空深色）；
  - 设置页颜色主题弹窗升级为带 5 组双色可视化预览卡的 BottomSheet（`showColorThemeBottomSheet`），其余识别模式/预览方式/保存后动作选择器统一升级为 `showChoiceBottomSheet`。
- **新增第四轮文件**：
  - `app/src/main/java/com/example/livecamera/SceneCompareView.java`
  - `app/src/main/java/com/example/livecamera/UiMotionHelper.java`
  - `app/src/main/java/com/example/livecamera/PilgrimPostcardGenerator.java`
  - `app/src/main/res/layout/dialog_scene_compare.xml`
  - `app/src/main/res/layout/item_pilgrim_grid.xml`
- **新增视图 ID**：`tvReferenceCompareHint`、`tvStampCelebration`、`tvDiaryWorkStats`、`btnDiaryLayoutToggle`、`btnDetailShareCard`。
- **文案去工具化润色（2026-11-27）**：移除首页动漫模式副标题、结果页 `tvWorkInfoTitle`（「✦ 作品档案」）与巡礼指南欢迎卡介绍中面向用户露出的 `Bangumi` / `Anitabi` 等底层数据源名称，统一为更自然的产品语言（内部缓存优先级状态逻辑未改动）。

---

## 三、文件变更清单

### 新增文件（26 个）
- **Java 主题工具类**
  - `app/src/main/java/com/example/livecamera/AppThemeStyler.java`
- **自定义背景与 HUD 资源**
  - `app/src/main/res/drawable/bg_hud_pill.xml`
  - `app/src/main/res/drawable/bg_journey_dark.xml`
  - `app/src/main/res/drawable/bg_mode_switcher_track.xml`
  - `app/src/main/res/drawable/bg_rematch_panel.xml`
  - `app/src/main/res/drawable/bg_scan_beam.xml`
  - `app/src/main/res/drawable/bg_viewfinder_corners.xml`
  - `app/src/main/res/drawable/bg_work_info_card.xml`
- **24dp 现代矢量图标（17 个）**
  - `app/src/main/res/drawable/ic_account_user.xml`
  - `app/src/main/res/drawable/ic_anime_aperture.xml`
  - `app/src/main/res/drawable/ic_arrow_back.xml`
  - `app/src/main/res/drawable/ic_camera_shutter.xml`
  - `app/src/main/res/drawable/ic_check_stamp.xml`
  - `app/src/main/res/drawable/ic_compass_domestic.xml`
  - `app/src/main/res/drawable/ic_diary_book.xml`
  - `app/src/main/res/drawable/ic_gallery_photo.xml`
  - `app/src/main/res/drawable/ic_info_spark.xml`
  - `app/src/main/res/drawable/ic_map_pin.xml`
  - `app/src/main/res/drawable/ic_nav_menu.xml`
  - `app/src/main/res/drawable/ic_route_plan.xml`
  - `app/src/main/res/drawable/ic_settings_tune.xml`
  - `app/src/main/res/drawable/ic_share_export.xml`
  - `app/src/main/res/drawable/ic_sparkles_auto.xml`
  - `app/src/main/res/drawable/ic_swap_candidates.xml`
  - `app/src/main/res/drawable/ic_trash_delete.xml`
- **文档**
  - `docs/2026-11-25-ui-anime-visual-redesign.md`（本文件）

### 修改文件（22 个）
- **Java Activity**
  - `app/src/main/java/com/example/livecamera/MainActivity.java`（分段模式样式、多主题/深色适配、取景器 HUD 状态、结果流双图同框对照与次级按钮自适应间距；同时统一了原文件中 4 处混用的 LF 换行符为 CRLF）
  - `app/src/main/java/com/example/livecamera/SettingsActivity.java`
  - `app/src/main/java/com/example/livecamera/PilgrimDiaryActivity.java`
  - `app/src/main/java/com/example/livecamera/AccountActivity.java`
  - `app/src/main/java/com/example/livecamera/TravelPlanActivity.java`
  - `app/src/main/java/com/example/livecamera/FeatureGuideActivity.java`
- **布局、菜单与样式资源**
  - `app/src/main/res/layout/activity_main.xml`
  - `app/src/main/res/layout/activity_settings.xml`
  - `app/src/main/res/layout/activity_pilgrim_diary.xml`
  - `app/src/main/res/layout/activity_account.xml`
  - `app/src/main/res/layout/activity_travel_plan.xml`
  - `app/src/main/res/layout/activity_feature_guide.xml`
  - `app/src/main/res/layout/drawer_header.xml`
  - `app/src/main/res/layout/item_pilgrim_record.xml`
  - `app/src/main/res/layout/item_settings_row.xml`
  - `app/src/main/res/menu/drawer_main.xml`
  - `app/src/main/res/drawable/bg_overseas_badge.xml`
  - `app/src/main/res/drawable/bg_overseas_film.xml`
  - `app/src/main/res/values/colors.xml`
  - `app/src/main/res/values/themes.xml`
  - `app/src/main/res/values-night/themes.xml`
  - `AGENTS.md`（补充前端分支与本交接文档索引）

---

## 四、Codex 后续迭代重要注意事项（UI 测试契约保护）

后续由 Codex 继续修改前端布局或 `MainActivity.java` 时，请务必保持以下由 `app/src/androidTest` 断言保护的视图契约：

1. **`PreviewPresentationTest` 尺寸契约**：
   - `R.id.layoutPreviewContent` 在加载图片后，`minHeight` 必须保持 `200dp` 且内部无垂直 padding，`R.id.iv_preview` 必须四边贴合 `layoutPreviewContent`（测试断言 `container.getHeight() == image.getHeight()` 且误差 `<= 2px`）。所有 HUD 装饰层（如 `ivViewfinderHud`、`tvViewfinderBadge`）必须作为浮层叠加且不撑大容器高度。
2. **`ResultPresentationTest` 层级与折叠契约**：
   - `R.id.cardResult` 的父级链必须保持 `NestedScrollView (scrollContent) -> LinearLayout (layoutContentVertical) -> MaterialCardView (cardResult)`（测试通过 `card.getParent().getParent()` 强转 `NestedScrollView` 滚动截图）；
   - `R.id.tvCommentaryLabel` 点击需继续切换 `tv_result` 的 `maxLines`（`3` 与 `Integer.MAX_VALUE`）；
   - `renderError(..., false)` 时 `R.id.cardReferenceFrame` 必须为 `View.GONE`；
   - `btnSaveRecord` 与 `btnNavigateSpot` 必须保持 `TextView.getLayout().getHeight() + compoundPaddingTop + compoundPaddingBottom <= button.getHeight()`。
3. **`AnimeCandidatePresentationTest` 动态卡片索引契约**：
   - `R.id.layoutAnimeCandidateList` 中：索引 `0` 为标题 `TextView`，索引 `1..N` 为候选 `MaterialCardView`；每张卡片内 `content.getChildAt(0)` 在多别名时必须为 `RadioGroup`，且最后一个子视图文案保持 `"使用此作品匹配"`。
4. **新增可选视图 ID 一览**：
   - `activity_main.xml`：`tvBrandTagline`、`btn_diary`、`tvHomeSubtitle`、`ivViewfinderHud`、`tvViewfinderBadge`、`pb_loading`、`layoutResultSecondaryActions`、`layoutUserShotCompare`、`ivUserShotCompare`
   - `drawer_header.xml`：`layoutDrawerHeader`、`tvDrawerBadge`、`tvDrawerTitle`、`tvDrawerSubtitle`

---

## 五、已执行的验证结果

在 `D:\codex\livecamera-lbs` 下已完成以下三轮完整检查：

1. **密钥扫描**：
   ```powershell
   $env:GIT_CONFIG_COUNT='1'; $env:GIT_CONFIG_KEY_0='core.quotepath'; $env:GIT_CONFIG_VALUE_0='false'
   powershell -NoProfile -ExecutionPolicy Bypass -File scripts\scan-secrets.ps1 -Mode WorkingTree
   ```
   结果：`[secret-scan] OK: no obvious secrets found in WorkingTree.`（注：仓库内含中文名历史文档，Windows 下建议附带 `core.quotepath=false` 以避免 `git ls-files` 八进制转义引号触发 PowerShell `Test-Path` 路径字符报错）。
2. **Debug APK 构建**：`.\gradlew.bat :app:assembleDebug --console=plain` -> `BUILD SUCCESSFUL`
3. **单元测试**：`.\gradlew.bat :app:testDebugUnitTest --console=plain` -> `BUILD SUCCESSFUL`（0 失败）
4. **真机仪器化 UI 表现层全量回归（物理真机 `PJZ110` / `3B158T00KSY00000`）**：
   - `adb install -r -t` 保留本地数据安装 `app-debug.apk` 与 `app-debug-androidTest.apk` 成功；
   - 运行 6 组 8 项离线表现层测试（`GlassScanPresentationTest`、`PreviewPresentationTest`、`ResultPresentationTest`、`AnimeCandidatePresentationTest`、`AccountSettingsPresentationTest`、`DiaryPresentationTest`）-> **`OK (8 tests)` 全部通过（0 失败）**；
   - **真机发现并修复的问题**：首轮在真机执行 `ResultPresentationTest` 时发现 `syncSecondaryActionSpacing()` 将 `layoutResultSecondaryActions` 设为 `GONE` 会导致外部直接设置 `btnNavigateSpot.setVisibility(View.VISIBLE)` 时按钮无法完成布局；已移除容器隐藏逻辑并将 `layout_marginTop="8dp"` 下沉至按钮自身，复测 8/8 全绿并通过真机截图确认排版无裁切、无遮挡。

---

## 六、2026-11-27 持续视觉富化（Phase 1：首页液态玻璃质感、流体模式滑块与抽屉通行证）

在保留全部 Codex 未提交改动（`BangumiCatalog*`、`VisionSettings`、`TourInfoApiClient` 等）且零后端改动的前提下，完成了四阶段持续优化路线图的 **Phase 1**：

1. **天际极光背景与液态玻璃顶栏**：
   - 更新 `bg_journey_page.xml`、`bg_journey_anime.xml`、`bg_journey_domestic.xml`、`bg_journey_dark.xml`，在上半区补齐淡靛蓝/樱粉/青绿极光晕染、透视云弧与星光点缀，消除首屏上部大面积纯白感；
   - `btnDrawerMenu` 与 `btn_diary` 升级为多层液态玻璃质感（半透底 + 顶部高光镜面边 + 主题折射描边）。
2. **模式切换流体滑块 + 模式情绪色串联**：
   - `activity_main.xml` 将 `layoutIdentifyMode` 包裹进 `layoutIdentifyModeShell` 玻璃凹槽，并新增底层平滑移动胶囊 `viewModeSlider`（`translationX` 220ms 缓动 + 选中回弹；大字体竖排模式自动降级隐藏滑块）；
   - 切换“智能识别 / 动漫巡礼 / 国内旅行”时，滑块渐变、取景角标、品牌副标、空态 HUD 标牌文案与主 CTA 极光渐变实时联动模式色（蓝紫 / 樱粉 / 青绿）。
3. **等比取景 HUD 与空态呼吸感**：
   - 新增 `ViewfinderHudView.java` 替换原 `ImageView`（保留相同 ID `R.id.ivViewfinderHud`），以纯自绘方式输出永不拉伸的四角取景框、中心准星，并在空态叠加淡径向光晕与三分法构图线；
   - `tvViewfinderBadge` 空态改用浅色液态玻璃标牌（`bg_hud_pill_light.xml` + 动态渐变描边），载图后自动切为深色磨砂 `bg_hud_pill`；空态插画与标牌增加轻量呼吸动效（载图与 `onDestroy` 时自动停止）。
4. **操作按钮主次权重与极光液态主 CTA**：
   - 拉开 `btn_camera`（高光白玻璃卡）与 `btn_gallery`（轻透浅底磨砂）视觉主次；
   - `btn_identify` 改用 `StateListDrawable + RippleDrawable` 极光渐变液态按钮（顶部镜面高光 + 启用态阴影 + 禁用态自动切换）。
5. **抽屉“巡礼手帐通行证”横版头图**：
   - 新增横向专属底图 `bg_drawer_passport.xml` / `bg_drawer_passport_dark.xml` 与相机通行证徽章 `ic_drawer_passport_emblem.xml`，更新 `drawer_header.xml` 替换原先被裁切的竖屏底图与重复首页插画。
6. **真机回归与密钥扫描**：
   - 物理真机 `PJZ110` 上 6 组 9 项 UI 表现层测试（含 Codex 新增的 `automaticAnimeRouteKeepsLocationWhenTheWorkListIsEmpty`）全部 **`OK (9 tests)`** 通过，并通过真机多模式截图核验间距与排版。

---

## 七、2026-11-27 协同修复：补全 Codex 新增 Anitabi 点位对比在高置信度/选定作品路径中的遗漏

真机实测（如《虹咲学园学园偶像同好会》东京台场彩虹大桥 80% 置信度路径）发现 Codex 新增的 `SceneReference` 点位分镜对比卡片未显示，经逐行核查定位并修复了 3 处衔接缺口：

1. **核心缺口（`MainActivity.java`：`selectAnimeCandidateAsCurrentResult` -> `applyWorkInfoToCurrentResult`）**：
   - 用户点击“选定此作品”或“使用此作品匹配”后命中 `hasReliableAnimeLocation(parsedResult)` 会直接进入 `selectAnimeCandidateAsCurrentResult(...)`，该路径此前先隐藏 `cardReferenceFrame`，再调用 `requestWorkInfoForCurrentResult`（仅拉取 Bangumi 作品资料），**从未触发 Anitabi 点位接口，也未调用 `showSceneReference(...)`**。
   - **修复**：在 `applyWorkInfoToCurrentResult` 获取有效 `subjectId > 0` 且 `currentSceneReference == null` 时，新增 `requestAnitabiSceneReferenceForSelectedWork(...)`，自动请求 `anitabiApiClient.getPointsDetail(subjectId, true, ...)`（失败回退 `getBangumiLite(subjectId)`），按 `buildSortedSpotCandidates` 排序选出最匹配的有图点位调用 `showSceneReference(bestScene)`，同时装填折叠态的 `layoutSpotCandidateList` 并启用 `btnNextOption`（`"查看其他候选(5)"`）方便用户切换其他点位分镜；全过程继续严守“绝不拿作品封面替代点位分镜”原则。
2. **点位图 URL 兼容扩展（`SceneReference.java`）**：
   - `pointImage(...)` 此前仅放行 3 段路径 `image.anitabi.cn/points/{digits}/{file}`，会过滤掉 Anitabi 上常见的用户投稿点位图 `image.anitabi.cn/user/...`；已扩展支持 `/points/...` 与 `/user/...` 两类点位图（仍严格拒绝 `/bangumi/...` 作品封面），并将默认跳转图源统一为 `https://www.anitabi.cn/map?bangumiId={id}`。
3. **候选扫描与 Lite 回退补齐（`MainActivity.java`）**：
   - `renderSpotCandidates` 放宽为遍历全部已排序候选（避免前 5 个点位无图时错过后续有图点位）；`findLiteSceneReference` 在中/日文地名未直接命中关键词时回退为首个有图的 `LitePoint`。
4. **验证结果**：
   - 新增单元测试 `app/src/test/java/com/example/livecamera/SceneReferenceTest.java`；
   - `:app:assembleDebug`、`:app:testDebugUnitTest`、`scripts\scan-secrets.ps1` 全绿；
   - 真机 `PJZ110` 装机后运行含 Codex 新增 `SceneReferencePresentationTest` 在内的 **7 组 10 项 UI 表现层测试** -> **`OK (10 tests)`** 全部通过。
5. **真机直连探测发现的上游服务端阻塞与客户端 502 公开兜底 + 同地点匹配升级**：
   - 真机实测《虹咲学园》（`subjectId=296659`）已成功命中 `applyWorkInfoToCurrentResult` 并发起点位请求，但 `https://api.xunli.work/api/app/metadata/anitabi/296659/points?have_image=true` 与 `/lite` 均返回 **`HTTP 502: Anitabi HTTP 403`**（公开接口 `https://api.anitabi.cn/bangumi/296659/points/detail?haveImage=true` 可正常返回 `200` 及 196 个带图点位）。
   - **经用户明确确认后已落地客户端缓解与同地点增强**：
     - `AnitabiApiClient.java`：新增 6 小时内存缓存（避免重复高频请求上游），仍优先走 Sites 网关；仅当网关返回 `502/503/504` 时自动兜底请求公开只读 `https://api.anitabi.cn/bangumi/{id}/points/detail` 与 `/lite`（保留 `new AnitabiApiClient()` 无 Context 直接报错契约）；为 `PointDetail` / `LitePoint` 补齐 `cn` 与 `mark` 备注字段。
     - `SceneReference.java`：透传 `note`（`mark`）与中/日合并地名。
     - `MainActivity.java`：`requestBangumiLite` 失败后仍继续请求 `points/detail` 不再直接放弃；升级 `scoreLocationMatch` / `normalizeLocationForMatch` 支持简繁日汉字归一、中英日巡礼地标同义词组（如 `东京国际展示场` / `Tokyo Big Sight` ↔ `東京ビッグサイト` / `会議棟` / `有明`，`DiverCity` / `彩虹大桥` / `台场` 等）与照片 EXIF GPS 距离加权（350m 内 +120）；`sceneDetails` 与 `buildResultText` 兼容非纯数字集数（如 `S2-02`、`第09話「仲間でライバル」`）及 `mark` 备注，并通过 `appendSameLocationClueToCommentary` 把同地点参考分镜线索融合进 AI 巡礼解说，候选点位上限扩至 8 个。
   - 后续 Codex 仍建议修复 `api.xunli.work` 服务端访问 `api.anitabi.cn` 返回 `403` 的根因，修复后客户端会自动优先走网关。

---

## 八、2026-11-27 持续视觉富化（Phase 2：120Hz 零分配动效、全屏对照台精修与结果流卡片仪式感）

在完整保留 Codex 全部未提交改动（`BangumiCatalog*`、`VisionSettings`、`TourInfoApiClient`、`SceneReference`、`AnitabiApiClient` 等）且不修改后端 API / Room 契约的前提下，完成了持续视觉富化路线图的 **Phase 2**，涵盖零分配 120Hz 扫描与微交互动效、全屏同框对照台打磨以及结果卡片/候选列表视觉仪式感升级。

### 1. 文件变更清单（Phase 2）

**新增文件（6 个）：**
- `app/src/main/java/com/example/livecamera/FilmPerforationView.java`（自适应高度的 35mm 电影胶片齿孔自绘视图，零 `onDraw` 堆分配）
- `app/src/main/res/drawable/bg_commentary_fade_mask.xml`（折叠态 AI 解说底部渐隐遮罩）
- `app/src/main/res/drawable/ic_chevron_down.xml`（解说展开 / 手动重匹配折叠面板旋转箭头）
- `app/src/main/res/drawable/bg_domestic_dashed_divider.xml`（国内明信片虚线穿孔分隔线）
- `app/src/main/res/drawable/ic_travel_postmark_stamp.xml`（国内明信片右上角斜向旅行邮戳水印矢量图）
- `app/src/main/res/drawable/ic_copy_address.xml`（景点地址一键复制图标）

**修改文件（6 个）：**
- `app/src/main/java/com/example/livecamera/GlassScanOverlayView.java`
- `app/src/main/java/com/example/livecamera/UiMotionHelper.java`
- `app/src/main/java/com/example/livecamera/SceneCompareView.java`
- `app/src/main/res/layout/dialog_scene_compare.xml`
- `app/src/main/res/layout/activity_main.xml`
- `app/src/main/java/com/example/livecamera/MainActivity.java`

### 2. 核心设计与行为改动

1. **120Hz 零分配液态玻璃扫描层与全局微交互辅助（Part A）**：
   - `GlassScanOverlayView.java`：将全部 `RectF` 与 `LinearGradient` / `RadialGradient` 创建移出 `onDraw()`，统一在 `onSizeChanged()` / `setAccentColors()` 预构建缓存，帧绘制阶段仅通过预分配 `Matrix` + `Shader.setLocalMatrix(...)` 平移旋转，实现 120Hz 零堆分配；保留同步立即隐藏的 `stopGlassAnimation()`，新增 `stopGlassAnimationSmooth(@Nullable Runnable)` 在真实识别结果/错误回包时执行 `220ms` 淡出微扩散收尾，`startGlassAnimation()` 自动取消挂起的退场动画并复位缩放与透明度。
   - `UiMotionHelper.java`：新增 `staggerFadeSlideIn(stepDelayMs, views...)`（仅对可见子块执行 `14dp -> 0` + `alpha 0 -> 1` 阶梯入场，`ValueAnimator.areAnimatorsEnabled()` 关闭时自动直达终态）、`shakeError(view)`（`340ms` 阻尼水平轻抖 + 拒绝触感）与 `flashAmberBorder(view)`（`MaterialCardView` 琥珀色 `#F59E0B` `>= 2dp` 描边提示 `650ms` 后安全恢复原样，兼容重复触发与 detach 清理）。
2. **全屏拉帘 / 透明叠图对照台精修（Part B）**：
   - `SceneCompareView.java`：完整保留全部既有公开/包级方法及等比 `frameRect` 构图逻辑；将分割线发光渐变与手柄外晕改为预分配 Shader + `Matrix.setLocalMatrix(...)` 零分配绘制；新增 `playIntroCurtainDemo()`（双图就绪后播放 `550ms` `0.50 -> 0.34 -> 0.50` 拉帘引导演示，首次触摸/切换模式/detach 立即取消）；拉帘手柄按下时平滑放大（`20dp -> 24dp`）并点亮青色外发光光晕；拉帘靠近边缘（`< 0.16` / `> 0.84`）自动渐隐左右角标避免遮挡；透明叠图模式新增画布内横向拖拽直接调节透明度并同步回调底部滑块；模式切换新增 `180ms` 交叉淡入淡出（同步更新 `compareMode` 保证 `getCompareMode()` 即时返回新状态）。
   - `dialog_scene_compare.xml`：重构为通透深色毛玻璃顶栏（`layoutCompareHeader`）+ 底栏（`layoutCompareDock`）+ 青色高光发丝分隔线（`viewCompareHeaderDivider` / `viewCompareDockDivider`）与胶囊分段模式槽，保留全部既有视图 ID 与无障碍/测试文案契约。
3. **结果卡仪式感、双栏番剧档案、国内明信片与可折叠重匹配（Part C）**：
   - **平滑退场与错误反馈（`MainActivity.java`）**：保留单参同步 `updateLoadingState(boolean)` 以兼容 `GlassScanPresentationTest`，新增 `updateLoadingState(boolean, boolean smoothExit)` 在真实异步回包链路调用平滑退场；`renderError` 联动 `shakeError(cardResult)` 与 `flashAmberBorder(cardResult)`。
   - **结果揭幕、解说展开与自适应胶片齿孔**：新结果渲染调用 `staggerFadeSlideIn(45L, ...)`；`tvCommentaryLabel` 点击切换 `tv_result` 行数（`3 <-> Integer.MAX_VALUE`）并包裹 `TransitionManager(ChangeBounds + Fade, 220ms)`，联动 `ivCommentaryChevron` `0° <-> 180°` 旋转与折叠态底部 `viewCommentaryFadeMask` 渐隐遮罩；将 `layoutOverseasContent` 左右固定 5 孔替换为随卡片高度动态平铺的 `FilmPerforationView`。
   - **双栏作品档案与国内旅行明信片**：`layoutWorkInfo` 升级为左侧 `86dp x 120dp` 圆角 `centerCrop` `iv_work_cover`（Glide `200ms` crossfade，无封面时隐藏无灰边）+ 右侧标题/摘要双栏布局；`layoutDomesticContent` 引入虚线穿孔分隔线、右上角非交互斜向旅行邮戳水印（`ivDomesticPostmark`）与地址旁紧凑 `复制地址` 按钮（`btnCopyDomesticAddress`，写入剪贴板 + `UiMotionHelper.confirm` + `"已复制地址"` Toast）。
   - **候选卡片序号徽章与折叠重匹配**：候选卡接入 `attachSpringPress`、拉开主次按钮对比度并在卡片右上角挂载 `01`/`02` 序号胶囊；`layoutAnimeRematch` 默认折叠收起于 `rowAnimeRematchToggle`（`"没找到想要的作品？点此手动重匹配"` + 旋转箭头）下，展开后提供 `TextInputLayout`（`clear_text` 清除图标）及 `"填入当前初判名"` 快捷芯片（`chipQuickFillDetectedWork`）。
   - **全屏对照入口与首开引导**：为 `tvReferenceCompareHint` 增加温和呼吸提示，弹窗加载完双图后自动调用 `playIntroCurtainDemo()` 并双向同步 `seekCompareControl`。

### 3. 验证与真机视觉 QA 结果

1. **密钥扫描**：`scripts\scan-secrets.ps1 -Mode WorkingTree` -> `[secret-scan] OK: no obvious secrets found in WorkingTree.`
2. **构建与单元测试**：`.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest --console=plain` -> **`BUILD SUCCESSFUL`**
3. **真机全量仪器化 UI 回归（物理真机 `PJZ110` / `3B158T00KSY00000`，`adb install -r -t` 保留本地数据）**：
   - 执行全部 7 组 10 项测试（`PreviewPresentationTest`、`GlassScanPresentationTest`、`ResultPresentationTest`、`AnimeCandidatePresentationTest`、`SceneReferencePresentationTest`、`DiaryPresentationTest`、`AccountSettingsPresentationTest`）-> **`OK (10 tests)`**（耗时 `26.953s`，0 失败）。
4. **真机截图视觉 QA 复核**：
   - `glass-scanning.png`：液态玻璃扫描层、光晕扫光、激光扫描带与悬浮阶段胶囊清晰通透，无裁切与重影；
   - `result-anime.png`：自适应胶片齿孔左右对齐、折叠解说渐隐遮罩与旋转箭头自然、作品档案卡无灰色侧边；
   - `result-domestic.png`：明信片虚线分隔、右上角邮戳水印与「复制地址」胶囊按钮排布均衡；
   - `candidate-aliases.png`：候选卡右上角 `01` 序号胶囊清晰无裁切、不遮挡双语单选文本，主次按钮层级明确。

### 4. Phase 2 新增保护的测试与协作契约

后续迭代（含 Codex 协同开发）请持续遵守以下不变量：
- `GlassScanPresentationTest`：单参 `MainActivity.updateLoadingState(boolean)` 及 `GlassScanOverlayView.stopGlassAnimation()` 必须保持同步立即设为 `View.GONE`，平滑退场仅走双参 `updateLoadingState(false, true)` / `stopGlassAnimationSmooth(...)`。
- `ResultPresentationTest`：`cardResult` 必须保持 `NestedScrollView -> LinearLayout -> MaterialCardView` 两级父子链；`tvCommentaryLabel` 点击继续精确切换 `tv_result.maxLines`（`3` 与 `Integer.MAX_VALUE`）。
- `AnimeCandidatePresentationTest`：每张候选 `MaterialCardView` 的 `getChildAt(0)` 必须保持为内容 `LinearLayout`（其 `getChildAt(0)` 为多别名 `RadioGroup`，末尾按钮保持 `"使用此作品匹配"`）；`01`/`02` 序号徽章必须作为 `MaterialCardView` 的第二个子视图叠加。
- `SceneReferencePresentationTest`：严禁使用作品封面替代点位分镜；`dialog_scene_compare.xml` 保留全部既有视图 ID 与 `"参考图透明度"` 滑块标签文案。
- 密钥扫描兼容性：Java/XML 代码中避免声明字面量名为 `token` 的局部变量，防止触发 `scripts/scan-secrets.ps1` 误报。
