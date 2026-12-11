# io.quarkmind.agency.personality.ProactiveDecisionGate

**Package:** `io.quarkmind.agency.personality`

**Kind:** `class`

## Fields

### `maxChannelActivity` (`int`)

### `minTimeSinceLastPostMs` (`long`)

## Constructors

### `public ProactiveDecisionGate(long minTimeSinceLastPostMs, int maxChannelActivity)`

#### Parameters

- `minTimeSinceLastPostMs` (`long`)
- `maxChannelActivity` (`int`)

## Methods

### `public boolean shouldAct(long timeSinceLastPostMs, int recentChannelMessages, boolean othersTyping)`

#### Parameters

- `timeSinceLastPostMs` (`long`)
- `recentChannelMessages` (`int`)
- `othersTyping` (`boolean`)
