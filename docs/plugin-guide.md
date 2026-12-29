# Plugin Developer Guide

This guide covers everything needed to write, test, and deploy a new plugin for the QuarkMind StarCraft II agent.

---

## What a Plugin Is

A plugin is a CDI bean that implements one of four task seam interfaces:

| Seam | Interface | Concern |
|---|---|---|
| `StrategyTask` | `agent.plugin.StrategyTask` | High-level game plan — what to build, when to attack |
| `EconomicsTask` | `agent.plugin.EconomicsTask` | Resource management — workers, supply, gas |
| `TacticsTask` | `agent.plugin.TacticsTask` | Army execution — how and where to fight |
| `ScoutingTask` | `agent.plugin.ScoutingTask` | Information gathering — where is the enemy |

Each seam interface extends `io.quarkmind.agency.task.TaskDefinition` (in quarkmind-core). `QuarkMindCaseHub` finds your plugin through CDI — no registration or wiring needed. Start the ID with the name of its phase (`strategy.`, `economics.`, `tactics.`, `scouting.`): the prefix decides when it runs, see [Execution Order](#execution-order).

---

## Anatomy of a Plugin

```java
@ApplicationScoped          // CDI singleton
@CaseType("starcraft-game") // routing key — must be exactly this
public class MyStrategyTask implements StrategyTask {

    @Inject IntentQueue intentQueue;  // inject to queue game commands

    @Override public String getId()   { return "strategy.mine"; }
    @Override public String getName() { return "My Strategy"; }

    // Keys that must be present before this plugin activates
    @Override
    public Set<String> requires() { return Set.of(QuarkMindCaseFile.READY); }

    // Most plugins: requires() alone is the gate — activateIf() returns true unconditionally.
    // Override only when a CDI-injected runtime condition must also gate activation;
    // never re-check keys already declared in requires() here.
    @Override
    public Predicate<CaseContext> activateIf() {
        return ctx -> true;
    }

    // Keys this plugin writes to context (documentation only, not enforced)
    @Override
    public Set<String> produces() { return Set.of(QuarkMindCaseFile.STRATEGY); }

    @Override
    public void execute(CaseContext ctx) {
        // 1. Read game state from the context
        int minerals = ctx.getOrDefault(QuarkMindCaseFile.MINERALS, 0);
        List<Unit> workers = ctx.getList(QuarkMindCaseFile.WORKERS, Unit.class);

        // 2. Make decisions and queue intents
        if (minerals >= 150 && hasGateway(ctx)) {
            intentQueue.add(new TrainIntent(nexusTag, UnitType.PROBE));
        }

        // 3. Write reasoning state back to context
        ctx.set(QuarkMindCaseFile.STRATEGY, "MACRO");
    }
}
```

**When to use a non-trivial `activateIf()`:** when a value in the context, or the state of an injected bean, decides whether this plugin should fire this tick. Two real cases in the platform:

```java
// StrategyTask competing with other strategies — only fire when the router chose it, and never in coach mode:
@Override
public Predicate<CaseContext> activateIf() {
    return ctx -> !"coach".equals(ctx.getString(QuarkMindCaseFile.GAME_MODE))
                  && getId().equals(ctx.getString(QuarkMindCaseFile.STRATEGY_SELECTED_ID));
}
```

```java
// TacticsTask — skip if no threat position has been observed yet:
@Inject ScoutingIntelBroker broker;

@Override
public Predicate<CaseContext> activateIf() {
    return ctx -> broker.current(ScoutingIntelType.THREAT_POSITION).isPresent();
}
```

The engine evaluates `requires()` first (key-presence check), then `activateIf()`. Declare CaseFile key prerequisites in `requires()`; declare CDI-injected runtime conditions in `activateIf()`.

---

## Reading Game State

Game state is available in the `CaseContext` via typed accessor methods. All keys are defined in `QuarkMindCaseFile`.

### Resource keys

| Key constant | Type | Description |
|---|---|---|
| `MINERALS` | `Integer` | Current mineral count |
| `VESPENE` | `Integer` | Current vespene (gas) count |
| `SUPPLY_USED` | `Double` | Supply currently consumed (a Zergling uses 0.5). Never read it as an `int`, see below |
| `SUPPLY_CAP` | `Integer` | Current supply cap |
| `GAME_FRAME` | `Long` | Current game frame (÷22.4 = seconds) |

### Unit and building keys

| Key constant | Type | Description |
|---|---|---|
| `WORKERS` | `List<Unit>` | All workers (Probe, SCV, Drone) |
| `ARMY` | `List<Unit>` | All other units |
| `GEYSERS` | `List<Resource>` | Vespene geysers |
| `MY_BUILDINGS` | `List<Building>` | All player buildings (complete and under construction) |
| `ENEMY_UNITS` | `List<Unit>` | Visible enemy units |

### Agent reasoning keys (written by plugins)

| Key constant | Type | Written by |
|---|---|---|
| `STRATEGY` | `String` | `StrategyTask` — e.g. `"MACRO"`, `"ATTACK"`, `"DEFEND"` |
| `CRISIS` | `String` | Nothing yet — reserved for signalling an emergency condition |

### Reading values

```java
// Scalar — getOrDefault returns the value or a default if absent
int minerals = ctx.getOrDefault(QuarkMindCaseFile.MINERALS, 0);
String strategy = ctx.getOrDefault(QuarkMindCaseFile.STRATEGY, "MACRO");

// Typed list — no cast or @SuppressWarnings needed
List<Unit>     workers   = ctx.getList(QuarkMindCaseFile.WORKERS,      Unit.class);
List<Building> buildings = ctx.getList(QuarkMindCaseFile.MY_BUILDINGS, Building.class);

// Nullable — use getAs() when you need to distinguish absent from zero
Long frame = ctx.getAs(QuarkMindCaseFile.GAME_FRAME, Long.class);
int f = frame != null ? frame.intValue() : 0;

// Presence check
boolean ready = ctx.contains(QuarkMindCaseFile.READY);
```

**`getOrDefault` does not check the type.** `int s = ctx.getOrDefault(SUPPLY_USED, 0)` compiles and throws a `ClassCastException` at run time, because the value is a `Double`. The tick loop only logs it, so the plugin silently does nothing (this is #865). Read numbers as `((Number) ctx.get(key)).intValue()` when you are not sure, and test against a context built by `GameStateTranslator`.

---

## Queuing Intents

Intents are the only way to command the game. Inject `IntentQueue` and call `add()`:

```java
@Inject IntentQueue intentQueue;

// Train a unit from a building
intentQueue.add(new TrainIntent(nexusTag, UnitType.PROBE));
intentQueue.add(new TrainIntent(gatewayTag, UnitType.ZEALOT));

// Build a structure
intentQueue.add(new BuildIntent(probeTag, BuildingType.PYLON, new Point2d(15, 15)));
intentQueue.add(new BuildIntent(probeTag, BuildingType.GATEWAY, new Point2d(17, 18)));

// Move a unit
intentQueue.add(new MoveIntent(unitTag, new Point2d(50, 50)));

// Attack with a unit
intentQueue.add(new AttackIntent(unitTag, new Point2d(100, 100)));
```

**Tags** are unique string identifiers for each unit or building. Read them from `Unit.tag()` or `Building.tag()`.

**Multiple intents per tick are fine.** They are all dispatched at the end of the tick. In mock mode they are applied to `SimulatedGame`; in replay mode they are recorded but not applied; in real SC2 mode they are sent to the game engine.

---

## Replacing a Plugin

To replace the existing `DroolsStrategyTask` with your own:

1. Create your class implementing `StrategyTask` with `@ApplicationScoped @CaseType("starcraft-game")`
2. Delete the existing implementation or mark it `@Alternative`, as `BasicScoutingTask` is

All active plugins run, also two for the same seam. Strategies may coexist: the router keeps one selected at a time and the others stay inactive through `activateIf()`. For the other seams two active plugins would both queue intents.

---

## Testing a Plugin

Use `MutableMapCaseContext` (in quarkmind-core) to build a context without CDI:

```java
class MyStrategyTaskTest {

    IntentQueue intentQueue;
    MyStrategyTask task;

    @BeforeEach
    void setUp() {
        intentQueue = new IntentQueue();
        task = new MyStrategyTask(intentQueue);
    }

    private CaseContext ctx(Map<String, Object> data) {
        return new MutableMapCaseContext(data);
    }

    @Test
    void doesNotActivateWhenReadyAbsent() {
        // requires() declares READY — the engine skips execute() when the key is absent.
        // Test that requires() declares the key, not that activateIf() checks it.
        assertThat(task.requires()).contains(QuarkMindCaseFile.READY);
    }

    @Test
    void buildsGatewayWhenReady() {
        CaseContext context = ctx(Map.of(
            QuarkMindCaseFile.MINERALS,     200,
            QuarkMindCaseFile.WORKERS,      List.of(probe("p-0")),
            QuarkMindCaseFile.MY_BUILDINGS, List.of(nexus(), completePylon()),
            QuarkMindCaseFile.READY,        Boolean.TRUE
        ));

        task.execute(context);

        assertThat(intentQueue.pending())
            .anyMatch(i -> i instanceof BuildIntent bi && bi.buildingType() == BuildingType.GATEWAY);
    }
}
```

See `EarlyPressureStrategyTaskMigrationTest` and `BasicEconomicsTaskTest` for full examples.

**Never use `@QuarkusTest` for unit tests that don't need CDI** — the boot cost is significant. Use `@QuarkusTest` only when you need the full CDI context (e.g., testing REST endpoints or the full pipeline).

---

## Domain Model Reference

### UnitType and BuildingType

Enums in `io.quarkmind.domain` with the units and buildings of all three races, plus `UNKNOWN`. Costs, train times, ranges and footprints are in `SC2Data`.

### Unit record

```java
record Unit(String tag, UnitType type, Point2d position,
            int health, int maxHealth, int shields, int maxShields,
            int weaponCooldownTicks, int blinkCooldownTicks) {}
```

### Building record

```java
record Building(String tag, BuildingType type, Point2d position,
                int health, int maxHealth, boolean isComplete) {}
```

`isComplete` is `false` while a building is under construction. Most plugins should check this before using a building (e.g., `b.isComplete()` before training from a Gateway).

---

## Execution Order

All plugins run one after another in the same tick. `QuarkMindCaseHub` sorts them by the prefix of `getId()`:

`scouting.` → `strategy-routing.` → `strategy.` → `tactics.` → `economics.` → `summarisation.` → everything else

A plugin sees the keys written by the plugins before it. `requires()` does not change the order; it only skips a plugin whose keys are missing. Do not write to a key that another plugin also writes in the same tick.

If a plugin throws, the error is logged and the rest of the chain still runs.

Intents queued by multiple plugins in the same tick are all dispatched together at the end of the tick.

---

## Resource Double-Spend

Two plugins can both queue intents that spend the same minerals in one tick (e.g., `FlowEconomicsTask` queues a Pylon and `DroolsStrategyTask` queues a Gateway in the same tick when minerals are just enough for one).

Spend from the shared `ResourceBudget` instead of checking `MINERALS`: read `RESOURCE_BUDGET` from the context and use its spend methods. It starts each tick with the current minerals and gas, and plugins that use it cannot spend the same minerals twice. `FlowEconomicsTask` gets a copy, because its flow runs one tick later, so it can still overlap with the others.

In mock mode, `SimulatedGame` does not enforce mineral costs — all intents are applied. In real SC2 mode, the game engine rejects commands it cannot honour.
