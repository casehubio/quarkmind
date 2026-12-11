# io.quarkmind.agency.chat.ChatObservationRenderer

**Package:** `io.quarkmind.agency.chat`

**Kind:** `class`

## Fields

### `ambientVerbatimThreshold` (`int`)

## Constructors

### `public ChatObservationRenderer(int ambientVerbatimThreshold)`

#### Parameters

- `ambientVerbatimThreshold` (`int`)

## Methods

### `private void renderAmbient(java.util.List<io.quarkmind.agency.chat.ClassifiedMessage> messages, java.lang.StringBuilder sb)`

#### Parameters

- `messages` (`java.util.List<io.quarkmind.agency.chat.ClassifiedMessage>`)
- `sb` (`java.lang.StringBuilder`)

### `public java.lang.String renderDelta(io.quarkmind.agency.chat.ChatDeltaReport report)`

#### Parameters

- `report` (`io.quarkmind.agency.chat.ChatDeltaReport`)

### `private void renderVerbatim(java.util.List<io.quarkmind.agency.chat.ClassifiedMessage> messages, java.lang.StringBuilder sb)`

#### Parameters

- `messages` (`java.util.List<io.quarkmind.agency.chat.ClassifiedMessage>`)
- `sb` (`java.lang.StringBuilder`)
