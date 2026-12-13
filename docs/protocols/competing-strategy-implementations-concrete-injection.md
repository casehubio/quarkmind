---
id: PP-20260610-3c3e89
title: "Inject concrete StrategyTask type in @QuarkusTest — seam interface is ambiguous with three implementations"
type: rule
scope: repo
applies_to: "All @QuarkusTest classes that inject a StrategyTask for testing a specific implementation"
severity: important
refs:
  - quarkmind-sc2/src/main/java/io/quarkmind/agent/QuarkMindCaseHub.java
violation_hint: "@Inject @CaseType(\"starcraft-game\") StrategyTask strategyTask — AmbiguousResolutionException at CDI validation with three competing implementations"
created: 2026-06-10
---

Three `StrategyTask` implementations compete (`DroolsStrategyTask`, `EarlyPressureStrategyTask`, `EconomicExpansionStrategyTask`); `QuarkMindCaseHub` finds them all through `Instance<TaskDefinition>`. `@Inject @CaseType("starcraft-game") StrategyTask` is therefore ambiguous and causes a `DeploymentException` in all `@QuarkusTest` classes that use it.

Test classes that exercise a specific implementation must inject the concrete type:

```java
// Wrong — ambiguous
@Inject @CaseType("starcraft-game") StrategyTask strategyTask;

// Correct — concrete type, no ambiguity
@Inject @CaseType("starcraft-game") DroolsStrategyTask strategyTask;
```

Set `QuarkMindCaseFile.STRATEGY_SELECTED_ID` in the test context to the ID of the strategy under test: each strategy's `activateIf()` compares it with its own ID, and `SC2StrategyRouterTask` writes it in a real game. Tests that need all implementations use `@Any Instance<StrategyTask>`.
