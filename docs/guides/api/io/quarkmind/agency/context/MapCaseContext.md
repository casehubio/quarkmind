# io.quarkmind.agency.context.MapCaseContext

**Package:** `io.quarkmind.agency.context`

**Kind:** `class`

CaseContext backed by a Map&lt;String, Object&gt; snapshot.

<p>Used for pre-engine activation evaluation in PluginDispatchBroker — wraps the
immutable caseData map produced by GameStateTranslator without touching the database.
Also simplifies unit tests: `new MapCaseContext(Map.of(...))` gives a
lightweight read-only context without any database or repository setup.

<p>Only read operations are implemented; write operations throw
`UnsupportedOperationException`. activateIf() predicates must use only
`contains()` and `get()` from this context (or CDI singletons).

## Fields

### `data` (`java.util.Map<java.lang.String,java.lang.Object>`)

## Constructors

### `public MapCaseContext(java.util.Map<java.lang.String,java.lang.Object> data)`

#### Parameters

- `data` (`java.util.Map<java.lang.String,java.lang.Object>`)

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

### `public boolean compareAndSet(java.lang.String key, java.lang.Object expected, java.lang.Object nv)`

#### Parameters

- `key` (`java.lang.String`)
- `expected` (`java.lang.Object`)
- `nv` (`java.lang.Object`)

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
