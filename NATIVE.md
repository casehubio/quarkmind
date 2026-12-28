# Native Quarkus Compatibility Tracker

Status: JVM mode only (Phase 0)

## Dependencies

| Dependency | Version | Native Status | Notes |
|---|---|---|---|
| quarkus-rest | 3.39.3 | ✅ Supported | |
| quarkus-rest-jackson | 3.39.3 | ✅ Supported | |
| quarkus-scheduler | 3.39.3 | ✅ Supported | |
| casehub-engine | 0.4-SNAPSHOT | 🔲 Not verified | Verify before native build |
| ocraft-s2client-bot | — | ✅ Removed (#185) | Replaced by QuarkusSC2Transport; no longer a dependency |
| ocraft-s2client-api | — | ✅ Removed (#185) | Was the Vert.x 3.x transport layer (5 classes bytecode-patched); fully removed |
| ocraft-s2client-protocol | 0.4.21 | ✅ No transport code | protobuf-java + jackson only; no Vert.x, no RxJava2 |
| drools-goap-tactics | — | ✅ Native-safe | Pure Java A* planner; no new dependency introduced. The planner itself is plain Java. The Drools rules it uses have the problem described in the next row. |
| drools-cep-scouting | — | ✅ Native-safe | Rule unit model with DataStore accumulation. Since #383 the Drools Quarkus extension is not used: `RuleUnitProducer` builds the rule units when the application runs, with `drools-wiring-dynamic`. A native build needs another way. |
| commons-compress | 1.28.0 | 🔲 Not verified | Used only in `IEM10JsonSimulatedGame.enumerate()` for BZip2 outer ZIP reading. Confined to `sc2/mock/`. No bundled GraalVM metadata — would need manual reflection config if native build is attempted. |
| jts-core | 1.19.0 | 🔲 Not verified | NavMesh triangulation (`NavMeshBuilder`) |
| casehub-neocortex-inference-runtime | 0.4-SNAPSHOT | 🔲 Not verified | ONNX Runtime JNI bridge. `BinaryDetectorRunner` loads 23 ONNX models from the folder in `quarkmind.detector.models-dir`. Only when that setting is empty does it look on the classpath. Native image needs `quarkus.native.resources.includes=models/detectors/**` and ONNX Runtime native libs. |

## Rules (enforce these always)
- No dynamic class loading or runtime code generation
- All CDI injection via constructor or field — no programmatic Arc.container() lookups
- Reflection usages → register in src/main/resources/reflection-config.json
- No raw use of Class.forName()

## Known Issues
Drools rule units are compiled when the application runs (#383).
