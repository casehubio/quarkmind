# io.quarkmind.agency.schedule.OutputGovernor

**Package:** `io.quarkmind.agency.schedule`

**Kind:** `class`

## Fields

### `actionTimestamps` (`java.util.Deque<java.lang.Long>`)

### `maxPerWindow` (`int`)

### `minIntervalMs` (`long`)

### `windowMs` (`long`)

## Constructors

### `public OutputGovernor(long windowMs, long minIntervalMs, int maxPerWindow)`

#### Parameters

- `windowMs` (`long`)
- `minIntervalMs` (`long`)
- `maxPerWindow` (`int`)

## Methods

### `public boolean allow()`

### `private void pruneOld(long now)`

#### Parameters

- `now` (`long`)

### `public void recordAction()`
