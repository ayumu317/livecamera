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
