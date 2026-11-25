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
