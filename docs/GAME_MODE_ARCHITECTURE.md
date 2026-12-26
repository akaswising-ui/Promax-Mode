# Pro Max Game Mode architecture

This document records the first modular foundation added without replacing the existing Game Hub, overlay, Shizuku tools, or Voice Studio.

## Implemented in this change
- `domain/model/GameSessionState.kt`: canonical lifecycle state and phase definitions.
- `domain/session/GameSessionStateMachine.kt`: validated, synchronized transitions exposed as a read-only StateFlow.
- `domain/model/GameProfile.kt`: validated per-game preference model.
- `data/local/GameProfileStore.kt`: versioned local JSON-backed profile persistence. The API is isolated so Room can replace the storage implementation without changing domain/UI callers.
- Unit tests for valid and invalid session transitions.

## Existing repository integration points
- `GameAssistantService` remains the user-started foreground service and current UsageStats polling owner.
- `ForegroundGameDetector` remains the Usage Access adapter.
- `PermissionTools` and `DndController` remain the Android permission/system adapters.
- `GameAppRepository` remains the selected-game library source.
- Existing overlay, native Voice Studio, Shizuku and file tools are preserved.

## Required next integration steps
1. Inject one application-scoped `GameSessionStateMachine` into the service and UI; do not create separate state copies.
2. On a debounced selected-package foreground transition: snapshot DND policy, enter STARTING_GAME, apply that game's profile, then mark IN_GAME.
3. On app switch or screen lock: enter PAUSED_OR_SWITCHED and use a configurable grace period before EXITING_GAME.
4. Restore the exact DND policy snapshot and remove overlay windows before finishExit() returns to IDLE. Never force DND off if the user had it enabled before the session.
5. Add durable crash-recovery snapshots and session logs before enabling automatic DND by default.
6. Replace profile JSON persistence with Room and global SharedPreferences with DataStore in a separate migration.
7. Add explicit permission rationale screens and per-game profile UI.
8. Verify foreground-service specialUse declarations against each Android release and Play policy. Ordinary apps cannot force another game's CPU/GPU governor or inject processed microphone audio into that game's mic stream.

## Platform constraints
- Usage Access is user-granted special access, not a runtime permission dialog.
- Notification filtering requires Notification Listener access and must respect Android's notification behavior.
- Overlay requires the user to grant Display over other apps.
- DND changes require Notification Policy access; restoration must be snapshot-based.
- Android Game Mode controls are OEM/game dependent. A companion app cannot guarantee a performance mode switch on every device.
