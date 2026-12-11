# io.quarkmind.agency.AgencyContext

**Package:** `io.quarkmind.agency`

**Kind:** `class`

## Fields

### `needState` (`io.quarkmind.agency.needs.NeedState`)

### `state` (`java.util.Map<java.lang.String,java.lang.Object>`)

### `tick` (`long`)

## Constructors

### `public AgencyContext(io.quarkmind.agency.needs.NeedState needState)`

#### Parameters

- `needState` (`io.quarkmind.agency.needs.NeedState`)

## Methods

### `public boolean contains(java.lang.String key)`

#### Parameters

- `key` (`java.lang.String`)

### `public java.lang.Object get(java.lang.String key)`

#### Parameters

- `key` (`java.lang.String`)

### `public T getAs(java.lang.String key, java.lang.Class<T> type)`

#### Parameters

- `key` (`java.lang.String`)
- `type` (`java.lang.Class<T>`)

### `public io.quarkmind.agency.needs.NeedState needState()`

### `public void put(java.lang.String key, java.lang.Object value)`

#### Parameters

- `key` (`java.lang.String`)
- `value` (`java.lang.Object`)

### `public void setTick(long tick)`

#### Parameters

- `tick` (`long`)

### `public long tick()`
