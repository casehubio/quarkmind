# SC2 LLM Edition — Design Notes

What would a StarCraft-class RTS look like if it was designed to stress modern AI — blending classical search with LLM-based reasoning — rather than human APM and attention?

SC2 was designed around human cognitive limitations: attention splitting, mechanical execution speed, build order memorization, macro consistency. AlphaStar solved those constraints through league self-play on SC2's exact physics. But AlphaStar is brittle — change one ability's radius and the entire policy breaks. It learned SC2's specific rules, not general tactical reasoning.

An AI-stress RTS would expose the difference between trained systems and adaptive learners. The emulator is the foundation: once it matches SC2 exactly, rule modifications become experiments that measure which architectures degrade gracefully vs which collapse.

---

## What SC2 Tests (and AI Handles Trivially)

| Human bottleneck | Why AI doesn't care |
|---|---|
| APM / mechanical execution | Infinite actions per second |
| Split attention across the map | Sees everything within vision simultaneously |
| Memorizing build orders | Perfect recall |
| Consistent macro (worker production, spending) | Never forgets |
| Reading unit compositions visually | Direct access to unit type data |

These constraints shaped SC2's design — control groups, autocast, rally points are all crutches for human limitations. An AI-stress game wouldn't need them.

---

## What Would Stress AI Instead

### Long-Horizon Compositional Plans

SC2 games resolve in 5–15 minutes. Decisions are mostly reactive: scout, identify threat, counter. An AI-stress game would have decisions at minute 2 that only pay off at minute 40, contingent on what the opponent did at minute 20. Current LLMs struggle with plans beyond 3–4 dependent steps. A game requiring 10+ sequential commitments, each contingent on observed opponent state, directly tests planning depth.

### Asymmetric Information with Deception

SC2's fog of war is binary — you see the building or you don't. An AI-stress game would have degrees of information: partial visibility, misleading signals, deliberate feints that cost resources. Optimal play isn't "scout and react" but "reason about what the opponent wants you to believe." LLMs are weak at adversarial theory of mind — this would expose it.

### Compositional Unit Abilities

SC2 units have 1–3 abilities each. What if units had 10–20 abilities that COMBINE — ability A on unit 1 enables ability B on unit 3, but only if unit 2 has already used ability C within range? The combinatorial explosion of tactical options is where classical search (AlphaStar's MCTS) falls over and where LLM-style conceptual reasoning ("create a containment zone using shield units to enable the artillery barrage") could shine.

### Natural Language Coordination

Multiple AI commanders controlling different parts of the army, communicating through natural language channels with bandwidth limits. "Hold the bridge" means something different depending on context — defending against air vs ground, buying time vs holding permanently. This directly stresses LLM capabilities that classical AI can't touch, and tests whether language-mediated coordination can outperform shared-state optimization.

### Emergent Physics Over Scripted Abilities

SC2 abilities are discrete: Storm does 80 damage over 4 seconds in a fixed radius. An AI-stress game would have continuous physics — fire spreads based on wind and terrain, structures deform under sustained pressure, terrain is destructible and affects line of sight dynamically. Classical AI can't efficiently search continuous physics spaces. Neural approaches learn heuristics but struggle with novel combinations. The sweet spot for LLM+classical hybrids.

### Economic Systems with Delayed Feedback

SC2's economy is simple: workers mine, minerals accumulate linearly. An AI-stress economy would have supply chains, market dynamics, resource transformation with variable yields, trade with opponents. Decisions have second and third-order effects that manifest minutes later. This is where LLM "reasoning about consequences" gets tested against classical optimization.

---

## The AlphaStar Brittleness Test

AlphaStar's league training produces policies tightly coupled to SC2's exact physics constants. The emulator enables a direct experiment:

1. Train an agent on exact SC2 physics (baseline)
2. Modify one rule (e.g., Stalker blink range ±20%, worker carry capacity ×2, new unit ability)
3. Measure performance degradation

A system that learned TACTICS (spatial reasoning, force concentration, economy management) would degrade gracefully — the concepts transfer even if the numbers change. A system that learned PATTERNS (specific build orders, timing attacks, micro sequences) would collapse.

This is the core research question: can we build agents that reason about tactical concepts rather than memorize optimal responses to specific game states?

---

## Implementation Path

**Phase 1: Exact SC2 emulator.** Match real SC2 physics at the per-loop fixed-point level. This is the current work — speed model, direction method, walk distances, contention rules. The emulator must be trustworthy before it can be a testbed.

**Phase 2: Rule modification framework.** Parameterize the physics constants and ability definitions so rules can be changed without code changes. The emulator already loads constants from config — extend this to cover abilities, unit stats, and interaction rules.

**Phase 3: Compositional abilities.** Add an ability system where unit abilities can reference and depend on other units' states. This is the first AI-specific extension — cheapest to implement, most directly diagnostic of LLM vs classical tradeoffs.

**Phase 4: Information asymmetry.** Add partial visibility, signal quality, and deception mechanics. This tests adversarial reasoning and theory of mind.

**Phase 5: Multi-agent coordination.** Split army control across multiple AI agents that communicate through constrained channels. Test whether natural language coordination can outperform direct state sharing.

---

## Why SC2 as the Foundation

Few real-time games match SC2's combination of:

- **Tactical depth** — hundreds of unique unit types with distinct abilities
- **Multi-scale decisions** — economy, army composition, positioning, unit micro
- **Continuous real-time action space** — not turn-based, not discrete
- **Deterministic simulation** — reproducible for training
- **Massive replay corpus** — millions of human games for pre-training
- **API access** — programmatic control via s2client-proto
- **Proven AI benchmark** — AlphaStar established the ceiling for classical approaches

Building on SC2's mechanical foundation means inheriting all of this. The LLM Edition adds complexity where classical AI is weak, not where it's already strong.
