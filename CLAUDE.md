# CLAUDE.md

**Name:** casehub-quarkmind


## CaseHub Platform Context

This repo is one of 31 in the CaseHub platform — a multi-repo Quarkus/Java
infrastructure stack for accountable multi-agent AI systems. You are working
in ONE repo. Other repos own adjacent capabilities. Before designing anything,
check what already exists and where boundaries are.

**Pre-release discipline:**
- Best design is paramount — APIs can change across repos. No backward compatibility constraints.
- Right work in the right repo. Check platform docs first: does this already exist? Is this the right owner?
- Check decisions against the platform for coherence. Don't reinvent what another repo provides.

**Documentation — read via parent, write locally:**

Read all docs — including this repo's — through parent:
- `../parent/docs/INDEX.md` — start here, links to every repo and topic
- `../parent/docs/brief/PLATFORM-BRIEF.md` — full capability catalog
- `../parent/docs/repos/<name>/` — any repo's guides via submodule
- GitHub fallback: `https://raw.githubusercontent.com/casehubio/parent/main/docs/`

Parent aggregates all 31 repos as submodules under `docs/repos/<name>/`.
That includes this repo — don't follow links back into your own repo
through parent; you're already here.

Parent is READ-ONLY. Never commit or write to parent.

Write guide updates to this repo's local copies:
- `docs/guides/consumer-guide.md`
- `docs/guides/contributor-guide.md`

CI syncs local guides into parent's copies automatically.

---

## Project Type

**Type:** java
**Stack:** Java 21 (on Java 26 JVM), Quarkus 3.39.3

---

## Work Tracking

**Issue tracking:** enabled
**Repository:** casehubio/quarkmind

All commits reference an issue — `Refs #N` or `Closes #N`. Before implementation,
check for an active issue. If none, run issue-workflow Phase 1 first.

---

## Documentation Index

| Topic | Document | Section |
|-------|----------|---------|
| Module structure | `docs/guides/contributor-guide.md` | §Module Structure |
| Agentic harness structure | `docs/guides/contributor-guide.md` | §Agentic Harness Structure |
| Plugin system internals | `docs/guides/contributor-guide.md` | §Plugin System Internals |
| Emulation engine | `docs/guides/contributor-guide.md` | §Emulation Engine |
| Replay infrastructure | `docs/guides/contributor-guide.md` | §Replay Infrastructure |
| Plugin seam interfaces | `docs/guides/consumer-guide.md` | §Plugin Seam Interfaces |
| SC2 engine seam | `docs/guides/consumer-guide.md` | §SC2 Engine Seam |
| CBR strategy routing | `docs/guides/consumer-guide.md` | §CBR Strategy Routing |
| Chat agency system | `docs/guides/consumer-guide.md` | §Chat Agency System |

---

## Build & Test

```bash
mvn install -DskipTests -q              # install all modules
mvn verify                               # full test suite
```

**Versions:** Quarkus `3.39.3`, casehub `0.4-SNAPSHOT`. Bump together across all repos.

**GitHub Packages:** `server-id: github` at `https://maven.pkg.github.com/casehubio/*`

**Use `mvn` not `./mvnw`** — wrapper not configured.

---

## Application Layer Rule

This is an application, not a framework. QuarkMind is a StarCraft II AI coaching
and strategy analysis platform. Domain-specific strategy classification, emulation,
and CBR belong here. Foundation primitives stay in the foundation.

---

## Critical Gotchas

These cause silent failures — read before making changes in the relevant area.

- **Emulation engine is compute-intensive.** `EmulatedSC2Server` runs full game simulation. Tests must set appropriate timeouts.
- **Plugin system uses sealed interfaces.** New plugin types require updating the sealed hierarchy in `api/`.

---

## IntelliJ MCP Tools

Two servers available: `mcp__intellij__*` and `mcp__intellij-index__*`. Prefer
IntelliJ over Bash for all code navigation. Check availability at session start.

---

## Writing Style Guide

Blog and diary entries: load `~/claude-workspace/writing-styles/blog-technical.md` before drafting.
