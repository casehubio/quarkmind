---
id: PP-20261116-5f16ed
title: "OBSOLETE — resolved by PhysicsConfig @ConfigMapping (#683)"
type: rule
scope: repo
applies_to: "N/A — dual-path problem eliminated"
severity: info
refs:
  - quarkmind-sc2/src/main/java/io/quarkmind/sc2/emulated/PhysicsConfig.java
created: 2026-11-16
superseded: 2026-11-29
---

**OBSOLETE.** The dual-path problem this protocol guarded against no longer exists. `WorkerPhysicsConfig` (record with DEFAULT_* constants) and `WorkerPhysicsConfigProducer` (CDI @ConfigProperty defaults) have been replaced by a single `PhysicsConfig` @ConfigMapping interface (#683). The @WithDefault annotations on PhysicsConfig are the sole source of truth — Quarkus CDI and standalone unit tests (via PhysicsConfigLoader) read from the same interface. There is no second path that can drift.
