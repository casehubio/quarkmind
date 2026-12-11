# io.quarkmind.agency.chat.ChatDeltaReport

**Package:** `io.quarkmind.agency.chat`

**Kind:** `record`

## Fields

### `channelThreads` (`java.util.Map<java.lang.String,java.util.List<io.quarkmind.agency.chat.ConversationThread>>`)

## Record Components

### `channelThreads` (`java.util.Map<java.lang.String,java.util.List<io.quarkmind.agency.chat.ConversationThread>>`)

## Constructors

### `public ChatDeltaReport(java.util.Map<java.lang.String,java.util.List<io.quarkmind.agency.chat.ConversationThread>> channelThreads)`

#### Parameters

- `channelThreads` (`java.util.Map<java.lang.String,java.util.List<io.quarkmind.agency.chat.ConversationThread>>`)

## Methods

### `public java.util.Set<java.lang.String> allChannels()`

### `public static io.quarkmind.agency.chat.ChatDeltaReport build(java.util.Map<java.lang.String,java.util.List<ReceivedMessage>> channelDeltas, io.quarkmind.agency.chat.BotIdentityDetector detector, java.util.Set<java.lang.String> participatedThreadIds)`

#### Parameters

- `channelDeltas` (`java.util.Map<java.lang.String,java.util.List<ReceivedMessage>>`)
- `detector` (`io.quarkmind.agency.chat.BotIdentityDetector`)
- `participatedThreadIds` (`java.util.Set<java.lang.String>`)

### `public java.util.Map<java.lang.String,java.util.List<io.quarkmind.agency.chat.ConversationThread>> channelThreads()`

### `public java.util.List<io.quarkmind.agency.chat.ClassifiedMessage> directMessages()`

### `public final boolean equals(java.lang.Object o)`

#### Parameters

- `o` (`java.lang.Object`)

### `public final int hashCode()`

### `public java.util.List<io.quarkmind.agency.chat.ConversationThread> threads(java.lang.String channelId)`

#### Parameters

- `channelId` (`java.lang.String`)

### `public final java.lang.String toString()`

### `public int totalMessageCount()`
