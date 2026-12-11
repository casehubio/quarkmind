# io.quarkmind.agency.AgencyLoop

**Package:** `io.quarkmind.agency`

**Kind:** `interface`

Thin wrapper over CaseEngine — maps agency phases (perceive, need, goal,
plan, act, reflect) to CaseEngine TaskDefinitions internally.
World implementors see agency vocabulary, not engine internals.

## Methods

### `public abstract void tick(io.quarkmind.agency.AgencyContext context)`

#### Parameters

- `context` (`io.quarkmind.agency.AgencyContext`)
