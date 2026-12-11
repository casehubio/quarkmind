# io.quarkmind.agency.chat.AttentionClassifier

**Package:** `io.quarkmind.agency.chat`

**Kind:** `class`

## Constructors

### `private AttentionClassifier()`

## Methods

### `public static java.util.List<io.quarkmind.agency.chat.ClassifiedMessage> classify(java.util.List<ReceivedMessage> messages, io.quarkmind.agency.chat.BotIdentityDetector detector, java.util.Set<java.lang.String> participatedThreadIds)`

#### Parameters

- `messages` (`java.util.List<ReceivedMessage>`)
- `detector` (`io.quarkmind.agency.chat.BotIdentityDetector`)
- `participatedThreadIds` (`java.util.Set<java.lang.String>`)

### `private static io.quarkmind.agency.chat.AttentionPriority priorityOf(ReceivedMessage msg, io.quarkmind.agency.chat.BotIdentityDetector detector, java.util.Set<java.lang.String> participatedThreadIds)`

#### Parameters

- `msg` (`ReceivedMessage`)
- `detector` (`io.quarkmind.agency.chat.BotIdentityDetector`)
- `participatedThreadIds` (`java.util.Set<java.lang.String>`)
