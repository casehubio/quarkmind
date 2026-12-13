---
id: PP-20260610-88dbbd
title: "Game lifecycle observers that read per-game state must use @Observes (synchronous)"
type: rule
scope: repo
applies_to: "CDI observers on GameStarted and GameStopped that read per-game state: GameSession, SC2StrategyRouterTask, MilestoneSession"
severity: important
refs:
  - quarkmind-sc2/src/main/java/io/quarkmind/agent/MilestoneOutcomeRecorder.java
  - quarkmind-sc2/src/main/java/io/quarkmind/agent/cbr/SC2StrategyRouterTask.java
  - quarkmind-sc2/src/main/java/io/quarkmind/agent/GameSession.java
violation_hint: "@ObservesAsync on GameStopped → body may run after the per-game state was reset for the next game → records wrong strategy/context, or reads reset UUID from GameSession"
created: 2026-06-10
---

`AgentOrchestrator.startGame()` calls `GameSession.reset()`, and the **synchronous** `GameStarted` observers reset the rest (`MilestoneOutcomeRecorder` clears its session and strategy spans). A `@ObservesAsync GameStopped` body is dispatched to a worker thread after `Event.fire()` returns — meaning a rapid `stopGame()` → `startGame()` sequence can execute the `GameStarted` reset before the async `GameStopped` body reads the state. The result is silently wrong attribution (recording the new game's strategy as the previous game's outcome).

```java
// Wrong — races with the reset for the next game
void onGameStopped(@ObservesAsync GameStopped event) {
    UUID session = gameSession.id(); // may already be the next game
}

// Correct — fires inline during Event.fire(), guaranteed before any subsequent @Observes
void onGameStopped(@Observes GameStopped event) {
    UUID session = gameSession.id(); // still this game
}
```

Use `@ObservesAsync` only for observers that do blocking I/O (JDBC, network) and do not read volatile game lifecycle state. `MilestoneOutcomeRecorder` uses the in-memory `OutcomeRecorder` — synchronous is safe. Consistent with `GameSession.reset()` only in `startGame()` (not `stopGame()`) for the same race-prevention reason.
