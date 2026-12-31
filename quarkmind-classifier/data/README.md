# Strategy Classifier Training Data

This directory is gitignored — data files are not committed to the repository.
Publishing training data and models to GitHub Releases was planned (#209); the only release (v0.3) holds no files, so the data exists on disk only. Counts and sources: `DATA_SOURCES.md`.

## Data Retention Policy

**Raw downloads are permanent. Never delete them.**

Raw data lives in source-specific subdirectories and must be retained across
reprocessing runs. Processed NPZ files are derived — they can always be
regenerated from the raw data by re-running the adapters.

| Type | Location | Retention |
|------|----------|-----------|
| Raw downloads | `sc2egset/*.zip`, `replay_packs/`, `spawningtool/replays/`, `msc/parsed_replays/` | **Permanent** — never delete |
| Per-source NPZ | `sc2egset/*.npz`, `spawningtool/*.npz`, `msc/*.npz` | Derived — regenerable from raw |
| Combined NPZ | `combined/*.npz` | Derived — regenerable from per-source |
| Extracted replays | `spawningtool/replays/extracted/` | Derived — regenerable from ZIPs |

When reprocessing (e.g. after fixing labels or adding features), the adapters
overwrite per-source NPZ files. This is safe because the raw data is untouched.

## Data Sources

| Source | Raw Location | Status | Notes |
|--------|-------------|--------|-------|
| SC2EGSet | `sc2egset/*.zip` | **Complete** — 71 tournament ZIPs downloaded | From [Zenodo](https://zenodo.org/records/14963484) |
| MSC | `msc/parsed_replays/` | **Not on disk** (2026-12-29) | Can be downloaded with `download_msc.py` |
| Spawning Tool | `replay_packs/` | The three HomeStory Cups (XXVII, XXVIII, XXIX) in part, folder by folder in `quarkmind-sc2/replays/replay-index.md`; the others not counted | 6 tournament replay packs |
| Blizzard ladder | `replay_packs/blizzard_ladder/` | 4.9.1, 4.9.2, 4.9.3, 4.10.1 | The largest source, see `DATA_SOURCES.md` |

## Processing Pipeline

This is the older multi-class pipeline. The game uses 23 binary detectors: `batch_reconstitute`, then `merge_training_data`, then `train_binary` (ADR-0010).

```
Raw data → per-source adapter → per-source NPZ → normalize.py → combined NPZ → run_pipeline.py
```

### Per-Source Adapters

| Source | Adapter | Features | Upgrades | Labels |
|--------|---------|----------|----------|--------|
| SC2EGSet | `prepare_real_data.py --zips <paths>` | Player + Opponent | Yes (82 tracked) | Fixed (MACRO_ECONOMY fallback) |
| MSC | `ingest_msc.py` | Player only | No | Fixed |
| Spawning Tool | `ingest_spawningtool.py --dir <path>` | Player + Opponent | Player only | Fixed |

### Feature Vector

409 features per temporal window = 2 x 204 (per player) + 1 (has_vision flag)

Per player: 53 buildings + 56 units + 13 economy stats + 82 upgrades = 204 (`N_FEATURES_PER_PLAYER` in `src/sc2egset_extractor.py`)

### Processed Data

| Directory | Contents |
|-----------|----------|
| `sc2egset/<tournament>/` | Per-tournament NPZ (unnormalized, pre-consolidation labels). Empty today |
| `sc2egset/blizzard_ladder_*/` | NPZ per chunk of ladder replays, from `batch_reconstitute` |
| `msc/` | Per-source NPZ. Not on disk today |
| `spawningtool/` | Per-source NPZ. Empty today; the raw packs are in `replay_packs/` |
| `combined/` | Merged, normalized, consolidated NPZ + `classes.json` + `norm_stats.npz` |
| `synthetic/` | Legacy synthetic data (superseded by real data). Not on disk today |

Per-tournament layout: `sc2egset/<tournament_name>/vs_terran/train.npz` etc.
Resume support: `prepare_real_data.py` skips ZIPs whose tournament directory
already exists. The directories exist but are empty (2026-12-29), so without
`--force` it skips all 71 ZIPs and produces nothing.

### SC2EGSet Download Status

All 71 tournament ZIPs downloaded in `sc2egset/` (12.5 GB).

To process all ZIPs (resumes from where it left off; add `--force` while the directories are there but empty):
```bash
# Process ZIPs one at a time into per-tournament dirs (OOM-safe, resumable)
python3 -m src.prepare_real_data --zips data/sc2egset/*.zip   # run in quarkmind-classifier/

# Re-normalize across all sources
python3 -m src.normalize --sources sc2egset spawningtool msc --min-samples 350
```

## Accuracy of the Old Multi-Class Model (2026-08-21), replaced by binary detectors (ADR-0010)

| Matchup | Top-1 | Target | Classes |
|---------|-------|--------|---------|
| vs_terran | 55.3% | 65% | RUSH, BANSHEE_HARASS, MECH_PUSH, BIO_TIMING |
| vs_zerg | 66.5% | 65% | RUSH, ROACH_RUSH, LING_BANE, MACRO_ECONOMY |
| vs_protoss | ~72% | 65% | 8 classes |
