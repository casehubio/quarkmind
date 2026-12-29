---
id: PP-20260609-38a43e
title: "Kill stale SC2 processes before starting %sc2 profile work"
type: rule
scope: repo
applies_to: "Any session using mvn quarkus:dev -Dquarkus.profile=sc2"
severity: important
refs:
  - quarkmind-sc2/src/main/java/io/quarkmind/sc2/real/RealSC2Engine.java
violation_hint: "The log says '[SC2] Port already open — SC2 is running, skipping launch' although you started no SC2"
created: 2026-06-09
---

SC2 in API mode (`-listen -port 8168`) holds its port until the OS reclaims it — it does not
self-terminate on client disconnect. A stale SC2 from a previous session occupies port 8168;
`QuarkusSC2Transport.launchSC2()` then finds the port open, launches nothing and connects to the
old process, with whatever state and start options that one has. Before running
`mvn quarkus:dev -Dquarkus.profile=sc2`, always run `pkill -9 SC2` to clear any lingering process.
(Until #185 ocraft launched SC2, and the second process died on the port conflict.)
