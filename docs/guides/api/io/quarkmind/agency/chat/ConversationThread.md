# io.quarkmind.agency.chat.ConversationThread

**Package:** `io.quarkmind.agency.chat`

**Kind:** `record`

## Fields

### `highestPriority` (`io.quarkmind.agency.chat.AttentionPriority`)

### `isNew` (`boolean`)

### `messages` (`java.util.List<io.quarkmind.agency.chat.ClassifiedMessage>`)

### `threadId` (`java.lang.String`)

## Record Components

### `highestPriority` (`io.quarkmind.agency.chat.AttentionPriority`)

### `isNew` (`boolean`)

### `messages` (`java.util.List<io.quarkmind.agency.chat.ClassifiedMessage>`)

### `threadId` (`java.lang.String`)

## Constructors

### `public ConversationThread(java.lang.String threadId, java.util.List<io.quarkmind.agency.chat.ClassifiedMessage> messages, boolean isNew, io.quarkmind.agency.chat.AttentionPriority highestPriority)`

#### Parameters

- `threadId` (`java.lang.String`)
- `messages` (`java.util.List<io.quarkmind.agency.chat.ClassifiedMessage>`)
- `isNew` (`boolean`)
- `highestPriority` (`io.quarkmind.agency.chat.AttentionPriority`)

## Methods

### `public final boolean equals(java.lang.Object o)`

#### Parameters

- `o` (`java.lang.Object`)

### `public final int hashCode()`

### `public io.quarkmind.agency.chat.AttentionPriority highestPriority()`

### `public boolean isNew()`

### `public int messageCount()`

### `public java.util.List<io.quarkmind.agency.chat.ClassifiedMessage> messages()`

### `public java.lang.String threadId()`

### `public final java.lang.String toString()`
