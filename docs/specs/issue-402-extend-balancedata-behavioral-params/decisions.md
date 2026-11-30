## D1: BalanceData approach

**Choice:** Write BalanceData fresh against current SC2Data, using the design pattern from issue-365 as reference (sparse overlay, getOrDefault fallbacks, per-patch JSON delta chaining)
**Alternatives:**
- Cherry-pick from issue-365 — almost clean but content is stale (old SC2Data signatures, outdated JSON values)
- Extend PhysicsConfig instead — wrong abstraction (PhysicsConfig is empirical calibration, not Blizzard balance values)
**Rationale:** The old branch's implementation references stale APIs and data. The design pattern is sound and reusable, the implementation needs rewriting against current SC2Data.
**Trade-offs:** More upfront work than cherry-pick, but avoids cascading stale-data bugs
**Sources:** issue-365 BalanceData.java (303 lines), v4_9_3.json baseline, SC2Data.java (1454 lines)
**Exploration:** quick
**Status:** captured

## D2: Economy lifecycle ownership

**Choice:** Move MULE/Chrono/Energy/Larva constants from PhysicsConfig to BalanceData
**Alternatives:**
- Keep in PhysicsConfig — wrong boundary (these are Blizzard balance values that have changed between patches)
- Both sources with BalanceData authoritative — unnecessary indirection
**Rationale:** MULE lifetime, Chrono duration, energy costs are Blizzard data-editor values changed in past patches (e.g. MULE lifetime changed in 4.7.1, Chrono reworked multiple times). PhysicsConfig should contain only empirically calibrated simulation parameters.
**Trade-offs:** PhysicsConfig shrinks (Mule/Chrono/Energy/Zerg sections removed), consumers need to reference BalanceData instead
**Sources:** PhysicsConfig.java, SC2Data.java lines 64-98
**Exploration:** quick
**Status:** captured

## D3: Scope

**Choice:** Full #402 — economy lifecycle + upgrades + combat stats + existing 10 categories
**Alternatives:**
- Tier 1+2 only (economy + upgrades) — leaves combat for follow-up
- Merge only — defers extension
**Rationale:** User chose full scope. Combat stats have many placeholder values but externalizing them documents the gap and enables future calibration without code changes.
**Trade-offs:** Large scope (L/Med). Placeholder combat values will be in JSON as-is — documented as uncalibrated.
**Sources:** SC2Data.java UNIT_COMBAT_STATS (lines 1105-1199), UPGRADE_TIMES (lines 333-429)
**Exploration:** quick
**Status:** captured
