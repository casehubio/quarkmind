# io.quarkmind.agency.task.TaskDefinition

**Package:** `io.quarkmind.agency.task`

**Kind:** `interface`

QuarkMind's plugin contract for casehub-engine API.

<p>Each plugin seam interface (`StrategyTask`, `EconomicsTask`, etc.) extends
this interface. Implementations provide `.execute(CaseContext)`, activation gates,
and key declarations.

<p>Refs #193

## Methods

### `public default java.util.function.Predicate<CaseContext> activateIf()`

Additional activation gate beyond key presence. Evaluated after `.requires()`.

### `public abstract void execute(CaseContext ctx)`

#### Parameters

- `ctx` (`CaseContext`)

### `public abstract java.lang.String getId()`

### `public abstract java.lang.String getName()`

### `public default java.util.Set<java.lang.String> produces()`

Keys this plugin writes to the context. Documentation only — not enforced.

### `public default java.util.Set<java.lang.String> requires()`

Entry keys that must be present in the context before this plugin activates.

### `public default boolean testActivation(CaseContext ctx)`

Evaluates the full activation contract against a `CaseContext`.

<p>Checks `.requires()` key-presence first, then `.activateIf()` extra gates.
Used by PluginDispatchBroker for pre-engine activation evaluation.

#### Parameters

- `ctx` (`CaseContext`)
