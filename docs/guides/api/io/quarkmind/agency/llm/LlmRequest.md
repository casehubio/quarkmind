# io.quarkmind.agency.llm.LlmRequest

**Package:** `io.quarkmind.agency.llm`

**Kind:** `record`

## Fields

### `metadata` (`java.util.Map<java.lang.String,java.lang.Object>`)

### `priority` (`io.quarkmind.agency.llm.LlmPriority`)

### `prompt` (`java.lang.String`)

### `responseHandler` (`java.util.function.Consumer<java.lang.String>`)

## Record Components

### `metadata` (`java.util.Map<java.lang.String,java.lang.Object>`)

### `priority` (`io.quarkmind.agency.llm.LlmPriority`)

### `prompt` (`java.lang.String`)

### `responseHandler` (`java.util.function.Consumer<java.lang.String>`)

## Constructors

### `public LlmRequest(java.lang.String prompt, io.quarkmind.agency.llm.LlmPriority priority, java.util.Map<java.lang.String,java.lang.Object> metadata)`

#### Parameters

- `prompt` (`java.lang.String`)
- `priority` (`io.quarkmind.agency.llm.LlmPriority`)
- `metadata` (`java.util.Map<java.lang.String,java.lang.Object>`)

### `public LlmRequest(java.lang.String prompt, io.quarkmind.agency.llm.LlmPriority priority, java.util.Map<java.lang.String,java.lang.Object> metadata, java.util.function.Consumer<java.lang.String> responseHandler)`

#### Parameters

- `prompt` (`java.lang.String`)
- `priority` (`io.quarkmind.agency.llm.LlmPriority`)
- `metadata` (`java.util.Map<java.lang.String,java.lang.Object>`)
- `responseHandler` (`java.util.function.Consumer<java.lang.String>`)

## Methods

### `public final boolean equals(java.lang.Object o)`

#### Parameters

- `o` (`java.lang.Object`)

### `public final int hashCode()`

### `public java.util.Map<java.lang.String,java.lang.Object> metadata()`

### `public io.quarkmind.agency.llm.LlmPriority priority()`

### `public java.lang.String prompt()`

### `public java.util.function.Consumer<java.lang.String> responseHandler()`

### `public final java.lang.String toString()`
