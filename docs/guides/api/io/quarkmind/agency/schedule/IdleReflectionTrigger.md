# io.quarkmind.agency.schedule.IdleReflectionTrigger

**Package:** `io.quarkmind.agency.schedule`

**Kind:** `class`

## Fields

### `accumulatedImportance` (`double`)

### `idleHeartbeats` (`int`)

### `threshold` (`double`)

## Constructors

### `public IdleReflectionTrigger(double threshold, int idleHeartbeats)`

#### Parameters

- `threshold` (`double`)
- `idleHeartbeats` (`int`)

## Methods

### `public void accumulate(double importance)`

#### Parameters

- `importance` (`double`)

### `public void reset()`

### `public boolean shouldReflect(int consecutiveIdleTicks)`

#### Parameters

- `consecutiveIdleTicks` (`int`)
