# io.quarkmind.agency.context.MutableMapCaseContext

**Package:** `io.quarkmind.agency.context`

**Kind:** `class`

Mutable CaseContext backed by a `Map<String, Object>` — writable counterpart of
`MapCaseContext`.

<p>Used by `TickOrchestratorWorker` to provide a live context that plugins can both
read (game state) and write (agent state) during sequential tick orchestration. Writes
go into the same backing map so that a later plugin in the chain can see keys set by an
earlier plugin.

<p>Tracks all mutations (keys set during execution) separately, so the orchestrator can
return only the delta as the `WorkerResult` output — the engine then applies these
mutations to the real CaseContext.

<p>Public so that integration tests in other packages (e.g. `io.quarkmind.plugin`)
can construct a writable context for `execute(CaseContext)` calls.
Use `MapCaseContext` for read-only snapshot needs (activation checks).

## Fields

### `data` (`java.util.Map<java.lang.String,java.lang.Object>`)

### `mutations` (`java.util.Map<java.lang.String,java.lang.Object>`)

## Constructors

### `public MutableMapCaseContext(java.util.Map<java.lang.String,java.lang.Object> initial)`

#### Parameters

- `initial` (`java.util.Map<java.lang.String,java.lang.Object>`)

## Methods

### `public java.util.Optional<JsonNode> applyAndDiff(java.lang.String path, java.lang.Object v)`

#### Parameters

- `path` (`java.lang.String`)
- `v` (`java.lang.Object`)

### `public void applyDiff(JsonNode diff)`

#### Parameters

- `diff` (`JsonNode`)

### `public JsonNode asJsonNode()`

### `public CaseContext clear()`

### `public boolean compareAndSet(java.lang.String key, java.lang.Object expected, java.lang.Object newValue)`

#### Parameters

- `key` (`java.lang.String`)
- `expected` (`java.lang.Object`)
- `newValue` (`java.lang.Object`)

### `public java.lang.Object computeIfAbsent(java.lang.String key, java.util.function.Function<java.lang.String,java.lang.Object> f)`

#### Parameters

- `key` (`java.lang.String`)
- `f` (`java.util.function.Function<java.lang.String,java.lang.Object>`)

### `public boolean contains(java.lang.String key)`

#### Parameters

- `key` (`java.lang.String`)

### `public JsonNode diff(CaseContext other)`

#### Parameters

- `other` (`CaseContext`)

### `public java.lang.Object get(java.lang.String key)`

#### Parameters

- `key` (`java.lang.String`)

### `public java.util.Map<java.lang.String,java.lang.Object> getAll(java.lang.String[] keys)`

#### Parameters

- `keys` (`java.lang.String[]`)

### `public T getAs(java.lang.String key, java.lang.Class<T> type)`

#### Parameters

- `key` (`java.lang.String`)
- `type` (`java.lang.Class<T>`)

### `public java.lang.Boolean getBoolean(java.lang.String key)`

#### Parameters

- `key` (`java.lang.String`)

### `public java.util.Map<java.lang.String,java.lang.Object> getData()`

### `public java.lang.Double getDouble(java.lang.String key)`

#### Parameters

- `key` (`java.lang.String`)

### `public java.lang.Integer getInt(java.lang.String key)`

#### Parameters

- `key` (`java.lang.String`)

### `public java.util.Set<java.lang.String> getKeys()`

### `public java.util.List<T> getList(java.lang.String key, java.lang.Class<T> elementType)`

#### Parameters

- `key` (`java.lang.String`)
- `elementType` (`java.lang.Class<T>`)

### `public java.lang.Long getLong(java.lang.String key)`

#### Parameters

- `key` (`java.lang.String`)

### `public T getOrDefault(java.lang.String key, T defaultValue)`

#### Parameters

- `key` (`java.lang.String`)
- `defaultValue` (`T`)

### `public java.lang.Object getPath(java.lang.String path)`

#### Parameters

- `path` (`java.lang.String`)

### `public java.lang.String getPathAsString(java.lang.String path)`

#### Parameters

- `path` (`java.lang.String`)

### `public java.lang.String getString(java.lang.String key)`

#### Parameters

- `key` (`java.lang.String`)

### `public long getVersion()`

### `public boolean isEmpty()`

### `public ReadableLayer layer(java.lang.String name)`

#### Parameters

- `name` (`java.lang.String`)

### `public CaseContext merge(CaseContext other)`

#### Parameters

- `other` (`CaseContext`)

### `public java.util.Map<java.lang.String,java.lang.Object> mutations()`

Returns all keys set during execution (the delta).

### `public java.lang.Object putIfAbsent(java.lang.String key, java.lang.Object value)`

#### Parameters

- `key` (`java.lang.String`)
- `value` (`java.lang.Object`)

### `public CaseContext remove(java.lang.String key)`

#### Parameters

- `key` (`java.lang.String`)

### `public CaseContext set(java.lang.String key, java.lang.Object value)`

#### Parameters

- `key` (`java.lang.String`)
- `value` (`java.lang.Object`)

### `public CaseContext setAll(java.util.Map<java.lang.String,java.lang.Object> values)`

#### Parameters

- `values` (`java.util.Map<java.lang.String,java.lang.Object>`)

### `public CaseContext setPath(java.lang.String path, java.lang.Object value)`

#### Parameters

- `path` (`java.lang.String`)
- `value` (`java.lang.Object`)

### `public int size()`

### `public CaseContext snapshot()`

### `public CaseContext update(java.lang.String key, java.util.function.Function<java.lang.Object,java.lang.Object> fn)`

#### Parameters

- `key` (`java.lang.String`)
- `fn` (`java.util.function.Function<java.lang.Object,java.lang.Object>`)
