---
id: PP-20261116-5f16ed
title: "PhysicsConfig: application.properties is authoritative; keep @WithDefault equal to it"
type: rule
scope: repo
applies_to: "Any change to a starcraft.physics.* value"
severity: important
refs:
  - quarkmind-sc2/src/main/java/io/quarkmind/sc2/emulated/PhysicsConfig.java
  - quarkmind-sc2/src/main/resources/application.properties
created: 2026-11-16
updated: 2026-12-13
---

The values in effect, for both the app and standalone tests, are the `starcraft.physics.*` keys in `quarkmind-sc2/src/main/resources/application.properties`. `@WithDefault` on `PhysicsConfig` is only a fallback. Change the property, and keep the annotation equal to it. Today four annotations differ (arrival threshold, post-pickup, deposit, approach animation; #864).

History: `WorkerPhysicsConfig` and `WorkerPhysicsConfigProducer`, which held two copies of every default, were replaced by the single `PhysicsConfig` mapping.
