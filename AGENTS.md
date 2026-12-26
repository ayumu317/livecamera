# Project Agent Notes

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
