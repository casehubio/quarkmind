# io.quarkmind.agency.needs.NeedState

**Package:** `io.quarkmind.agency.needs`

**Kind:** `class`

## Fields

### `MAX` (`double`)

### `MIN` (`double`)

### `levels` (`java.util.Map<java.lang.String,java.lang.Double>`)

## Constructors

### `public NeedState()`

## Methods

### `private double clamp(double value)`

#### Parameters

- `value` (`double`)

### `public void decay(java.lang.String need, double rate)`

#### Parameters

- `need` (`java.lang.String`)
- `rate` (`double`)

### `public double get(java.lang.String need)`

#### Parameters

- `need` (`java.lang.String`)

### `public void satisfy(java.lang.String need, double amount)`

#### Parameters

- `need` (`java.lang.String`)
- `amount` (`double`)

### `public void set(java.lang.String need, double value)`

#### Parameters

- `need` (`java.lang.String`)
- `value` (`double`)
