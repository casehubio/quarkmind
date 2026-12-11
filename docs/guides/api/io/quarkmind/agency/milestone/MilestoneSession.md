# io.quarkmind.agency.milestone.MilestoneSession

**Package:** `io.quarkmind.agency.milestone`

**Kind:** `class`

## Fields

### `entryIds` (`java.util.Map<java.lang.String,java.util.UUID>`)

### `firedMilestones` (`java.util.Set<java.lang.String>`)

## Constructors

### `public MilestoneSession()`

## Methods

### `public java.util.Optional<java.util.UUID> entryId(java.lang.String strategyId)`

#### Parameters

- `strategyId` (`java.lang.String`)

### `public boolean hasFired(java.lang.String milestoneId)`

#### Parameters

- `milestoneId` (`java.lang.String`)

### `public void markFired(java.lang.String milestoneId)`

#### Parameters

- `milestoneId` (`java.lang.String`)

### `public void reset()`

### `public void setEntryId(java.lang.String strategyId, java.util.UUID id)`

#### Parameters

- `strategyId` (`java.lang.String`)
- `id` (`java.util.UUID`)
