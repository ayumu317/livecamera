# Project Agent Notes

## Android coordination P0 (2026-12-31)

Read [the shared protocol](docs/android-coordination.md) and current PA chat status/logs before work. Run git fetch origin, python scripts/coord.py check and start with task owner and repository-relative scopes before editing. Extend before expanding scope. Finish after tested local commits. Do not bypass conflicts or take over another task. Both feature branches must include develop. Integrate in D:/codex/livecamera-integration on develop. Only use python scripts/coord.py install SERIAL --execute there for authorized daily PJZ110 installations. No direct adb/IDE daily installs. Record commit and installed hash in chat. These rules supersede older daily build instructions below.

## Current Status

This directory is the primary LiveCamera-LBS Android Gradle workspace.

LiveCamera-LBS Android APP project:

`D:\codex\livecamera-lbs`

Backend/system project:

`D:\codex\面向旅游巡礼场景的 AI 辅助信息管理系统\Tour-AI-Info-Management-System`

Use this APP path for all future APP edits, builds, tests, secret scans, Android Studio project opening, and backend/system integration work.

Use the backend/system path when an APP-side thread needs to inspect or coordinate with the management system backend, API contracts, tests, deployment config, reports, or online deployment settings.

## Legacy APP Copies

Do not use the previous Android Studio copy as the working APP project:

`C:\Users\s1867\AndroidStudioProjects\livecamera`

Do not use the non-ASCII migration copy as the primary Gradle workspace:

`D:\codex\巡礼`

These old paths are retained only as historical backups or references unless the user explicitly asks to inspect them.

## Path And Gradle Test Policy

Use this ASCII-only workspace path for Android Gradle work:

`D:\codex\livecamera-lbs`

Android Gradle Plugin unit tests may fail under non-ASCII Windows paths with `ClassNotFoundException` even when test `.class` files are compiled and `:app:assembleDebug` succeeds. This ASCII workspace is therefore the default APP test/build workspace.

The previous non-ASCII workspace needed:

```properties
android.overridePathCheck=true
```

Do not re-add that override in this ASCII workspace unless a new Gradle error explicitly requires it.

## Verification

Run these from `D:\codex\livecamera-lbs`:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\scan-secrets.ps1 -Mode WorkingTree
.\gradlew.bat :app:assembleDebug --console=plain
.\gradlew.bat :app:testDebugUnitTest --console=plain
```

Expected result: secret scan passes, `:app:assembleDebug` reports `BUILD SUCCESSFUL`, and `:app:testDebugUnitTest` does not fail from path-related class loading errors.

## Safety Notes

Do not commit `local.properties`, API keys, tokens, APK/AAB files, or generated build outputs.
Do not move work back to the old Android Studio path.
Do not split the legacy single-activity architecture unless explicitly requested.
Do not change Doubao prompts, backend API contracts, Room schema, or stored API keys/tokens unless explicitly requested.

## Frontend UI Redesign Handoff (2026-11-25)

Active UI redesign branch:

`ui/anime-visual-redesign` (branched from `codex/location-provider-migration`)

Detailed changelog, new/modified file manifest, `AppThemeStyler` multi-theme/dark-mode notes, and `androidTest` view hierarchy invariants are recorded in:

`docs/2026-11-25-ui-anime-visual-redesign.md`

Read that document first before making further frontend layout, drawable, or theme changes so existing `PreviewPresentationTest`, `ResultPresentationTest`, and `AnimeCandidatePresentationTest` contracts remain intact.

## Workspace Modularization Handoff (2026-12-19)

The 4 largest Android UI/controller files have been structurally modularized into package-private classes in `com.example.livecamera` (**zero feature deletions, zero API/behavior changes**, all `androidTest` reflection contracts preserved):

- `PilgrimV01Sheets.java` is now a thin public Facade (`TAG_*`, callback interfaces, and `show*` entry points unchanged); implementations live in `PilgrimSheetUiKit.java`, `PilgrimWorkCandidateSheet.java`, `PilgrimLayeredGuideSheet.java`, `PilgrimRouteDraftSheet.java`, `PilgrimActionConfirmSheet.java`, and `PilgrimInTripAlertsSheet.java`.
- `MainActivity.java` retains the single-activity shell and all reflection-accessed fields/inner classes/methods; compare dialog, bitmap/EXIF media, and destination sheet/map helpers live in `MainCompareDialogController.java`, `MainMediaBitmapHelper.java`, and `MainLocationSheetHelper.java`.
- `AgentAssistantController.java` delegates proposal cards, spot carousels, and composer dock controls to `AgentProposalCardBinder.java`, `AgentSpotCarouselBinder.java`, and `AgentComposerDockHelper.java`.
- `MyPaWorkspaceController.java` delegates dialogs and task/action/approval card binding to `MyPaDialogsHelper.java` and `MyPaCardBinder.java`.

See Section Twelve of `docs/2026-11-25-ui-anime-visual-redesign.md` for the full module responsibility map before editing these areas.

## Mobile OS Integration Handoff (2026-12-24, Stage 1: S1–S3)

Android system-level integrations added across S1–S3 (zero background polling, zero Room schema changes, all existing `MainActivity` reflection contracts preserved):

- **S1 (Quick Entry & Share)**: `ShareIntentHelper.java` (`ACTION_SEND` image/text + `ACTION_QUICK_LAUNCH`), `PilgrimQuickTileService.java` (Quick Settings Tile), `PilgrimShortcutHelper.java` + `res/xml/shortcuts.xml` (static/dynamic/pinned shortcuts), `RecentScreenshotDetector.java` (foreground-only 90s screenshot pill).
- **S2 (4×2 Glass Home Widget)**: `PilgrimWidgetStateHelper.java`, `PilgrimAppWidgetProvider.java`, `res/layout/widget_pilgrim_journey.xml`, `res/xml/pilgrim_app_widget_info.xml` (event-driven refresh on diary/recognition/travel/theme changes; strictly RemoteViews-safe).
- **S3 (Departure Companion, Calendar & EXIF)**: `DepartureNotificationHelper.java` + `DepartureNotificationReceiver.java` (ongoing lockscreen progress notification with quick check-in/nav), `TravelCalendarExportHelper.java` (zero-permission `CalendarContract.Events` export), `PhotoExifMetadataHelper.java` (Android 15 `ACCESS_MEDIA_LOCATION` + `MediaStore.setRequireOriginal` GPS EXIF assist & `<300m` nearby check-in banner).

See Sections Thirteen–Fifteen of `docs/2026-11-25-ui-anime-visual-redesign.md` for full details and instrumentation test suites (`MobileIntegrationS1Test`, `MobileIntegrationS2Test`, `MobileIntegrationS3Test`).

## Stage 2 Footprint Topology & Long-Image Export Handoff (2026-12-25)

- **Route Topology & Map Backdrop**: `RouteMapTileLoader.java` (AMap w/ `wgs84ToGcj02` in Mainland China, Carto Voyager/Dark + OSM overseas, offline contour fallback), `RouteTopologyHelper.java` (`EPSG:3857` 1:1 Web Mercator projection + shared Canvas renderer), `RouteTopologyCanvasView.java` (interactive tap-to-inspect view mounted in `PilgrimDiaryActivity` & `TravelPlanActivity`).
- **Monthly Timeline & System Album**: `PilgrimTimelineHelper.java` (monthly diary filter chips preserving `DiaryPresentationTest`), `MediaStoreSaveHelper.java` (zero-permission save into `Pictures/巡礼相机` shared across postcards, compare diptychs, and long images).
- **1080px Long-Image Souvenirs**: `PilgrimLongImageGenerator.java` & `PilgrimLongImageSheet.java` (`dialog_pilgrim_long_image_sheet.xml`) supporting Diary achievement & Travel roadbook exports with embedded map backdrop. See Section Sixteen of `docs/2026-11-25-ui-anime-visual-redesign.md` and `Stage2FootprintVisualizationTest`.

## Stage 3 Recognition Workflow 2.0 & Sensor Ghost Camera Handoff (2026-12-25)

- **Pre-Recognition Crop & De-letterbox**: `DeletterboxCropHelper.java`, `CropFrameOverlayView.java`, `ImageCropBottomSheet.java` (`dialog_image_crop_sheet.xml`) wired to `MainActivity`'s `btnCropPreviewImage`.
- **Multi-Photo Batch Queue & Share**: `BatchIdentifyQueueHelper.java` (max 6 photos, sequential queue + cached results), `ShareIntentHelper` `ACTION_SEND_MULTIPLE` (`Kind.SHARED_IMAGE_BATCH`), `MainActivity` `cardBatchQueueStrip` & `layoutHomeQuickTools` (`btnHomeGhostCamera` | `btnBatchIdentifyPick`).
- **Sensor Ghost Camera 2.0**: `GhostCameraSensorHelper.java`, `GhostHorizonLevelView.java`, `GhostOverlayCameraActivity.java` (horizon level `±1.5°`, live compass, volume-key shutter, reference-optional mode, `EXTRA_OPEN_IN_HOME_ON_CAPTURE`), plus 1-tap entries on Home, Result reference card (`btnResultGhostCamera`), Drawer (`nav_ghost_camera`), `AgentSpotCarouselBinder`, and `TravelPlanActivity`. See Section Seventeen of `docs/2026-11-25-ui-anime-visual-redesign.md` and `Stage3WorkflowAndCameraTest`.

## Stage S4 Mobile Ecosystem Polish & Stage 4 Feedback/Backup Handoff (2026-12-26)

- **4A (System Text Selection, `geo:` URI & Clipboard Clue Pill)**: `ExternalClueIntentHelper.java` handles `ACTION_PROCESS_TEXT` (`text/plain`), `ACTION_VIEW` (`geo:` scheme), and user-tap-only clipboard parsing (Anitabi, AMap, Google/Baidu/Apple Maps, Xiaohongshu, Bilibili, `geo:`, raw coords, plain text) without touching `ClipboardManager` outside `btnAgentPasteClue`'s click listener (Android 12+ privacy compliant). Wired in `AndroidManifest.xml`, `AgentAssistantActivity.java`, `AgentAssistantController.java`, and `AgentComposerDockHelper.java` with frosted-glass `AppFeedbackBarHelper` `"立即发送"` action pill + composer pulse.
- **4B (2×2 Pilgrimage Polaroid Home Widget)**: `PilgrimPolaroidWidgetHelper.java`, `PilgrimPolaroidWidgetProvider.java` (`ACTION_NEXT_POLAROID`), `res/layout/widget_pilgrim_polaroid.xml`, `res/xml/pilgrim_polaroid_widget_info.xml` (RemoteViews-safe, event-driven refresh piggybacking on `PilgrimAppWidgetProvider.requestRefresh`, top-20 photo cycling, Settings pin entry `rowAddPolaroidWidget`).
- **4C (Foreground Onsite Proximity Radar)**: `TravelOnsiteRadarHelper.java` (`ARRIVAL_RADIUS_METERS = 150.0`) wired into `TravelPlanActivity.java` via foreground-only `NativeLocationHelper` (paused in `onPause`, zero background location permission), displaying per-stop `"距你 XXm"` badges and a `<150m` mint arrival banner with 1-tap Ghost Camera (`◎ 拍同款`) and instant check-in (`✓ 立即打卡`).
- **4D & 4F (Unified Glass Undo Feedback, Graded Haptics & Transitions)**: `AppFeedbackBarHelper.java` (`view_app_feedback_bar.xml`, IME/systemBars inset-aware, 5-theme frosted glass, commit-once/undo-safe `UndoSessionState`) wired for optimistic 4.5s undoable diary deletion (`PilgrimDiaryActivity`), stop check-in undo (`TravelPlanActivity`), and batch queue clear undo (`MainActivity` + `BatchIdentifyQueueHelper.restoreSnapshot`), plus `UiMotionHelper` `rejectHaptic`, `heavyImpact`, and API 34+ `applyForwardTransition`/`applyBackTransition`.
- **4E (Zero-Permission ZIP/JSON Diary Backup & Restore)**: `PilgrimBackupRestoreHelper.java` (pure JVM-testable ZIP/JSON engine with Zip Slip protection, size/count guards, and `(timestamp, animeName, locationName)` deduplication; zero Room schema changes, zero storage permissions via SAF `CreateDocument`/`OpenDocument`) + `PilgrimBackupSheet.java`, mounted in `PilgrimDiaryActivity` (`showExportActionSheet`) and `SettingsActivity` (`rowDiaryBackupRestore`).
- See Section Eighteen of `docs/2026-11-25-ui-anime-visual-redesign.md` and `MobileIntegrationS4Test` / `Stage4FeedbackAndBackupTest`.

## Stage 5A Curtain Reveal Video, Composition Sync & Cinema Palette Handoff (2026-12-31)

- **Composition Sync Score & Cinema Palette Engine**: `SceneCompositionAnalyzer.java` (pure-Java `64×64` Sobel edge-magnitude + `8×8` orientation histogram + block luminance structural similarity scoring `"机位同步率 XX% · S级复刻/A级同款/B级留念/自由构图"`, 5-point shift directional alignment tip, and 12-bit quantized 5-color cinema palette extractor sorted dark-to-light; `SceneCompositionAnalyzerTest` 6/6).
- **Native `MediaCodec` + `MediaMuxer` Curtain Reveal MP4 Exporter**: `SceneCurtainVideoExporter.java` (zero FFmpeg dependency; 1080×1080 30fps 4s H.264 MP4 with 720p automatic fallback, animated curtain sweep + `"巡礼済"` seal + sync badge + 5-color palette bar; `SceneCurtainVideoExporterTest` 4/4) + `MediaStoreSaveHelper.saveMp4FileToSystemMovies(...)` (`Movies/巡礼相机`, zero storage permissions).
- **Always-Accessible Compare Studio & Redesigned Postcard Palette**: `MainCompareDialogController.java` (`openStandaloneSceneCompare` + `showCustomComparePickerSheet` + live debounced re-scoring + upgraded export sheet with live MP4 progress), wired into 4 natural entries: Home quick tools (`btnHomeCompareStudio`), Drawer (`nav_compare_studio`), Result reference card (`cardReferenceFrame`), and Diary record detail (`btnDetailCompareStudio`). `SceneCompareExportHelper.java` stamps sync badge + 5-color swatches on 1440px PNG souvenirs; `PilgrimPostcardGenerator.java` renders a non-occluding 5-column Pantone-inspired cinema color strip with `#HEX` labels directly beneath the photo frame across all 4 templates (toggled via `chipPostcardShowPalette`).
- See Section Nineteen of `docs/2026-11-25-ui-anime-visual-redesign.md` and `Stage5ACurtainVideoAndSyncTest`.

## Stage 5B AR Bearing Compass, Solar Light Tracker & Ghost Camera 3.0 Handoff (2026-12-31)

- **Offline NOAA Solar & Bearing Core**: `PilgrimSolarHelper.java` (pure-Java 2-pass offline NOAA solar ephemeris with auto JST/CST/UTC timezone detection, sunrise/morning-golden/evening-golden/sunset/blue-hour schedule, great-circle initial bearing, signed shortest turn angle, `±12°` magnetic target alignment, and frontlit/sidelit/backlit lighting advice; `PilgrimSolarHelperTest` 9/9) + `PilgrimBearingDialView.java` (zero-allocation frosted-glass compass pointer dial with mint alignment glow and outer-rim sun dot).
- **Ghost Overlay Camera 3.0**: `GhostOverlayCameraActivity.java` & `activity_ghost_overlay_camera.xml` upgraded with `EXTRA_TARGET_LATITUDE`/`EXTRA_TARGET_LONGITUDE`, target bearing dial + golden-hour/lighting HUD (`viewGhostBearingDial`, `tvGhostSolarBadge`, `±12°` confirm haptic with 2.5s cooldown, foreground-only location fix when already granted), Camera2 pinch/button zoom (`1.0x -> 2.0x -> 3.0x`, API 30+ `CONTROL_ZOOM_RATIO` + API 24–29 crop fallback applied to preview & capture), tap-to-focus reticle + auto-hiding EV compensation slider, and `定时关 / 3s / 5s` self-timer countdown (`GhostCamera3ControlsTest` 4/4).
- **Travel Plan Directional Radar & Solar Schedule**: `TravelPlanActivity.java` & `activity_travel_plan.xml` wired with foreground-only `GhostCameraSensorHelper.SensorListener` bearing dial inside `cardTravelOnsiteRadar` (paused in `onPause`/`onDestroy`), offline `cardTravelSolarLightStrip` + 5-theme `showSolarLightScheduleSheet` BottomSheet, and target coordinate passthrough into `GhostOverlayCameraActivity`.
- See Section Twenty of `docs/2026-11-25-ui-anime-visual-redesign.md` and `Stage5BBearingAndSolarTest`.

## Stage 5C Offline Field Kit, Fullscreen Ask-Directions Card & GPX/KML Handoff (2026-12-31)

- **GPX 1.1 / KML 2.2 Codec & Offline Travel Pack**: `PilgrimGpxKmlHelper.java` (pure-Java GPX 1.1 + KML 2.2 exporter/importer with XXE & 4MB/200-point guards; `PilgrimGpxKmlHelperTest` 6/6) + `TravelOfflinePackHelper.java` (per-plan atomic JSON snapshot under `files/offline_packs/plan_<id>.json`, pre-warming light & dark `RouteMapTileLoader` disk tiles and best-effort Glide thumbnails; `TravelOfflinePackHelperTest` 5/5).
- **Fullscreen Universal Ask-Directions Card & Zero-Permission TTS**: `PilgrimTaxiCardHelper.java` (`PilgrimTaxiCardHelperTest` 6/6) renders a bright high-contrast fullscreen ask-directions dialog (`0.92f` temporary brightness boost restored on dismiss) with auto Japan/China locale detection, universal phrases (`すみません、ここへ行きたいです` / `您好，请问这里怎么走？谢谢！`), `addressLine` deduplication, and zero-permission native `TextToSpeech` with automatic Chinese fallback (`fallbackChineseTtsText`) when a Japanese voice pack is not installed on ColorOS.
- **Travel, Diary & Home Wiring (Zero New Permissions, Zero `MainActivity` Changes)**: `TravelPlanActivity.java` & `activity_travel_plan.xml` add `btnTravelOfflinePack` (with airplane-mode `loadCachedOverview` fallback in `selectPlan`), `btnTravelGpxKml` (SAF GPX/KML export & live `RouteTopologyCanvasView` import preview sheet), and per-stop/radar `"问路卡"` buttons; `PilgrimDiaryActivity.java` & `dialog_pilgrim_record_detail.xml` add `btnDetailTaxiCard` and `"导出足迹 GPX 轨迹 (.gpx)"`; `MainLocationSheetHelper.java` adds `"出示问路大字卡"`.
- See Section Twenty-One of `docs/2026-11-25-ui-anime-visual-redesign.md` and `Stage5COfflineTaxiAndGpxTest`.

## Stage 5D Whisper Audio Guide, Voice Dictation & Diverse Shrine Stamp Gallery Handoff (2026-12-31)

- **Android 11+ (`targetSdk 36`) TTS/STT Package Visibility & Fallback Binding**: `AndroidManifest.xml` adds a minimal `<queries>` block for `android.intent.action.TTS_SERVICE`, `android.speech.RecognitionService`, and `android.speech.action.RECOGNIZE_SPEECH` (zero new permissions, zero existing components altered). Without `<queries>`, Android 15 / ColorOS hides user-installed TTS engines such as `com.google.android.tts` from `TextToSpeech` initialization. `PilgrimAudioGuideHelper.java` (`PilgrimAudioGuideHelperTest` 11/11) and `PilgrimTaxiCardHelper.java` both share `discoverTtsEnginePackages` + `selectFallbackEnginePackage` (prioritizing `com.google.android.tts`) + `configureSpeechAudioAttributes` (`USAGE_ASSISTANT` / `CONTENT_TYPE_SPEECH`) with single explicit fallback retry.
- **Zero-Permission Voice Dictation & Audio Guide Wiring**: `PilgrimVoiceInputHelper.java` (`PilgrimVoiceInputHelperTest` 7/7) wraps `RecognizerIntent.ACTION_RECOGNIZE_SPEECH` (`zh-CN`). Wired into `AgentAssistantActivity` / `AgentAssistantController` / `AgentComposerDockHelper` / `view_agent_workspace.xml` (`btnAgentVoiceInput` `"语音"` + `"立即发送"` undo pill, assistant reply `"🎧 朗读"` / `"⏹ 停止"` + `1.0x/1.25x/1.5x` speed pill), `PilgrimDiaryActivity` / `dialog_pilgrim_record_detail.xml` (`btnDetailAudioGuide` + `tvDetailAudioSpeed`, stopped on sheet dismiss/`onPause`), and `SettingsActivity` / `activity_settings.xml` (`rowSystemTtsSettings` `"系统语音与日语语音包"`).
- **12-Stamp Diverse Shrine Gallery & 4-Style Collectible Share Cards**: `PilgrimAchievementHelper.java` (`PilgrimAchievementHelperTest` 9/9), `PilgrimStampBadgeView.java`, and `PilgrimAchievementSheet.java` compute 12 achievements live from `List<PilgrimRecord>` (zero Room schema change; 4 rank tiers) across **5 distinct stamp silhouettes** (`CIRCULAR_SHRINE` 神社圆印, `SQUARE_HANKO` 古风方印, `OCTAGON_STATION` 铁道站章, `PETAL_SAKURA` 花瓣御印, `DIAMOND_CREST` 星纹徽印 — zero allocations in `onDraw`) and **4 live-previewable 900×1200 collectible card themes** (`WASHI_GOSHUIN` 和纸御朱印, `JR_TICKET` 铁道车票, `MIDNIGHT_GOLD` 黑金星夜, `SAKURA_GLASS` 晴空手帐) selectable inside the unlocked stamp detail sheet.
- **Future Direction Noted by User**: External TTS models / voice cloning so audio guide narration can match anime works & character voices (keep `PilgrimAudioGuideHelper.AudioGuidePlayer` cleanly abstracted as the playback facade when extending in Stage 6).
- See Section Twenty-Two of `docs/2026-11-25-ui-anime-visual-redesign.md` and `Stage5DAudioVoiceAndStampsTest`.

## Stage 6A Codex Channel/Evidence Visual Polish & Diary Footprint Recap Handoff (2026-12-31)

- **Multi-Channel Model Picker Visual Polish**: `AgentModelPickerSheet.java` preserves all Codex `8069321` per-channel routing and `modelsForProfile`/`switchCustomProfileModel` behavior while adding 5-theme WCAG AA readable accents, emerald live status dot / idle stroke ring, semantic channel pills (`巡礼云端` / `OpenAI Chat` / `Responses` / `Anthropic`), sanitized host tags, elevated header count pill, `"★ 当前默认"` active model highlight, and `UiMotionHelper.attachSpringPress`.
- **4-Tier Pilgrimage Evidence Badges & Frosted Source Sheet**: `PilgrimEvidenceCardHelper.java` (`PilgrimEvidenceCardHelperTest` 8/8) classifies Codex's `landmarkRelation` + `researchStatus` into 4 semantic tiers (`SCENE_VERIFIED` emerald, `EVENT_OFFICIAL` indigo, `PUBLIC_CROSS_CHECKED` teal/sky, `PENDING_CLUE` amber) and renders frosted evidence badges + clickable source pills in `MainActivity.addAnimeCandidateCard` (preserving `layoutAnimeCandidateList` child counts and all `ResearchPresentationTest` / `MainActivity` reflection contracts). `ResearchLinks.java` upgrades multi-URL `open()` to a 5-theme frosted-glass `BottomSheetDialog` (`✦ 公开资料与巡礼证据来源`) while keeping `publisher`/`sources`/`caption`/`appendLink`/`enable` unchanged.
- **Editorial Diary Grid Badges & Live Work/Month Recap**: `PilgrimDiaryRecapHelper.java` (`PilgrimDiaryRecapHelperTest` 6/6) computes live KPIs, top-5 anime works, and 6-month heat buckets directly from `List<PilgrimRecord>` (zero Room schema changes) with a 5-theme `showRecapSheet` mounted via `btnDiaryRecap` (`✦ 回顾`) in `PilgrimDiaryActivity.java`, plus `tvGridMetaBadge` (`◎ 同框` / `📍 坐标` / `✦ 实拍`) and `tvGridDate` in `item_pilgrim_grid.xml`. Zero TTS/Audio files touched.
- See Section Twenty-Three of `docs/2026-11-25-ui-anime-visual-redesign.md` and `Stage6AVisualPolishAndRecapTest`.

## Stage 6B Album EXIF Footprint Scanner, 4×2 Solar Widget & Codex Rounds 1–4 UI Polish Handoff (2027-01-02)

- **Zero-Upload Local Album GPS EXIF Footprint Scanner**: `AlbumExifFootprintHelper.java` (`AlbumExifFootprintHelperTest` 6/6) reuses `PhotoExifMetadataHelper` strictly on-device (foreground-only, zero photo upload, zero new permissions) to scan recent MediaStore or manually picked photos, cluster them spatially (`5km` radius) with offline pilgrimage/domestic region labels, project clusters onto `RouteTopologyHelper.TopologyModel`, and build deduplicated quick-import `PilgrimRecord`s (`files/livecamera_diary/diary_exif_*`, zero Room schema changes). `AlbumExifScannerSheet.java` renders a 5-theme frosted BottomSheet with `✦ 本地零上传` badge, live `RouteTopologyCanvasView` map backdrop, Glide thumbnail strips, `"批量识图（最多6张）"` -> `BatchIdentifyQueueHelper`, and `"导入手帐"`, mounted in Home Drawer (`nav_exif_scanner` in `drawer_main.xml` / `MainActivity.java`) and Diary export/tools sheet (`PilgrimDiaryActivity.java`).
- **4×2 Golden-Hour & Next-Stop Solar Home Widget**: `PilgrimSolarWidgetHelper.java` (`PilgrimSolarWidgetHelperTest` 4/4) resolves the active travel plan's next unchecked stop coordinates -> cached diary/recognition spot -> Tokyo Odaiba preview fallback and computes offline NOAA golden-hour/sunrise/sunset/blue-hour schedules via `PilgrimSolarHelper`. `PilgrimSolarWidgetProvider.java` (`widget_pilgrim_solar.xml`, `pilgrim_solar_widget_info.xml`, `bg_widget_solar_*.xml`, registered in `AndroidManifest.xml`) is strictly RemoteViews-safe, piggybacks on `PilgrimAppWidgetProvider.requestRefresh` (synced from `TravelPlanActivity` & `PilgrimDiaryActivity`), supports instant tap-to-refresh (`ACTION_REFRESH_SOLAR`), launches Ghost Camera aimed at the target stop via `ShareIntentHelper.TARGET_SOLAR_CAMERA`, and adds Settings pin row `rowAddSolarWidget` (`"4×2 黄金追光小组件"`).
- **Codex Rounds 1–4 Modal & Backup UI Polish**: `PilgrimThemedDialogHelper.java` provides 5-theme WCAG AA `ContextThemeWrapper` (`24dp` rounded surface + `1dp` hairline stroke + `16dp` `surfaceElevated` info cards + `14dp` rounded bordered `EditText` + `MaterialButton` soft pills) applied across `TravelFieldActions.java` (public transit vs walking comparison `transportTimes`, multi-day lodging `setup`/`divide`, time pickers, streetview/location pickers), `AgentAssistantController.java` (styling `"选备用模型 · 仅本次"` as an outlined secondary pill so `"重试本轮"` stays the single primary CTA, plus `chooseBackup`/`confirmBackup` dialogs), and `AgentModelPickerSheet.java` (`testGeneration` connectivity test dialogs), preserving 100% of titles, hints, labels, API behavior, and `TravelPlanActionsDeviceTest` / `AgentModelSettingsTest` contracts. Zero TTS/Audio files touched.
- See Section Twenty-Four of `docs/2026-11-25-ui-anime-visual-redesign.md` and `Stage6BExifSolarAndCodexUiTest`.

## Stage 6C Flipbook Digital Passport, Native PDF Souvenir & Compare Studio 2.0 Handoff (2027-01-02)

- **Interactive Flipbook Digital Passport & Pure-Android `PdfDocument` Export**: `PilgrimPassportPdfExporter.java` (`PilgrimPassportPdfExporterTest` 3/3) builds deterministic multi-page A4 (`595×842pt`) pagination plans (Page 1 embossed cover + stats + unlocked shrine stamps grid; Pages 2..N two editorial photo-spreads per page, capped safely at 40 records) and renders print-ready PDFs via `android.graphics.pdf.PdfDocument` over zero-permission SAF `CreateDocument("application/pdf")`. `PilgrimPassportBookSheet.java` delivers a zero-dependency 5-theme frosted flipbook viewer with horizontal swipe gestures, 120Hz 3D `rotationY` page-turn animations, quick-jump tabs (`封面` / `朱印页` / `足迹页`), live `PilgrimStampBadgeView` visa spread, and 1-tap PDF export, mounted in `PilgrimDiaryActivity.java`.
- **Compare Studio 2.0 ("Diagonal Split 时空斜切" & "35mm Filmstrip 胶片三格")**: `SceneCompareView.java` adds `MODE_DIAGONAL` (`-22°` tilted split with zero-allocation `diagonalClipPath`, rotated luminous cyan glow beam, tilted glass handle, smooth 3-way crossfade, and `renderCompositeToRect` support). `SceneCompareExportHelper.java` adds `LAYOUT_DIAGONAL` (`"时空斜切"`) and `LAYOUT_FILMSTRIP` (`"35mm 胶片"`, 3 stacked cinema frames `01A` Reference / `02A` Diagonal Split / `03A` Pilgrim Shot with sprocket perforations and 5-color palette footer; `SceneCompareStudio2Test` 2/2). `dialog_scene_compare.xml` & `MainCompareDialogController.java` add `btnCompareDiagonal` and upgrade the export sheet to a 2-row 5-layout selector. Zero TTS/Audio files touched.
- See Section Twenty-Five of `docs/2026-11-25-ui-anime-visual-redesign.md` and `Stage6CPassportAndCompare2Test`.

## Stage 6D Per-Trip Checklist, Departure Notification Sync & 9-Activity Polish Audit Handoff (2027-01-02)

- **Per-Plan Pre-Trip Gear & Must-Shoot Shot Checklist**: `TravelChecklistHelper.java` (`TravelChecklistHelperTest` 3/3) persists per-plan checklists in local JSON SharedPreferences (`livecamera_travel_checklists`, zero Room schema changes, zero network writes), auto-seeding 5 pre-trip gear presets + per-stop `"必拍机位 · <站名>"` items with deduplicated stop merging, custom item add/toggle/delete, progress calculation, and compact Departure Notification progress suffix (`"清单 X/Y"` / `"清单已全清 ✓"`). `TravelChecklistSheet.java` delivers a 5-theme frosted BottomSheet with category filter pills (`全部` / `装备` / `机位`), progress bar, tactile circular checkboxes, and inline `"＋ 添加"` input bar.
- **TravelPlan & Departure Notification Linkage + 9-Activity Polish Audit**: `DepartureNotificationHelper.java` appends live checklist progress into ongoing companion notifications (re-triggered immediately on checklist toggles inside `TravelChecklistSheet`). `activity_travel_plan.xml` & `TravelPlanActivity.java` mount `btnTravelChecklist` in the 360dp-safe horizontal tool strip (turning emerald when all items are completed) and upgrade Codex's previously unstyled `btnMapsTrip` (`"规划步行路线"`) to full 5-theme `DESIGN.md` `16dp`/`44dp` primary button styling with `ic_route_plan` icon and spring press. Full 9-Activity (including `GhostOverlayCameraActivity`) 5-theme WCAG AA & inflation audit verified in `Stage6DChecklistAndAuditTest.java`. Zero TTS/Audio files touched.
- See Section Twenty-Six of `docs/2026-11-25-ui-anime-visual-redesign.md` and `Stage6DChecklistAndAuditTest`.
