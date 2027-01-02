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

---

## 九、2026-11-27 持续视觉富化（Phase 3：分层主题引擎、共享毛玻璃顶栏、分组设置与巡礼通行证升级）

基于里程碑提交 `44c7938` 干净基线，在不改动 `VisionSettings` / `TourInfoApiClient` / 后端 API 与 Room 结构的前提下，完成了 **Phase 3** 二级核心页面与主题体系重构。

### 1. 文件变更清单（Phase 3）

**新增文件（9 个）：**
- `app/src/main/res/layout/view_secondary_glass_header.xml`（共享二级页毛玻璃顶栏，含 `btnSecondaryBack`、`tvSecondaryHeaderTitle`、`tvSecondaryHeaderSubtitle`、`tvSecondaryHeaderBadge` 与底部发丝分隔线）
- `app/src/main/res/layout/item_settings_switch_row.xml`（扁平化 `MaterialSwitch` 设置行）
- `app/src/main/res/drawable/bg_secondary_glass_header.xml` / `bg_secondary_glass_header_dark.xml`（浅色/夜巡深色毛玻璃顶栏渐变背景）
- `app/src/main/res/drawable/bg_settings_divider.xml`（`16dp` 内缩发丝分隔线）
- `app/src/main/res/drawable/bg_account_passport_hero.xml` / `bg_account_passport_hero_dark.xml`（浅色/夜巡深色 `PILGRIM PASS` 渐变通行证卡面）
- `app/src/main/res/drawable/bg_avatar_initial_circle.xml`（首字头像圆形渐变徽章）
- `app/src/main/res/drawable/ic_verified_pass.xml`（已登录通行证认证角标）

**修改文件（6 个）：**
- `app/src/main/java/com/example/livecamera/AppThemeStyler.java`
- `app/src/main/res/layout/activity_settings.xml`
- `app/src/main/res/layout/item_settings_row.xml`
- `app/src/main/java/com/example/livecamera/SettingsActivity.java`
- `app/src/main/res/layout/activity_account.xml`
- `app/src/main/java/com/example/livecamera/AccountActivity.java`

### 2. 核心设计与行为改动

1. **主题引擎表面分层与共享二级顶栏（Part A）**：
   - `AppThemeStyler.java` 新增 `isDarkTheme(Context)` 与 `bindSecondaryHeader(activity, headerRoot, title, subtitle, badgeText)`，统一管理返回按钮弹性微交互、状态胶囊与亮暗顶栏切换；
   - `tintViewHierarchy(...)` 扩展支持 `surface_elevated`、`grouped_card`（不透明 `palette.surface` + `0dp` elevation + `1dp` 柔边，避免半透阴影渗色）、`surface_inset`、`divider_hairline`、`secondary_glass_header` 标签，并自动为 `MaterialSwitch` 轨道/滑块与 `TextInputLayout` 前后图标着色。
2. **分组设置卡片、原生开关与 Codex 识图设置对齐（Part B）**：
   - `activity_settings.xml` 接入 `view_secondary_glass_header`（保留状态栏 `WindowInsets` 顶部内边距），将全部 9 项设置归整为 3 组 `grouped_card`（**识别策略**：默认识别模式 / 识图模型 / 识图解析深度；**画面与手帐**：图片预览方式 / 保存后动作；**外观与高级**：颜色主题 / 识别调试信息开关 / 功能介绍 / 调试态后台连接）；
   - `item_settings_row.xml` 改为无双层框的扁平可点击行，新增 `tvSettingBadge`（`"新"` / `"推荐"`）与异步加载 `pbSettingLoading`；`rowRecognitionDebug` 升级为 `item_settings_switch_row.xml`（`MaterialSwitch` 防重复触发同步）；
   - 在不改动 `VisionSettings.java` 键值的条件下，润色 `rowVisionModel`（`"智能推荐（默认）"`、`pbSettingLoading` + `"获取中…"`、`"识图方案"` 抽屉，保留 `"当前默认：..."` 断言文案）与 `rowVisionThinking`（`"识图解析深度"`：`"自动推荐"` / `"快速识图"` / `"深度解析"`），统一保存后提示 `"设置已更新"`，清理冗余旧弹窗代码。
3. **巡礼通行证头卡、真实头像与分组表单（Part C）**：
   - `activity_account.xml` / `AccountActivity.java` 接入 `view_secondary_glass_header`（右上角动态展示 `"已同步"` / `"本地模式"` 状态胶囊）；
   - 顶部身份卡升级为 `PILGRIM PASS` 渐变通行证卡面（`tag="keep_style"` 保护，明暗主题自动切换），内置 `60dp` 圆形 `ShapeableImageView`（`ivAccountAvatar`）+ 首字回退徽章（`tvAccountAvatarInitial`）+ 登录态认证角标（`ivAvatarVerifiedBadge`），通过 Glide `RequestListener` 实现真实头像加载与失败/登出清理回退；
   - 个人资料卡新增 `surface_inset` 实时头像预览条（`ivProfileAvatarPreview` + `350ms` 防抖 `Handler` + `onDestroy` 清理），登录/资料/安全三张表单统一采用 `grouped_card`、前导图标与弹性按钮按压。

### 3. 验证与真机视觉 QA 结果

1. **密钥扫描**：`scripts\scan-secrets.ps1 -Mode WorkingTree` -> `[secret-scan] OK: no obvious secrets found in WorkingTree.`
2. **构建与单元测试**：`.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest --console=plain` -> **`BUILD SUCCESSFUL`**
3. **真机全量仪器化 UI 回归（物理真机 `PJZ110` / `3B158T00KSY00000`，`adb install -r -t` 保留本地数据）**：
   - 全部 7 组 10 项测试（含 `AccountSettingsPresentationTest` 2 项）-> **`OK (10 tests)`**（耗时 `26.954s`，0 失败）。
4. **真机截图发现并即时闭环的问题**：
   - 首轮检查 `settings-overview.png` / `settings-backend.png` 时，发现 `AppThemeStyler` 对 `grouped_card` 同时使用半透明底色（`alpha=238`）与 `1dp` 阴影导致 Android HWUI 阴影渗色形成约 `12dp` 内圈灰边；已由 `@theme-chrome` 切换为不透明 `palette.surface` + `0dp` elevation，复测后分组卡片清晰通透、零阴影渗色。
   - 注：`PJZ110` 复测期间开启了系统屏幕共享，ColorOS 对含密码输入框的 `AccountActivity` 自动启用防截屏黑屏提示，因此 `account-feedback.png` 由系统保护遮蔽；账号页全部断言已在 `AccountSettingsPresentationTest` 真机实跑通过，并完成布局/绘制代码全量核查。

### 4. Phase 3 新增保护的测试与协作契约

- `AccountSettingsPresentationTest`（账号页）：保持 `etAccountCredential`、`layoutAccountCredential`（`endIconMode="password_toggle"`）、`layoutAccountLoading`、`btnAccountLogin`、`layoutCredentialEditor`、`tvAccountFeedback` ID 不变；保持 `getCredentialInput()` 不做 `trim()`、`setLoading(boolean, String)`、`formatBackendError(Exception)`（安全网关保留 `"VPN"`，超时不含 `"密码"`）与 `showAccountFeedback(String)` 反射签名与语义。
- `AccountSettingsPresentationTest`（设置页）：保持 `scrollSettingsContent` 为 `NestedScrollView`；`rowManagementBackend` 内 `tvSettingValue` 必须保持 `layout_height="wrap_content"` 且不可使用单行裁切，确保长域名不超宽且不垂直裁切。
- `VisionProfileComparisonIntegrationTest`：`rowVisionModel` 底部抽屉默认项说明保留 `"当前默认：..."` 前缀，不修改 `VisionSettings` 持久化键名与常量值。

---

## 十、Phase 4 改造总结：巡礼手帐票根升级、行程路线轴与功能指南视觉重塑

在 Phase 3 共享毛玻璃顶栏与分层主题引擎基础之上，完成了其余全部三个二级页面（**巡礼日记**、**待出行计划**、**功能介绍 / 巡礼指南**）的视觉与体验收官升级，未修改 Room 数据库结构、后端 API 契约及任何测试文件。

### 1. 文件变更清单（Phase 4）

**新增文件（14 个）：**
- 巡礼日记：`bg_diary_badge_anime.xml`、`bg_diary_badge_domestic.xml`、`bg_diary_cover_pill.xml`、`bg_diary_notch_left.xml`、`bg_diary_notch_right.xml`
- 待出行计划：`item_travel_plan_card.xml`、`item_travel_stop_node.xml`、`bg_travel_badge_empty.xml`、`bg_travel_badge_paused.xml`、`bg_travel_step_circle.xml`
- 巡礼指南：`bg_guide_step_badge.xml`、`bg_guide_mode_auto.xml`、`bg_guide_mode_anime.xml`、`bg_guide_mode_domestic.xml`

**修改文件（8 个）：**
- `app/src/main/res/layout/activity_pilgrim_diary.xml`
- `app/src/main/res/layout/item_pilgrim_record.xml`
- `app/src/main/res/layout/item_pilgrim_grid.xml`
- `app/src/main/java/com/example/livecamera/PilgrimDiaryActivity.java`
- `app/src/main/res/layout/activity_travel_plan.xml`
- `app/src/main/java/com/example/livecamera/TravelPlanActivity.java`
- `app/src/main/res/layout/activity_feature_guide.xml`
- `app/src/main/java/com/example/livecamera/FeatureGuideActivity.java`

### 2. 核心视觉与交互升级

1. **巡礼日记（`PilgrimDiaryActivity`）**：
   - 接入 `view_secondary_glass_header`（动态状态胶囊 `"共 N 篇"` / `"手帐档案"`）与统一 `WindowInsets` 适配；
   - 搜索框下方新增横向快捷筛选胶囊条（`全部` / `动漫巡礼` / `国内旅行` + 按频次提取的 Top 3 作品名），无需改动 Room 表结构即可自动区分动漫巡礼与国内旅行记录；
   - 列表卡片采用 `grouped_card`（`0dp` elevation，零 HWUI 灰边）并升级为真票根构图：有图时在封面上叠加动态渐变模式角标（紫粉 `✦ 动漫巡礼` / 青绿 `✦ 国内旅行`）、磨砂日期胶囊与底部地点胶囊；无图时收起封面并展示紧凑内联头行；中部引入全宽双侧半圆缺口（暗色模式自适应）+ 票根虚线，底部提供 `查看巡礼详情` 与一键纪念卡分享按钮（`btnRecordQuickShare`）；双列相册网格（`item_pilgrim_grid.xml`）同步升级模式角标与无灰边卡片；空状态区分 `PILGRIMAGE ALBUM` / `NO MATCHES` / `LOAD NOTICE`。
2. **待出行计划（`TravelPlanActivity`）**：
   - 接入 `view_secondary_glass_header`（动态状态胶囊 `"未登录"` / `"同步中"` / `"已同步 N 个"` / `"同步受限"`）与统一 `WindowInsets`，`onResume()` 自动响应账号登录态与主题变化；
   - 清除全部内部技术词（如 `android-local`、`后台系统`），为未登录 / 无路线 / 同步受限三种状态提供图文空态卡片（`ROUTE PASS` / `EMPTY ROUTE` / `SYNC PAUSED`）及弹性主按钮（前往登录 / 返回首页 / 重新同步）；
   - 路线选择器升级为结构化 `item_travel_plan_card.xml`（选中态高亮描边 + `当前查看` 胶囊），详情卡引入 `N 景点 / N 路线 / N 酒店` 指标胶囊及纵向数字步骤时间轴（`item_travel_stop_node.xml`：`01`/`02`... 节点、首尾连线显隐、`surface_inset` 站点卡与 `含坐标`/`待前往` 状态胶囊），保留既有 `btnTravelPlanAddPlace` 写回契约。
3. **巡礼指南（`FeatureGuideActivity`）**：
   - 接入 `view_secondary_glass_header`（`"巡礼指南"` / `"实景识图、三种模式与打卡手帐全览"` / `"使用说明"`）与统一 `WindowInsets`，全部顶层卡片统一为无灰边 `grouped_card`；
   - 将四步流程重构为 `01`→`04` 纵向步骤轴（渐变圆形编号徽章 + 竖向连接线）；三种识别模式拆分为独立色系子卡（星穹靛蓝 / 樱粉紫 / 翡翠青，明暗主题动态适配文字与底色）；小贴士升级为 3 条带矢量图标与发丝分隔线的结构化条目，完整保留 `OpenStreetMap contributors` 与 `Photon / komoot` 致谢声明。

### 3. 验证与真机视觉 QA 结果

1. **密钥扫描**：`scripts\scan-secrets.ps1 -Mode WorkingTree` -> `[secret-scan] OK: no obvious secrets found in WorkingTree.`
2. **构建与单元测试**：`.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest --console=plain` -> **`BUILD SUCCESSFUL`**
3. **真机全量仪器化 UI 回归（物理真机 `PJZ110` / `3B158T00KSY00000`，`adb install -r -t` 保留本地数据）**：
   - 全部 7 组 10 项测试（`PreviewPresentationTest`、`GlassScanPresentationTest`、`ResultPresentationTest`、`AnimeCandidatePresentationTest`、`SceneReferencePresentationTest`、`DiaryPresentationTest`、`AccountSettingsPresentationTest`）-> **`OK (10 tests)`**（耗时 `28.761s`，0 失败）。
4. **真机 5 屏视觉 QA 复核**：
   - `diary-list.png` / `diary-detail.png`：共享毛玻璃顶栏、横向筛选胶囊、双侧半圆票根缺口、动/国动态模式角标、快速分享按钮与详情抽屉均清晰无裁切、零内阴影灰边；
   - `travel-plan.png`：毛玻璃顶栏 + `同步受限` 状态胶囊 + 友好无术语 `SYNC PAUSED` 空态卡片排布均衡；
   - `feature-guide-top.png` / `feature-guide-bottom.png`：头图欢迎卡、`01`–`04` 步骤时间轴、三色模式子卡及图标化小贴士（含 OSM / Photon 声明）全部对齐清晰。

### 4. 补丁升级（2026-11-30）：目的地候选确认 `BottomSheetDialog` 与可滚动选择抽屉

- **新增布局（2 个）**：`app/src/main/res/layout/dialog_location_candidate_sheet.xml`、`app/src/main/res/layout/item_location_candidate_row.xml`。
- **替换旧版直角 `AlertDialog`（`MainActivity.java`：`applyGatewayLocationResult` -> `showLocationCandidateBottomSheet`）**：
  - 使用统一二次元灵动主题 `BottomSheetDialog`（顶部拖拽手柄 + 动漫/国内模式徽章 `✦ 目的地确认` + 标题与引导副文案）；
  - 完整展示无截断的数据来源声明胶囊（`tvLocationSheetAttribution`，`maxLines="2"` 不做省略，空值自动隐藏）；
  - 候选列表放入 `NestedScrollView`，每张候选卡（`18dp` 圆角、`0dp` elevation 零灰边）展示圆形定位徽标、候选名称与完整多行地址，底部保留「都不符合，直接按名称搜索」与「暂不选择」按钮；完整保留 `dialogSearchGeneration` / `isStaleSearch`、`LocationNavigationTarget` 更新、国内旅行回刷与生命周期保护（`isFinishing() || isDestroyed()`）。
- **可滚动通用选择抽屉（`AppThemeStyler.java`）**：
  - 新增 `createSheetScrollContainer(...)` 将 `showChoiceBottomSheet` 与 `showColorThemeBottomSheet` 选项卡片包裹进 `NestedScrollView`（保持公开方法签名不变），解决 6 个以上选项（如在线识图模型列表）在小屏或大字号下可能裁切的问题，并开放 `presentBottomSheet(...)` 为 `public`。
- **补丁验证**：`scripts\scan-secrets.ps1 -Mode WorkingTree`、`.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest` 全部 **`BUILD SUCCESSFUL`**；全量静态与布局代码核查通过（本轮 `adb devices` 未检测到 `PJZ110` 连接，待下次连接真机后执行 `adb install -r -t` 同步安装）。

---

## 十一、2026-12-19 五批次体验升级总览

在严格遵守零后端 API 破坏性变更、零 Room 数据库结构改动、全量保留既有 `androidTest` 视图契约与 5 套主题（`default` / `mint` / `warm` / `dark` / `system`）对比度规范的前提下，围绕“圣地拍摄—手帐沉淀—行程出发—助手协同—全局交互收口”主链路完成了五批次系统性体验升级。

### 1. 五批次核心能力与交互升级

1. **批 1：同框对照台 2.0 与巡礼纪念卡多模板 2.0**
   - **同框对照台 2.0（`SceneCompareView`、`SceneCompareExportHelper`、`GhostOverlayCameraActivity`、`dialog_scene_compare.xml`、`activity_ghost_overlay_camera.xml`、`MainActivity`）**：
     - 实拍图层新增双指缩放（`0.85x–2.2x`）与焦点平移微调对齐，单指拉帘/叠图拖拽与双指手势互不冲突，底部工具条条件展示 `复位对齐` 胶囊；
     - 新增 `1440px` 高清对照图导出引擎（支持拉帘同框、上下双联、左右双联 3 种构图与 5 主题自适应配色），一键保存相册（`MediaStore`）或拉起系统分享（`FileProvider`）；
     - 新增 `GhostOverlayCameraActivity` 原画叠层实拍相机（`Camera2` + `TextureView`，支持 `15%–85%` 原画透明度调节、九宫格辅助线、镜像翻转与权限/无相机优雅降级），拍摄完成后直接回填对照台实时比对。
   - **巡礼纪念卡多模板 2.0（`PilgrimPostcardGenerator`、`PilgrimPostcardSheet`、`dialog_pilgrim_postcard_sheet.xml`、`PilgrimDiaryActivity`）**：
     - 新增 4 套主题自适应纪念卡模板（晴空拍立得 / 胶片票根 / 日系集章车票 / 星夜黑金），保留原有 `generatePostcardPng(Context, PilgrimRecord)` 签名向后兼容；
     - 新增 `PilgrimPostcardSheet` 交互预览抽屉（`540×720` 轻量异步实时预览、4 模板横向切换、`显示地点`/`显示解说`/`显示日期` 开关、保存相册与分享纪念卡双操作）。
2. **批 2：手帐护照统计卡、原图缩放灯箱与待出行出发模式**
   - **手帐护照与详情增强（`PilgrimPassportHelper`、`dialog_photo_lightbox.xml`、`activity_pilgrim_diary.xml`、`dialog_pilgrim_record_detail.xml`、`PilgrimDiaryActivity`）**：
     - 在 `scrollDiaryContent` 内新增可折叠「巡礼护照」统计卡（总打卡 / 已点亮作品 / 足迹地点、动漫与国内分布、按频次排序的横向作品印章胶囊，点击即刻筛选，折叠态持久化且筛选/网格模式自动收起）；
     - 详情页实拍图接入全屏深色缩放灯箱（双指 `1×–3×` 缩放、双击放大、拖拽平移与底部说明栏），并补充「地图导航」「问巡礼助手」快捷操作行。
   - **待出行出发模式（`TravelDepartureHelper`、`activity_travel_plan.xml`、`item_travel_stop_node.xml`、`TravelPlanActivity`）**：
     - 新增按路线隔离的本地站点打卡与排序持久化，时间轴顶部展示 `已打卡 X / Y 站` 进度条、`按距离顺路`（基于坐标最近邻贪心排序，无坐标站点顺延末尾）与 `重置顺序`；
     - 每个站点卡片新增 `打卡 / ✓ 已打卡` 切换胶囊、`↑`/`↓` 上下调序按钮及 `地图导航` / `现场识图` / `问助手` 三联快捷栏。
3. **批 3：巡礼助手实拍上下文与轨迹聚合、「我的 PA」驾驶舱升级**
   - **巡礼助手上下文与轨迹聚合（`AgentTraceSummaryHelper`、`view_agent_workspace.xml`、`AgentAssistantController`）**：
     - 携带实拍图进入助手时在上下文栏展示 `28dp` 圆角缩略图；
     - 将零散步骤收敛为紧凑可折叠 `Trace` 聚合轨迹卡片（运行中带呼吸圆点与实时摘要，回答完成后自动折叠、支持旋转箭头展开回看）。
   - **「我的 PA」驾驶舱与弹窗收口（`MyPaCockpitHelper`、`view_my_pa_workspace.xml`、`item_my_pa_task_card.xml`、`item_my_pa_action_card.xml`、`item_my_pa_approval_box.xml`、`MyPaWorkspaceController`）**：
     - 在线状态卡内新增 3 项 KPI 摘要条（进行中 / 待确认 / 派单中，存在待确认项时琥珀色高亮且点击平滑定位），配对在线状态圆点接入轻量呼吸脉动；
     - 任务卡与派单卡统一展示 4 阶段中文进度（`已排队` → `执行中` → `待确认` → `已完成`），并将停止任务/解绑设备两处原生 `AlertDialog` 收口为统一主题 `BottomSheetDialog`。
4. **批 4：首页取景空态氛围、「最近识别」回看条与全 APP 弹窗统一收口**
   - **首页空态升级与最近识别回看（`RecentRecognitionHelper`、`illustration_journey_auto.xml`、`illustration_journey_domestic.xml`、`strings.xml`、`activity_main.xml`、`MainActivity`）**：
     - 优化自动/国内模式空态矢量插画在 5 套主题（含夜巡深色）下的通透层次，补充随模式切换的空态引导副文案（载图后自动隐藏，严格守住 `PreviewPresentationTest` 尺寸契约）；
     - 取景卡片下方新增 `surface_inset` 风格「最近识别」快捷回看条（缩略图 + 摘要 + 相对时间 + `回看 ›`），持久化最近一次识别记录并支持安全回看。
   - **全 APP 残留 `AlertDialog` 清零（`AppThemeStyler`、`MainActivity`、`PilgrimDiaryActivity`、`SettingsActivity`）**：
     - `AppThemeStyler` 新增统一 `showConfirmBottomSheet(...)`（28dp 圆角顶栏、拖拽手柄、破坏性操作警示标签与等宽双按钮）；
     - 清零 `MainActivity`、`PilgrimDiaryActivity`、`SettingsActivity` 与 `MyPaWorkspaceController` 中全部残留 `AlertDialog` / `MaterialAlertDialogBuilder`，全应用统一为 5 主题自适应 `BottomSheetDialog`。
5. **批 5：长手帐图库性能巡检、360dp 窄屏/大字号防截断与全量实机验收**
   - 针对长手帐列表与原图/纪念卡预览链路执行图片下采样解码与内存占用优化；
   - 覆盖 `360dp` 窄屏与系统大字号场景开展按钮、胶囊与多行文案防截断巡检；
   - 执行密钥扫描、Debug 构建、JVM 单元测试全量回归与真机仪器化 UI 验收。

### 2. 文件变更清单（批 1–4 代码与测试资产）

**新增主代码与布局（11 个）：**
- `app/src/main/java/com/example/livecamera/SceneCompareExportHelper.java`
- `app/src/main/java/com/example/livecamera/GhostOverlayCameraActivity.java`
- `app/src/main/java/com/example/livecamera/PilgrimPostcardSheet.java`
- `app/src/main/java/com/example/livecamera/PilgrimPassportHelper.java`
- `app/src/main/java/com/example/livecamera/TravelDepartureHelper.java`
- `app/src/main/java/com/example/livecamera/AgentTraceSummaryHelper.java`
- `app/src/main/java/com/example/livecamera/MyPaCockpitHelper.java`
- `app/src/main/java/com/example/livecamera/RecentRecognitionHelper.java`
- `app/src/main/res/layout/activity_ghost_overlay_camera.xml`
- `app/src/main/res/layout/dialog_pilgrim_postcard_sheet.xml`
- `app/src/main/res/layout/dialog_photo_lightbox.xml`

**新增 JVM 单元测试（7 个）：**
- `app/src/test/java/com/example/livecamera/SceneCompareExportTest.java`
- `app/src/test/java/com/example/livecamera/PilgrimPostcardGeneratorTest.java`
- `app/src/test/java/com/example/livecamera/PilgrimPassportHelperTest.java`
- `app/src/test/java/com/example/livecamera/TravelDepartureHelperTest.java`
- `app/src/test/java/com/example/livecamera/AgentTraceSummaryHelperTest.java`
- `app/src/test/java/com/example/livecamera/MyPaCockpitHelperTest.java`
- `app/src/test/java/com/example/livecamera/RecentRecognitionHelperTest.java`

**主要修改文件（24 个）：**
- Java：`AppThemeStyler.java`、`MainActivity.java`、`SceneCompareView.java`、`PilgrimPostcardGenerator.java`、`PilgrimDiaryActivity.java`、`TravelPlanActivity.java`、`SettingsActivity.java`、`AgentAssistantController.java`、`MyPaWorkspaceController.java`
- 布局与配置：`AndroidManifest.xml`、`activity_main.xml`、`activity_pilgrim_diary.xml`、`activity_travel_plan.xml`、`dialog_pilgrim_record_detail.xml`、`dialog_scene_compare.xml`、`item_travel_stop_node.xml`、`view_agent_workspace.xml`、`view_my_pa_workspace.xml`、`item_my_pa_task_card.xml`、`item_my_pa_action_card.xml`、`item_my_pa_approval_box.xml`、`illustration_journey_auto.xml`、`illustration_journey_domestic.xml`、`strings.xml`

### 3. Codex 交接提示与契约保护

- **零破坏性变更**：未修改 Room 表结构（`PilgrimRecord` 等）及既有服务端接口契约；出发模式打卡/排序与最近识别回看均采用轻量本地 `SharedPreferences` 持久化。
- **既有测试契约全量保留**：`PreviewPresentationTest`（取景容器等高）、`GlassScanPresentationTest`、`ResultPresentationTest`（`cardResult` 父级链与解说折展）、`SceneReferencePresentationTest`、`DiaryPresentationTest`（`layoutDiaryRecords` 仅容纳记录行、详情与删除按钮文案）、`AccountSettingsPresentationTest`、`AgentAssistantPresentationTest` 均保持兼容。
- **弹窗规范统一**：后续新增确认或选择弹窗请统一复用 `AppThemeStyler.showConfirmBottomSheet` / `showChoiceBottomSheet` / `applyToBottomSheet` + `presentBottomSheet`，避免重新引入原生 `AlertDialog`。

---

## 十二、2026-12-19 核心大文件模块化索引

为降低后续维护与 Codex 检索成本，本轮对 4 个超长核心 Java 文件实施零功能删减、零行为变更的包级模块化拆分（均位于 `app/src/main/java/com/example/livecamera/`）。后续定位或迭代对应功能时，可直接按以下职责索引跳转，无需在单体大文件中通篇排查。

### 1. 模块化拆分与职责索引表

| 模块群（主文件行数变化） | 文件名（包内路径） | 行数 | 职责定位 |
| --- | --- | --- | --- |
| **`PilgrimV01Sheets` 模块群**<br>`5287 → 311`（`-94.1%`） | `PilgrimV01Sheets.java` | 311 | 公开 Facade 门面：保留全部 16 个 `TAG_*` 常量、所有回调/监听接口与 13 个 `public static` 入口签名并转发至各子抽屉。 |
| | `PilgrimSheetUiKit.java` | 619 | 5 主题 Material 3 抽屉公共 UI 组件、语义配色、`MAIN_HANDLER` 与草稿/Activity 生命周期工具。 |
| | `PilgrimWorkCandidateSheet.java` | 609 | 作品候选确认（已核验/未核验分组、记忆偏好）与手动纠偏抽屉。 |
| | `PilgrimLayeredGuideSheet.java` | 528 | 分层导览抽屉与按需深度解析（`explain_detail` + `SceneEvidence` 场景证据卡）。 |
| | `PilgrimRouteDraftSheet.java` | 2154 | 云端路线草稿、409 冲突对比（覆盖/采用云端）、跨作品合并与路线预览抽屉。 |
| | `PilgrimActionConfirmSheet.java` | 1240 | 正式行程 `prepare` / `confirm` 确认、站点重排 diff 对比与目标行程切换选择器。 |
| | `PilgrimInTripAlertsSheet.java` | 228 | 可选「行程中」主动风险提醒开关与实时提醒抽屉。 |
| **`MainActivity` 模块群**<br>`10952 → 10043`（`-909` 行） | `MainActivity.java` | 10043 | 首页主流程、取景/识图/国内旅行与工作区编排；保留全部 `androidTest` 反射契约及 `applyGatewayLocationResult` 主入口。 |
| | `MainCompareDialogController.java` | 599 | 全屏同框对照台弹窗、原画叠层实拍相机（`GhostOverlayCameraActivity`）启动与回填、高清导出抽屉与 Glide 加载（经 `Host` 回调解耦）。 |
| | `MainMediaBitmapHelper.java` | 421 | 临时 `FileProvider` URI 创建、私有实拍/手帐图片落盘与复制、EXIF GPS/旋转修正（`applyExifRotation`）、缩放解码与 Base64 压缩及 URI 工具。 |
| | `MainLocationSheetHelper.java` | 379 | 目的地候选确认 `BottomSheetDialog`、OSM 来源声明与候选行排版、外部地图导航 Intent/URI 工具（`openMapNavigation`），保障 `dismiss()` 前同步刷新 `currentNavigationTarget`。 |
| **`AgentAssistantController` 模块群**<br>`5528 → 3469`（`-37.2%`） | `AgentAssistantController.java` | 3469 | 巡礼助手会话主控、流式响应/状态机调度、Trace 轨迹聚合与子模块协同。 |
| | `AgentProposalCardBinder.java` | 924 | `ProposalRuntimeState`、路线草稿卡、动作提案票据卡、可折叠时间轴站点，以及 `prepare`/`confirm`/409 冲突重准备/`cancel` 状态流转。 |
| | `AgentSpotCarouselBinder.java` | 571 | 横向圣地打卡轮播卡、手帐打卡徽章、距离/集数标签、外部导航、语境追问条与欢迎页快捷/动态推荐卡。 |
| | `AgentComposerDockHelper.java` | 973 | 双行输入底座与发送/停止态、推理强度滑块浮层、上下文环用量浮层与压缩触发、携带上下文胶囊/缩略图、思考胶囊、PA 连通状态抽屉及压缩分割线样式。 |
| **`MyPaWorkspaceController` 模块群**<br>`3498 → 1974`（`-43.6%`） | `MyPaWorkspaceController.java` | 1974 | 「我的 PA」工作区生命周期、配对轮询、驾驶舱 KPI 联动与远程任务操作主控。 |
| | `MyPaDialogsHelper.java` | 938 | 设备管理抽屉、`DispatchSheetHolder` 远程派单表单抽屉、任务详情抽屉与 `showThemedConfirmBottomSheet`。 |
| | `MyPaCardBinder.java` | 955 | 任务卡、在线控制区、待确认审批盒、排队/控制动作卡绑定，以及 4 阶段进度与 WCAG 对比度/材质样式。 |

### 2. 契约保护与后续修改红线

- **零功能删减与 100% 反射契约保留**：`MainActivity` 既有全部 34 项 `androidTest` 反射字段/方法契约（含 `applyGatewayLocationResult` 与状态同步时序）100% 原位保留；后续重构禁止删除、改名或迁移被测试反射直接访问的成员。
- **Facade 公开 API 冻结**：`PilgrimV01Sheets` 保留全部 16 个 `TAG_*` 视图标签常量、所有回调/监听接口与 13 个 `public static` 方法签名，外部调用方与仪器化测试无需改动即可无缝兼容；新增或调整子抽屉逻辑请直接修改对应 `Pilgrim*Sheet.java` 或 `PilgrimSheetUiKit.java`。
- **包级协作边界**：上述 14 个新拆出文件均为同包 `com.example.livecamera` 内的包级私有（package-private）辅助类/绑定器，未修改 Room 数据表结构（`PilgrimRecord` 等）及后端通信协议。

---

## 十三、2026-12-24 手机系统级深度联动 · Stage 1（Batch S1）

本轮开启「手机端系统级联动」计划，完成并经真机（`PJZ110` / Android 15）实测验证 **Batch S1（随时唤起 & 随手识图）**，严格遵循零后台保活、零启动权限骚扰与 5 主题 WCAG AA 规范：

1. **S1-A｜系统分享面板直达识图 & 助手问路线**
   - 新增 `ShareIntentHelper.java`（配套 `ShareIntentHelperTest`），支持解析 `ACTION_SEND`（`image/*` 与 `text/plain`）及快捷启动 Intent，并将外部 `content://` 图片安全复制到应用私有捕获目录（`FileProvider`），避免 Android 14/15 临时权限失效；使用一次性标记 Extra 防重复触发而不改写原 `Intent.action`。
   - `MainActivity` 设为 `singleTop` 并在 `onCreate`/`onNewIntent` 接入分享流；首页取景框下方新增晴空毛玻璃确认条（`cardShareConfirmBanner`），支持确认识别或开启设置项「系统分享自动识图」。
   - 分享纯文本/链接直达 `AgentAssistantActivity` 并通过 `EXTRA_PREFILL_PROMPT` 预填至输入底座（不自动发送）。
2. **S1-B｜下拉控制中心快捷磁贴 + 静态/动态/固定桌面快捷方式**
   - 新增 `PilgrimQuickTileService.java` 与 `res/drawable/ic_qs_pilgrim_tile.xml`（Android 14+ 规范使用 `PendingIntent` + `startActivityAndCollapse`），一键拉起拍照识图，长按直达 `SettingsActivity`（`ACTION_QS_TILE_PREFERENCES`）。
   - 新增 `res/xml/shortcuts.xml`（拍照识图 / 巡礼手帐 / 巡礼助手）与 `PilgrimShortcutHelper.java`（配套 `PilgrimShortcutHelperTest`）；`TravelPlanActivity` 支持 `EXTRA_PLAN_ID`、实时同步动态快捷方式「继续行程」并提供「固定到桌面」按钮。
   - 修复 `MainActivity.openCamera()` 在声明 `CAMERA` 权限后的运行时权限校验与按需申请，确保从桌面快捷方式、磁贴及首页按钮均可稳定调起系统相机。
3. **S1-C｜前景截屏快速载入（零后台、零耗电）**
   - 新增 `RecentScreenshotDetector.java`（配套 `RecentScreenshotDetectorTest`），仅在 `MainActivity.onResume()` 且用户已主动授权相册读取时，在后台线程单次查询 90 秒内新截屏（兼容 Android/ColorOS `Screenshots` 与中文`截屏/截图`路径），弹出可忽略的毛玻璃胶囊条（`cardRecentScreenshotBanner`）。
   - `SettingsActivity` 新增「手机系统联动」分组，提供「系统分享自动识图」与「前景截屏快速载入」开关（开启截屏感知时按需申请相册读取权限）。
4. **验收记录**：`scan-secrets.ps1`（`WorkingTree` & `Staged`）全绿；JVM 单元测试 `34 suites / 213 tests / 0 failures`；`PJZ110` 全量 11 套仪器化测试（10 套既有离线表现 + `MobileIntegrationS1Test`）`OK (31 tests)` + 真机手测全链路通过。

---

## 十四、2026-12-24 手机系统级深度联动 · Stage 2（Batch S2）

本轮完成并经真机（`PJZ110` / Android 15）验收 **Batch S2（4×2 晴空毛玻璃桌面小组件）**，严格采用原生 `RemoteViews` 与纯事件驱动刷新（`updatePeriodMillis="0"`，零定时唤醒）：

1. **三态自动切换与毛玻璃小组件**
   - 新增 `PilgrimWidgetStateHelper.java`（配套 `PilgrimWidgetStateHelperTest` 9/9）：支持 `ACTIVE_TRIP`（未完成活跃行程：路线名、进度条、下一站）、`RECENT_FOOTPRINT`（最近打卡封面、作品与站数统计，无日记时回退至 `RecentRecognitionHelper` 快照）与 `EMPTY_GUIDE` 三态自动解析，并同步跟随 5 主题浅/深色切换。
   - 新增 `PilgrimAppWidgetProvider.java`、`res/layout/widget_pilgrim_journey.xml`、`res/xml/pilgrim_app_widget_info.xml` 及 6 组浅/深色液态毛玻璃 drawable；封面图做 `<=240px` 降采样 + 圆角裁剪防 `RemoteViews` Binder 越界；提供 `requestRefresh` 与 API 26+ `requestPinWidget`。
2. **设置页一键固定 & 事件驱动刷新钩子**
   - `SettingsActivity` / `activity_settings.xml` 在「手机系统联动」新增 `rowAddHomeWidget`（「4×2 晴空桌面小组件 · 添加到桌面」），切换主题时同步刷新桌面卡片。
   - 在 `MainActivity`（保存识图快照、保存打卡记录、切换主题）、`PilgrimDiaryActivity`（加载/删除日记并同步 `saveDiarySummarySnapshot`）与 `TravelPlanActivity`（更新出发打卡进度）接入事件驱动刷新。
3. **验收记录**：`scan-secrets.ps1`（`WorkingTree` & `Staged`）全绿；JVM 单元测试 `35 suites / 222 tests / 0 failures`；`PJZ110` 全量 12 套仪器化测试（含 `MobileIntegrationS2Test` 3/3）`OK (34 tests)` + 真机桌面手测通过。

---

## 十五、2026-12-24 手机系统级深度联动 · Stage 3（Batch S3）

本轮完成并经真机（`PJZ110` / Android 15）实测验收 **Batch S3（行中实时伴随 & 原生生态联动）**，至此 **Stage 1（手机系统级深度联动 S1–S3）** 全量收官：

1. **S3-A｜出发模式锁屏/通知栏伴随卡片**
   - 新增 `DepartureNotificationHelper.java`（配套 `DepartureNotificationHelperTest` 8/8）与 `DepartureNotificationReceiver.java`（`exported="false"`）：低打扰静音渠道 `pilgrim_departure_companion`（锁屏可见），展示路线名、`进度 X/Y`、进度条与`下一站`，支持通知栏直操 **「去导航」**、**「已打卡→下一站」**（自动写回 `TravelDepartureHelper` 并同步更新通知、快捷方式与桌面小组件）及 **「结束伴随」**；全站完成后自动切换为非常驻完成通知。
   - `TravelPlanActivity` 工具栏新增「行中通知」按钮，按需申请 `POST_NOTIFICATIONS`（启动零弹窗），并在 `onResume()` 自动同步通知栏打卡后的最新状态。
2. **S3-B｜一键写入手机系统日历（零日历权限）**
   - 新增 `TravelCalendarExportHelper.java`（配套 `TravelCalendarExportHelperTest` 6/6）：构造标准 `Intent.ACTION_INSERT`（`CalendarContract.Events.CONTENT_URI`），预填行程标题、起止日期、首站地点与有序站点清单，免权限直达系统原生新建日程页（天然接入 ColorOS 日程提醒与流体云）。
3. **S3-C｜相册原图 EXIF 拍摄坐标 & 时间自动联动（兼容 Android 15 Scoped Storage）**
   - 新增 `PhotoExifMetadataHelper.java`（配套 `PhotoExifMetadataHelperTest` 7/7）：声明 `ACCESS_MEDIA_LOCATION` 并使用 `MediaStore.setRequireOriginal` + Photo Picker / DocumentsUI / OEM 相册（文件名+大小）回溯解析未脱敏 GPS EXIF 与拍摄时间；`ShareIntentHelper.copySharedImageToPrivateCache` 同步保留原图流 EXIF 字节。
   - `MainActivity` / `activity_main.xml` 新增默认隐藏的 `cardPhotoExifBanner`：选中或分享含 GPS 坐标的实拍原图时自动弹出「照片自带拍摄坐标 · 看地图」（无 GPS 的动漫截图保持隐藏零打扰）；若距离活跃路线未打卡点 `<300m`，直接提示距离并支持 **「一键打卡」**。
4. **验收记录**：`scan-secrets.ps1`（`WorkingTree` & `Staged`）全绿；JVM 单元测试 `38 suites / 243 tests / 0 failures`；`PJZ110` 真机全量 13 套仪器化测试（含 `MobileIntegrationS3Test` 3/3）`OK (37 tests)` + Android 15 原图 EXIF 修复后回归 `OK (11 tests)` + 真机手测通过。

---

## 十六、2026-12-25 Stage 2：巡礼足迹可视化 & 1080px 路书/战绩长图 + 系统相册直存

本轮完成并经真机（`PJZ110` / Android 15）多轮实测验收 **Stage 2**，严格保护 `DiaryPresentationTest` 列表与文案契约且零 Room Schema 改动：

1. **2A｜1:1 Web Mercator 真实地图底图 + 立体路线拓扑画布**
   - 新增 `RouteMapTileLoader.java`：内置 `isInMainlandChina` 与标准 Krasovsky `wgs84ToGcj02` 纠偏，基于现有 `OkHttp` + 内存/磁盘瓦片缓存（`cacheDir/map_tiles`）异步拼接真实街道底图（中国大陆高德街道瓦片、海外 Carto Voyager/Dark + OSM 兜底；离线自动回退分层等高线底纹）。
   - 新增 `RouteTopologyHelper.java` 与 `RouteTopologyCanvasView.java`（配套 `RouteTopologyHelperTest` 8/8）：使用 `EPSG:3857` 精确 1:1 投影消除画布宽高拉伸，渲染立体投影编号定位钉、高对比毛玻璃站名胶囊、带方向箭头与分段距离胶囊的路线连线、真实比例尺与指北针；无坐标记录诚实呈现为「时间脉络」卡。
   - 双场景挂载：`PilgrimDiaryActivity`（护照下可折叠「足迹路线拓扑」卡 + 后台 EXIF GPS 自动升级）与 `TravelPlanActivity`（出发工具条「路线拓扑」展开面板）。
2. **2B｜手帐月度时间轴筛选**
   - 新增 `PilgrimTimelineHelper.java`（配套 `PilgrimTimelineHelperTest` 3/3），在 `PilgrimDiaryActivity` 筛选栏下自动聚合月份胶囊并与原有类型/搜索筛选无缝协同。
3. **2C｜1080px 战绩/路书长图 + 系统相册《巡礼相机》统一归档**
   - 新增 `MediaStoreSaveHelper.java`（配套 `MediaStoreSaveHelperTest` 4/4）：免存储权限直写 Android 系统相册 `Pictures/巡礼相机` 专集，并统一赋能 `PilgrimPostcardGenerator` 与 `SceneCompareExportHelper`。
   - 新增 `PilgrimLongImageGenerator.java`（配套 `PilgrimLongImageGeneratorTest` 5/5）与 `PilgrimLongImageSheet.java` / `dialog_pilgrim_long_image_sheet.xml`：支持从手帐与待出行路线一键渲染含真实地图底图、KPI、拍立得时间轴/编号站点清单的 `1080px` 竖版长图，支持滚动预览、直存系统相册与 `FileProvider` 分享。
4. **验收记录**：`scan-secrets.ps1`（`WorkingTree` & `Staged`）全绿；JVM 单元测试 `42 suites / 263 tests / 0 failures`；`PJZ110` 真机全量 14 套仪器化测试（含 `Stage2FootprintVisualizationTest` 3/3 真机弹出长图预览抽屉测试与 `DiaryPresentationTest`）`OK (40 tests)` + 真机手测通过。

---

## 十七、2026-12-25 Stage 3：识图工作流 2.0 & 全场景传感器叠影相机

本轮完成并经真机（`PJZ110` / Android 15）实测验收 **Stage 3**，打通识图前裁剪、多图连识及手机传感器辅助拍同款全链路：

1. **3A｜识图前「自动去黑边 + 四边自由裁剪」**
   - 新增 `DeletterboxCropHelper.java`（配套 `DeletterboxCropHelperTest` 9/9）：纯算法检测上下/左右视频黑边（带暗图防误裁保护，有效区恒 `>=35%`）并支持 EXIF 方向保留的高清私有裁剪输出。
   - 新增 `CropFrameOverlayView.java` 与 `ImageCropBottomSheet.java` / `dialog_image_crop_sheet.xml`：支持「一键去黑边」「还原全图」与四边/四角自由拖拽；首页取景框右上角在载入图片后自动浮现 `btnCropPreviewImage`（「裁剪去黑边」）。
2. **3B｜多图排队连识 + 系统多图分享（`ACTION_SEND_MULTIPLE`）**
   - 新增 `BatchIdentifyQueueHelper.java`（配套 `BatchIdentifyQueueHelperTest` 3/3）：支持最多 6 张队列状态流转与每张识别结果缓存。
   - `AndroidManifest.xml` 与 `ShareIntentHelper.java` 新增 `ACTION_SEND_MULTIPLE`（`image/*`）解析（`Kind.SHARED_IMAGE_BATCH`）；`MainActivity` / `activity_main.xml` 接入相册多选（`GetMultipleContents`）、横向队列条 `cardBatchQueueStrip` 与稳态串行自动推进（450ms 间隔），保留全部反射契约。
3. **3C｜幽灵叠影相机 2.0（传感器水平仪 / 罗盘 / 音量键快门）& 高频 1 键入口**
   - 新增 `GhostCameraSensorHelper.java`（配套 `GhostCameraSensorHelperTest` 6/6）与 `GhostHorizonLevelView.java`：仅在前台注册 `SensorManager`，提供 `±1.5°` 端平变绿与微刻度触觉反馈的电子水平仪、8 方位中文实时罗盘及音量 + / - 物理快门键，支持无原画实景水平仪拍摄与 `EXTRA_OPEN_IN_HOME_ON_CAPTURE` 拍完归档《巡礼相机》并带图回首页。
   - 入口全场景打通：首页「开始识别」下方双胶囊 `layoutHomeQuickTools`（`水平仪拍摄` | `多图连识`）、结果页原片参考卡左下角 `btnResultGhostCamera`（`◎ 叠影拍同款`）、左侧抽屉 `nav_ghost_camera`（`水平仪 / 叠影相机`）、巡礼助手点位轮播卡（`AgentSpotCarouselBinder`）与待出行路线站点卡（`TravelPlanActivity`）。
4. **验收记录**：`scan-secrets.ps1`（`WorkingTree` & `Staged`）全绿；JVM 单元测试 `45 suites / 281 tests / 0 failures`；`PJZ110` 真机全量 15 套仪器化测试（含 `Stage3WorkflowAndCameraTest` 3/3）`OK (43 tests)` + 首页 3 入口优化回归 `OK (9 tests)` + 真机手测通过。

---

## 十八、Stage S4（手机进阶生态收尾）+ Stage 4（轻反馈与数据安全）落地记录（2026-12-26）

1. **4A｜全系统划词菜单 + `geo:` 坐标协议 + 助手剪贴板线索胶囊**
   - 新增 `ExternalClueIntentHelper.java`（配套 `ExternalClueIntentHelperTest` 5/5）：纯 JVM 解析 `ACTION_PROCESS_TEXT`、`ACTION_VIEW`（`geo:` 坐标/中文地名）及剪贴板线索（Anitabi、高德/Google/百度/Apple 地图、小红书、B 站、`geo:`、经纬度与纯文本地名），使用 `java.net.URLDecoder` 且通过 `EXTRA_EXTERNAL_CLUE_HANDLED` 防重复触发（不修改 `Intent.action`）。
   - `AndroidManifest.xml` 为 `AgentAssistantActivity` 注册 `ACTION_PROCESS_TEXT`（`问巡礼助手`）与 `geo:`（`巡礼助手 · 查周边圣地`）；`AgentComposerDockHelper.java` / `view_agent_workspace.xml` 新增输入框右侧「剪贴板」胶囊（仅点击时读取 `ClipboardManager`，满足 Android 12+ 隐私规范），并在剪贴板/外部线索载入时触发输入框轻弹脉冲、确认触感及键盘上方液态玻璃「立即发送」胶囊。
2. **4B｜2×2「圣地拍立得相框」桌面小组件**
   - 新增 `PilgrimPolaroidWidgetHelper.java`（配套 `PilgrimPolaroidWidgetHelperTest` 5/5）、`PilgrimPolaroidWidgetProvider.java`、`widget_pilgrim_polaroid.xml`、`pilgrim_polaroid_widget_info.xml` 及浅/深色拍立得相框背景资源（纯 RemoteViews 安全、`updatePeriodMillis="0"`、`<=280px` 圆角裁切）。
   - 支持点击相片直达巡礼手帐、点击右上角 `↻` 轮播最近 20 张巡礼打卡照；`PilgrimAppWidgetProvider.requestRefresh` 自动联刷拍立得小组件；`SettingsActivity` 新增「2×2 圣地拍立得相框」一键固定入口（`rowAddPolaroidWidget`）。
3. **4C｜出发模式「现场近点雷达胶囊」**
   - 新增 `TravelOnsiteRadarHelper.java`（配套 `TravelOnsiteRadarHelperTest` 6/6，抵达阈值 `150m`），接入 `TravelPlanActivity` 工具条「近点雷达」开关与可折叠雷达胶囊（纯前景按需 `NativeLocationHelper`，切后台 `onPause` 自动停表，零后台定位权限）。
   - 实时在各站点显示 `距你 XXm` 徽标；当距离未打卡站点 `≤150m` 时高亮弹出薄荷抵达卡片，支持一键「◎ 拍同款」或「✓ 立即打卡」并自动推进至下一站。
4. **4D & 4F｜统一液态玻璃撤销/反馈胶囊、分级触感与平滑过渡**
   - 新增 `AppFeedbackBarHelper.java`（配套 `AppFeedbackBarHelperTest` 5/5）与 `view_app_feedback_bar.xml`：适配 5 套主题与底部导航/输入法 Inset，保证撤销与延迟提交互斥幂等；接入 `PilgrimDiaryActivity`（删除日记 4.5s 延迟落库可撤销，离页/销毁自动安全提交，完全保留 `DiaryPresentationTest` 契约）、`TravelPlanActivity`（打卡可撤销）、`MainActivity` + `BatchIdentifyQueueHelper.restoreSnapshot`（多图连识队列清空可撤销）。
   - `UiMotionHelper.java` 新增 `rejectHaptic` / `heavyImpact` 分级触感与 4 组 220ms 轻滑入/出页面过渡动画（兼容 Android 14+ `overrideActivityTransition` 与系统动效关闭状态）。
5. **4E｜零存储权限手帐完整 ZIP / JSON 备份与恢复**
   - 新增 `PilgrimBackupRestoreHelper.java`（配套 `PilgrimBackupRestoreHelperTest` 5/5）与 `PilgrimBackupSheet.java`：全程基于 SAF（`CreateDocument` / `OpenDocument`），零存储权限、零 Room 表结构改动；导出 `manifest.json` + 本地实拍图 `.zip`，恢复时自动兼容 `.zip` 与旧版 `.json`，具备防 Zip Slip 路径穿越校验、条目与体积上限保护及按 `(timestamp, animeName, locationName)` 自动去重；同时接入 `PilgrimDiaryActivity` 导出弹窗与 `SettingsActivity`（`rowDiaryBackupRestore`）。
6. **验收记录**：`scan-secrets.ps1`（`WorkingTree` & `Staged`）0 命中；JVM 单元测试 **50 suites / 307 tests / 0 failures**；`PJZ110` 真机全量 **17 套离线仪器测试（含 `MobileIntegrationS4Test` 4/4 与 `Stage4FeedbackAndBackupTest` 3/3）50/50 通过**；强化 4A 剪贴板/外部线索液态玻璃反馈后复测 `18/18 OK` 且用户真机手测确认满意。

---

## 十九、Stage 5A：巡礼拉帘短视频成片、机位同步率与电影帧色卡（2026-12-31）

1. **纯本地机位同步率 & 5 色电影帧色卡引擎（`SceneCompositionAnalyzer.java`）**
   - 配套 `SceneCompositionAnalyzerTest`（6/6）：基于 `64×64` Sobel 边缘幅值相关度 + `8×8` 梯度方向直方图余弦相似度 + 归一化明度块结构相关度计算「机位同步率 XX% · S级复刻 / A级同款 / B级留念 / 自由构图」，不因二次元手绘与实拍色温光照差异误判，并通过 5 向平移探测给出构图微调提示；同时提供 12-bit 量化 5 色电影帧色卡提取（由深到浅排序 + `#HEX` 输出）。
2. **原生 `MediaCodec` + `MediaMuxer` 拉帘穿梭短视频导出（`SceneCurtainVideoExporter.java`、`MediaStoreSaveHelper.java`）**
   - 配套 `SceneCurtainVideoExporterTest`（4/4）：零 FFmpeg 依赖，直接将动漫原片与用户微调对齐后的实拍合成为 `1080×1080 / 30fps / 4 秒` H.264 MP4（支持 720p 自动容错降级），完整呈现「原片定格 → 玻璃拉帘穿梭 → 实拍定格 + `巡礼済` 朱印落印 → 回拉 50/50 双景同框」动画与 5 色电影色卡；扩展 `MediaStoreSaveHelper.saveMp4FileToSystemMovies` 零权限直存 `Movies/巡礼相机` 或拉起系统 MP4 分享。
3. **4 处同框对照直达入口与明信片 2.0 独立 Pantone 电影色条**
   - `MainCompareDialogController.java` 新增实时防抖同步率重算、升级版「导出巡礼对照成片」面板（含静态 1440px 图 + 拉帘 MP4 实时进度条）、独立静态入口 `openStandaloneSceneCompare` 与双图工坊 `showCustomComparePickerSheet`，全链路接入首页快捷栏（`btnHomeCompareStudio`）、抽屉菜单（`nav_compare_studio`）、结果参考卡（`cardReferenceFrame`）与手帐详情（`btnDetailCompareStudio`）。
   - `SceneCompareExportHelper.java` 在 1440px 静态纪念图叠加同步率胶囊与 5 色色卡；`PilgrimPostcardGenerator.java` + `PilgrimPostcardSheet.java` 在 4 套模板照片正下方提供零遮挡 5 列等宽 Pantone 风格电影色条及 `#HEX` 色号（支持 `chipPostcardShowPalette` 实时开关）。
4. **验收记录**：`scan-secrets.ps1`（`WorkingTree` & `Staged`）0 命中；JVM 单元测试 **52 suites / 317 tests / 0 failures**；`PJZ110` 全量 19 套件 54/54 通过、升级多入口与独立色条后专项回归 **10/10 通过**并经用户实机确认；测后已清理临时 APK 与过程截屏文件。

---

## 二十、Stage 5B：圣地指向罗盘 HUD、黄金时刻追光仪与叠影相机 3.0（2026-12-31）

1. **纯离线 NOAA 天文追光与大圆方位核心（`PilgrimSolarHelper.java`、`PilgrimBearingDialView.java`）**
   - 配套 `PilgrimSolarHelperTest`（9/9）：双步 NOAA 太阳赤纬与大气折射离线计算，自动识别日本 JST / 国内 CST / 全球时区，输出日出、晨昏黄金时刻、日落、蓝调时刻及当前太阳方位/仰角、顺光/侧光/逆光建议与有符号最小转向角（`±12°` 磁吸正对判定）。
   - `PilgrimBearingDialView.java` 提供零 `onDraw` 分配的毛玻璃圆形指向罗盘表盘、正对翠绿高亮与外环实时太阳光点。
2. **叠影相机 3.0 实体拍照控制与追光/指向 HUD（`GhostOverlayCameraActivity.java`、`activity_ghost_overlay_camera.xml`）**
   - 配套 `GhostCamera3ControlsTest`（4/4）：新增 `EXTRA_TARGET_LATITUDE`/`EXTRA_TARGET_LONGITUDE`、顶栏 `viewGhostBearingDial` 指向表盘 + `tvGhostSolarBadge` 黄金时刻/顺逆光胶囊（仅在已获前台定位权限时按需取点，绝不在相机内弹窗骚扰，`±12°` 正对触发 2.5s 冷却确认触觉）。
   - 在轻量 Camera2 架构内补齐双指平滑缩放 + 快捷变焦胶囊（`1.0x/2.0x/3.0x`，预览与成片一致）、点按屏幕对焦框 + 自动收起 EV 曝光补偿滑条、以及 `定时关 / 3s / 5s` 居中大字倒计时快门。
3. **待出行计划 · 近点指向罗盘与离线追光时刻表（`TravelPlanActivity.java`、`activity_travel_plan.xml`）**
   - 在 `cardTravelOnsiteRadar` 内联动前台姿态传感器（`onPause`/`onDestroy` 自动停表）实时显示指向罗盘表盘与转向距离提示；新增离线 `cardTravelSolarLightStrip` 摘要条及 5 主题「追光时刻表」BottomSheet，并向所有叠影相机入口自动透传目标站点经纬度。
4. **验收记录**：零权限变更、零 Room 表结构改动、`scan-secrets.ps1`（`WorkingTree` & `Staged`）0 命中；JVM 单元测试 **54 suites / 330 tests / 0 failures**；`PJZ110` 全量 **20 套离线仪器测试（含 `Stage5BBearingAndSolarTest` 3/3）58/58 通过**并经用户真机确认；测后已自动清理临时 APK。

---

## 二十一、Stage 5C：离线巡礼急救包、全屏问路大字卡与 GPX/KML 路线互通（2026-12-31）

1. **GPX 1.1 / KML 2.2 双向编解码与离线巡礼急救包（`PilgrimGpxKmlHelper.java`、`TravelOfflinePackHelper.java`）**
   - 配套 `PilgrimGpxKmlHelperTest`（6/6）：纯 Java GPX 1.1 / KML 2.2 导出与解析，内置 XXE / 外部实体防护与 4 MB / 200 点位安全上限，支持与高德、Google My Maps、奥维、两步路等工具双向互通。
   - 配套 `TravelOfflinePackHelperTest`（5/5）：按行程原子落盘 `files/offline_packs/plan_<id>.json`，一键并发预热浅/深色 `RouteMapTileLoader` 磁盘底图瓦片与站点缩略图，无网/飞行模式自动回退载入。
2. **全屏通用问路大字卡与零权限智能降级播报（`PilgrimTaxiCardHelper.java`）**
   - 配套 `PilgrimTaxiCardHelperTest`（6/6）：高亮高对比全屏卡片（自动提亮至 `0.92f` 并在关闭时恢复），自动区分日本/国内地点并采用通用礼貌问路短语（`すみません、ここへ行きたいです` / `您好，请问这里怎么走？谢谢！`），不限定特定人群；内置零权限 `TextToSpeech` 语音播报，在 ColorOS 缺失日语语音包时自动平滑降级为中文语音播报 `fallbackChineseTtsText`。
3. **全场景接入与验收记录**
   - `TravelPlanActivity` 新增工具栏「离线急救包」「GPX / KML」（含导入轨迹 `RouteTopologyCanvasView` 实时拓扑预览）及站点/雷达「问路卡」入口；`PilgrimDiaryActivity` 新增详情「问路卡」与足迹 GPX 导出；`MainLocationSheetHelper` 新增「出示问路大字卡」。零 `MainActivity.java` 改动、零 Room 表改动、零新增权限。
   - **验收记录**：`scan-secrets.ps1`（`WorkingTree` & `Staged`）0 命中；JVM 单元测试 **57 suites / 347 tests / 0 failures**；`PJZ110` 全量 **21 套件（62/62）及通用文案/降级播报专项复测 9/9 通过**并经用户实机确认；测后已自动删除临时 APK。

---

## 二十二、Stage 5D：随身语音导览、单手语音提问与多样化朱印成就馆（2026-12-31）

1. **零权限随身语音导览与 Android 15 TTS 包可见性修复（`AndroidManifest.xml`、`PilgrimAudioGuideHelper.java`、`PilgrimTaxiCardHelper.java`）**
   - **关键真机排障结论**：在 `PJZ110`（Android 15 / ColorOS，`targetSdk 36`）实测发现，即使用户已安装并启用 Google 语音识别与合成（`com.google.android.tts`），若 `AndroidManifest.xml` 缺少 `<queries>` 包可见性声明，`TextToSpeech` 仍会被 `AppsFilter` 屏蔽而返回 `ERROR`（「语音引擎不可用」）。已在 `AndroidManifest.xml` 补齐最小 `<queries>`（`android.intent.action.TTS_SERVICE`、`android.speech.RecognitionService`、`android.speech.action.RECOGNIZE_SPEECH`），零新增权限、零组件变更。
   - `PilgrimAudioGuideHelper.java`（配套 `PilgrimAudioGuideHelperTest` 11/11）：提供 Markdown/代码块/URL 语音清洗器（`sanitizeForSpeech`，上限 1200 字）、`1.0x → 1.25x → 1.5x` 变速循环、3 级系统 TTS 设置页跳转（`openSystemTtsSettings`）、`discoverTtsEnginePackages` + `selectFallbackEnginePackage`（默认失败时优先显式绑定 `com.google.android.tts` 重试一次）以及 `USAGE_ASSISTANT` + `CONTENT_TYPE_SPEECH` 音频属性配置；`PilgrimTaxiCardHelper.java` 同步接入同一回退机制。
2. **零权限单手语音提问与全场景接入（`PilgrimVoiceInputHelper.java`、Agent / Diary / Settings）**
   - `PilgrimVoiceInputHelper.java`（配套 `PilgrimVoiceInputHelperTest` 7/7）：封装 `RecognizerIntent.ACTION_RECOGNIZE_SPEECH`（`zh-CN`），支持可用性探测、最佳转写提取与草稿拼接。
   - **Agent 工作台**（`AgentAssistantActivity`、`AgentAssistantController`、`AgentComposerDockHelper`、`view_agent_workspace.xml`）：新增毛玻璃「语音」入口 `btnAgentVoiceInput`，转写结果回填输入框并弹出毛玻璃「立即发送」操作条；每条助手回复底部新增「🎧 朗读 / ⏹ 停止」与倍速切换胶囊，并在 `onPause`/`destroy` 自动停止释放。
   - **巡礼手帐与设置**（`PilgrimDiaryActivity`、`dialog_pilgrim_record_detail.xml`、`SettingsActivity`、`activity_settings.xml`）：护照头新增 `btnDiaryAchievementGallery`（`✦ 朱印馆 X/12`），详情页解说上方新增 `btnDetailAudioGuide` + `tvDetailAudioSpeed`；设置页外观区新增 `rowSystemTtsSettings`（「系统语音与日语语音包」）一键跳转系统 TTS 设置。零 `MainActivity.java` 改动、零 Room 表结构改动。
3. **12 枚多廓形朱印成就馆与 4 套实时预览分享成就卡（`PilgrimAchievementHelper.java`、`PilgrimStampBadgeView.java`、`PilgrimAchievementSheet.java`）**
   - 配套 `PilgrimAchievementHelperTest`（9/9）：完全基于 `List<PilgrimRecord>` 实时计算 12 枚成就与 4 级巡礼官段位（`见习巡礼官` / `圣地探索家` / `高阶巡礼师` / `殿堂级制霸者`）。
   - **5 种日式实体印章廓形（零 `onDraw` 分配）**：`CIRCULAR_SHRINE`（神社圆印 `-8°`）、`SQUARE_HANKO`（古风方印 `-4°`）、`OCTAGON_STATION`（铁道站章 `+5°`）、`PETAL_SAKURA`（花瓣御印 `-6°`）、`DIAMOND_CREST`（星纹徽印 `+4°`），未解锁态同样保留各自虚线剪影与锁徽。
   - **4 套可实时切换预览的 900×1200 成就卡模板**：`WASHI_GOSHUIN`（和纸御朱印）、`JR_TICKET`（铁道车票，含检票半圆缺口/斜纹底网/编号虚线撕口）、`MIDNIGHT_GOLD`（黑金星夜，深空星芒+香槟金箔描边）、`SAKURA_GLASS`（晴空手帐，樱霞渐变+液态玻璃内卡）；卡片中央均按该成就真实印章廓形落印。点开已解锁朱印弹窗即可实时预览并切换 4 种风格后一键分享。
4. **验收记录与后续演进建议（Codex 交接备忘）**
   - **验收记录**：`scan-secrets.ps1`（`WorkingTree` & `Staged`）0 命中；JVM 单元测试 **60 suites / 374 tests / 0 failures / 0 skipped**；`PJZ110` 真机全量 **22 套离线仪器测试（含 `Stage5DAudioVoiceAndStampsTest` 6/6，覆盖真机 Android 15 实时 TTS 初始化与 4 风格卡片渲染）一次 68/68 全通过**并经用户亲测确认；临时 APK 已在安装验证后删除。
   - **Stage 5 关键坑点备忘**：① Android 11+ (`targetSdk >= 30`) 使用 `TextToSpeech` 或 `RecognizerIntent` 必须保留 `<queries>`；② `MaterialButton` 仅支持 `setInsetTop`/`setInsetBottom`，无 `setInsetLeft`/`setInsetRight`；③ `SceneReference` 9 参构造为 `private`，测试需用反射；④ ColorOS 悬浮窗可能拦截坐标点击，对话框 Espresso 测试需做好遮挡安全处理且避免长批次灭屏波动；⑤ `D:\codex\livecamera-lbs\tmp_tools\my-pa-android-20261207\` 含历史遗留测试 APK（约 70 MB），未改动待按需清理。
   - **下一阶段方向（用户提出）**：后续可考虑引入外部云端/本地 TTS 模型与音色克隆能力，使随身语音导览的朗读声线更贴近对应动漫作品与角色风格（建议复用 `PilgrimAudioGuideHelper.AudioGuidePlayer` 作为统一播报门面平滑扩展）。

---

## 二十三、Stage 6A：多渠道模型与巡礼证据卡视觉统一 + 手帐网格微徽章与足迹回顾（2026-12-31）

1. **多渠道模型选择器 5 主题视觉抛光（`AgentModelPickerSheet.java`）**
   - 完整保留 Codex `8069321` 的分渠道路由、按配置 ID 切换与同名模型保留逻辑；升级渠道行、自定义模型行与渠道内 `/models` 选择弹窗，新增翠绿 `#1EC497` 活跃状态点 / 闲置描边环、协议/渠道语义胶囊（`巡礼云端` / `OpenAI Chat` / `Responses` / `Anthropic`）、脱敏域名标签、头部模型计数胶囊、`★ 当前默认` 高亮徽章与弹簧按压反馈，5 套主题 WCAG AA 可读对比度达标。
2. **4 级巡礼证据标签与毛玻璃来源面板（`PilgrimEvidenceCardHelper.java`、`ResearchLinks.java`、`MainActivity.java`）**
   - 配套 `PilgrimEvidenceCardHelperTest`（8/8）：将 Codex 的 `landmarkRelation` + `researchStatus` 分级映射为 4 类视觉语义（`剧集分镜证据` 翠绿、`官方演出 / 联名` 靛蓝、`多源地标资料` 天青、`线索待核实` 暖琥珀），并在 `MainActivity.addAnimeCandidateCard` 渲染分级徽章与毛玻璃来源胶囊（保持 `layoutAnimeCandidateList` 子节点计数与 `ResearchPresentationTest` / `MainActivity` 反射契约完全不变）。
   - `ResearchLinks.open()` 在多来源场景下升级为 5 主题毛玻璃 BottomSheet（`✦ 公开资料与巡礼证据来源`），带编号来源卡片、简洁链接预览与「打开网页 ↗」按钮，同时保持 `publisher`/`sources`/`caption`/`appendLink`/`enable` 接口零破坏。
3. **手帐网格微徽章与作品/月度足迹回顾（`PilgrimDiaryRecapHelper.java`、`item_pilgrim_grid.xml`、`PilgrimDiaryActivity.java`）**
   - 配套 `PilgrimDiaryRecapHelperTest`（6/6）：零 Room 表改动，基于 `List<PilgrimRecord>` 实时计算实拍率/原画同框率/动漫与国内分布、Top 5 常去作品榜与近 6 个活跃月度热力条；在 `PilgrimDiaryActivity` 护照头新增紧凑毛玻璃按钮 `btnDiaryRecap`（`✦ 回顾`，360dp 窄屏安全），点开展示 5 主题「巡礼足迹 · 作品与月度回顾」BottomSheet；网格卡片 `item_pilgrim_grid.xml` 新增右下角微徽章 `tvGridMetaBadge`（`◎ 同框` / `📍 坐标` / `✦ 实拍`）与日期标签 `tvGridDate`。全程零触碰 TTS / 音频文件。
4. **验收记录（遵循 P0 多 Agent 协作规范）**：
   - P0 认领任务 `bf98a93fd1ff4f42ba0dbdfcf4330d99`；`scripts/scan-secrets.ps1`（`WorkingTree` & `Staged`）0 命中；`git diff --check` 干净；JVM 单元测试与双 APK 编译（`:app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest`）全通过：**77 suites / 462 tests / 0 failures / 0 errors / 0 skipped**（含 `AgentModelSettingsTest` 7/7、`ResearchToolTest` 3/3、`ResearchEvidenceTest` 2/2、`PilgrimEvidenceCardHelperTest` 8/8、`PilgrimDiaryRecapHelperTest` 6/6）；新增 `Stage6AVisualPolishAndRecapTest.java` 编译通过；临时 APK 已删除；严格遵守 P0 规范未直接 `adb install` 覆盖 `PJZ110`（待集成 `develop` 后经授权统一装机）。

---

## 二十四、Stage 6B：本地相册 EXIF 足迹扫描、4×2 黄金追光桌面小组件与 Codex 第 1–4 轮界面抛光（2027-01-02）

1. **本地相册零上传 GPS EXIF 足迹扫描与地图聚类（`AlbumExifFootprintHelper.java`、`AlbumExifScannerSheet.java`、`MainActivity.java`、`PilgrimDiaryActivity.java`、`drawer_main.xml`）**
   - 配套 `AlbumExifFootprintHelperTest`（6/6）：完全复用 `PhotoExifMetadataHelper` 在本机前景扫描最近最多 120 张 MediaStore 照片或用户手动挑选照片，零新增权限、零网络上传原图；按 5km 空间半径自动聚类并内置日本热门圣地（台场/秋叶原/新宿/涩谷/下北泽/上野/吉祥寺/镰仓江之岛/沼津/宇治/京都/大阪/飞驒高山等）与国内热门城市离线地理词典，兜底显示经纬度区间。
   - `AlbumExifScannerSheet.java`：5 主题液态玻璃 BottomSheet，头部带翠绿「✦ 本地零上传」标识与「手选扫描」入口；中部挂载 `RouteTopologyCanvasView` 实时在真实底图上标出全部足迹聚类节点并支持点选联动卡片；每张聚类卡提供 Glide 本地圆角缩略图带，操作区严格遵循单主 CTA 规范（「批量识图（最多 6 张）」直通 `BatchIdentifyQueueHelper`，次按钮「导入手帐」去重拷贝至 `files/livecamera_diary/diary_exif_*` 并写入 Room 同步刷新桌面小组件）。已挂载到首页抽屉 `nav_exif_scanner` 及巡礼手帐导出/工具面板。
2. **4×2 黄金追光与下一站日照桌面小组件（`PilgrimSolarWidgetHelper.java`、`PilgrimSolarWidgetProvider.java`、`widget_pilgrim_solar.xml`、`pilgrim_solar_widget_info.xml`、`bg_widget_solar_*.xml`、`ShareIntentHelper.java`、`PilgrimAppWidgetProvider.java`、`TravelPlanActivity.java`、`SettingsActivity.java`、`AndroidManifest.xml`）**
   - 配套 `PilgrimSolarWidgetHelperTest`（4/4）：按优先级离线解析目标坐标（当前行程下一未打卡站点 → 行程首个带坐标站点 → 手帐最新坐标 → 东京台场预览示例），复用 `PilgrimSolarHelper` 离线 NOAA 太阳历法计算黄金时刻、日出日落、蓝调时刻与 0–100 日照弧线进度，零后台 GPS 轮询。
   - 严格采用 RemoteViews 安全布局，支持亮/暗双玻璃底板、黄金/蓝调时段高亮胶囊、手动一键「↻ 刷新」（`ACTION_REFRESH_SOLAR`）、「追光叠影拍」（经 `ShareIntentHelper.TARGET_SOLAR_CAMERA` 携带目标坐标直启叠影相机）与「行程日照」快捷跳转；挂载于 `PilgrimAppWidgetProvider.requestRefresh` 事件联动刷新链，并在应用设置「手机系统联动」组新增 `rowAddSolarWidget`（「4×2 黄金追光小组件」）。
3. **Codex 第 1–4 轮新功能界面 5 主题统一抛光（`PilgrimThemedDialogHelper.java`、`TravelFieldActions.java`、`AgentAssistantController.java`、`AgentModelPickerSheet.java`）**
   - 新建共享工具 `PilgrimThemedDialogHelper.java`：使用与 `AppThemeStyler.resolvePalette` 匹配的 `ContextThemeWrapper` 解决暗色/自定义主题与系统深浅色不一致时的弹窗闪白问题，统一输出 `24dp` 圆角面板、`1dp` 柔靛描边、`16dp` `surfaceElevated` 行程摘要卡、`14dp` 圆角描边输入框与弹簧软胶囊按钮。
   - 全面升级 `TravelFieldActions.java`（含 Codex 第 4 轮「公交与步行比较」`transportTimes` 表单、第 3 轮分日住宿 `setup`/`divide` 表单与「按当前时间重新推荐」按钮、步行时间/预报/街景/地点选择弹窗）、`AgentAssistantController.java`（将第 1 轮失败重试卡内未样式化的「选备用模型 · 仅本次」收编为描边次按钮以保持「重试本轮」唯一主 CTA，并美化 `chooseBackup`/`confirmBackup` 授权弹窗）与 `AgentModelPickerSheet.java`（美化第 1 轮 `testGeneration` 渠道连通性测试弹窗）。100% 保持全部标题、提示文案、输入 hint、列表项、按钮字样与 `TravelPlanActionsDeviceTest` / `AgentModelSettingsTest` 断言契约不变；全程零触碰 TTS / 音频路径。
4. **验收记录（遵循 P0 多 Agent 协作规范）**：
   - 基于统一基线 `9be29c9`，P0 认领任务 `685bad8ba0354a3580499c5e68cfd6d7`；`scripts/scan-secrets.ps1`（`WorkingTree` & `Staged`）0 命中；`git diff --check` 干净；全量 JVM 单测与双 APK 编译（`:app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest`）通过：**83 suites / 518 tests / 0 failures / 0 errors / 0 skipped**（含 `AlbumExifFootprintHelperTest` 6/6、`PilgrimSolarWidgetHelperTest` 4/4 及 Codex `AgentModelSettingsTest` 8/8、`ModelPolicyTest` 6/6、`TransportOptionsTest` 11/11、`TripDiscoveryTest` 13/13、`TripRevisionTest` 15/15）；新增 `Stage6BExifSolarAndCodexUiTest.java` 编译通过；临时 APK 已删除；未推送远端、未绕过 `develop` 直接装机。

---

## 二十五、Stage 6C：电子巡礼护照翻页本、原生多页 PDF 手帐导出与对照台 2.0（2027-01-02）

1. **电子巡礼护照翻页本与零权限原生 `PdfDocument` 导出（`PilgrimPassportPdfExporter.java`、`PilgrimPassportBookSheet.java`、`PilgrimDiaryActivity.java`）**
   - `PilgrimPassportPdfExporter.java`（配套 `PilgrimPassportPdfExporterTest` 3/3）：纯 Java 分页规划器（安全上限 40 条记录、每页 2 条实拍纪念卡 + 第 1 页烫金封面与朱印签证页）与零三方依赖原生 `android.graphics.pdf.PdfDocument` A4（595×842pt）排版引擎；经系统 SAF `CreateDocument("application/pdf")` 零权限保存，逐条解码并即刻回收 Bitmap 防止大图 OOM。
   - `PilgrimPassportBookSheet.java`：零额外依赖的 5 主题交互翻页护照本，支持左右手势滑动与「‹ 上页 / 下页 ›」触觉按钮触发 120Hz 3D `rotationY` 翻页动效，内置「封面 / 朱印页 / 足迹页」快捷跳转胶囊、实时 `PilgrimStampBadgeView` 12 枚朱印签证页及底部唯一主 CTA「导出 PDF 护照本」。已挂载至 `PilgrimDiaryActivity` 导出工具面板，零 Room 表改动、零影响 `DiaryPresentationTest`。
2. **同框对照台 2.0：时空斜切（Diagonal Split）与 35mm 胶片三格（`SceneCompareView.java`、`SceneCompareExportHelper.java`、`dialog_scene_compare.xml`、`MainCompareDialogController.java`）**
   - `SceneCompareView.java`：新增 `MODE_DIAGONAL`（`-22°` 电影感斜切拉帘，使用预分配 `diagonalClipPath` 做到 `onDraw` 零分配，支持旋转青蓝光束、倾斜玻璃拖柄、三态平滑渐变与 1440px `renderCompositeToRect` 导出一致渲染）。
   - `SceneCompareExportHelper.java`（配套 `SceneCompareStudio2Test` 2/2）：新增 `LAYOUT_DIAGONAL`（「时空斜切」）与 `LAYOUT_FILMSTRIP`（「35mm 胶片」，含两侧 35mm 胶片齿孔、`01A 动画原片 / 02A 时空斜切 / 03A 实拍巡礼` 三格联排、同步率与 5 色电影色卡底栏）。
   - `dialog_scene_compare.xml` 与 `MainCompareDialogController.java`：新增 `btnCompareDiagonal`（「时空斜切」）三模式切换，并将导出面板升级为 2 行 5 版式选择（且当实时视图处于斜切模式时默认选中「时空斜切」导出）。全程零触碰 TTS / 音频文件。
3. **验收记录（遵循 P0 多 Agent 协作规范）**：
   - P0 认领任务 `77d5fcc195a1487f8639e8ae74db8f30`；`scripts/scan-secrets.ps1`（`WorkingTree` & `Staged`）0 命中；`git diff --check` 干净；全量 JVM 单测与双 APK 编译通过：**85 suites / 523 tests / 0 failures / 0 errors / 0 skipped**（含 `PilgrimPassportPdfExporterTest` 3/3、`SceneCompareStudio2Test` 2/2、`SceneCompareExportTest` 7/7）；新增 `Stage6CPassportAndCompare2Test.java` 编译通过；临时 APK 已删除；未推送、未直接装机。

---

## 二十六、Stage 6D：每行程行前/机位清单、行中通知联动与全 9 页 5 主题 / 360dp 巡检（2027-01-02）

1. **每行程行前装备与必拍机位清单（`TravelChecklistHelper.java`、`TravelChecklistSheet.java`、`TravelPlanActivity.java`、`activity_travel_plan.xml`）**
   - `TravelChecklistHelper.java`（配套 `TravelChecklistHelperTest` 3/3）：纯本地 JSON 持久化（`SharedPreferences` `livecamera_travel_checklists`，零 Room 表改动、零网络请求），按 `planId` 自动初始化 5 项巡礼行前装备预设并按站点自动同步「必拍机位 · 站名」清单，支持自定义新增/勾选/删除、分类进度统计与行中通知摘要格式化。
   - `TravelChecklistSheet.java`：5 主题毛玻璃 BottomSheet，提供「全部 / 装备 / 机位」分类胶囊、实时进度条、圆点勾选动画与底部内联圆角添加栏；挂载于 `TravelPlanActivity` 水平工具条 `btnTravelChecklist`（「清单 X/Y」，全清后自动切翠绿「✓ 清单全齐」）。
2. **行中伴随通知联动与全 9 页面 5 主题 / 360dp 巡检抛光（`DepartureNotificationHelper.java`、`activity_travel_plan.xml`、`TravelPlanActivity.java`）**
   - `DepartureNotificationHelper.showOrUpdateNotification(...)` 自动附带当前计划清单完成度（`· 清单 X/Y` / `· 清单已全清 ✓`），且在 `TravelChecklistSheet` 勾选或增删后即时刷新锁屏伴随通知（完整保留原有 `buildNotificationContent` 签名与 `DepartureNotificationHelperTest` 8/8 契约）。
   - 全量巡检 9 大 Activity 布局与控件样式，定位并修复 `activity_travel_plan.xml` 中唯一未统一样式的 Codex 原生按钮 `btnMapsTrip`（「规划步行路线」），升级为 5 主题同步的 `16dp` 圆角、`44dp` 高度、`ic_route_plan` 图标与弹簧按压反馈；同步在 `Stage6DChecklistAndAuditTest.java` 覆盖全部 9 大 Activity（含 `GhostOverlayCameraActivity`）的 5 主题 WCAG AA 对比度与渲染校验。全程零触碰 TTS / 音频路径。
3. **验收记录（Stage 6 全阶段 6A–6D 收官）**：
   - P0 认领任务 `ea8e56d0b44e4ec1a210cab842bc2890`；`scripts/scan-secrets.ps1`（`WorkingTree` & `Staged`）0 命中；`git diff --check` 干净；全量 JVM 单测与双 APK 编译通过：**86 suites / 526 tests / 0 failures / 0 errors / 0 skipped**（含 `TravelChecklistHelperTest` 3/3、`DepartureNotificationHelperTest` 8/8 及 6A/6B/6C/Codex 第 1–4 轮全部单测）；新增 `Stage6DChecklistAndAuditTest.java` 编译通过；临时 APK 已删除；未推送远端、未绕过 `develop` 直接装机。
