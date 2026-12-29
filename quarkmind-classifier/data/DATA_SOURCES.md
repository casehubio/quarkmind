# SC2 Replay Data Sources

## Active Sources (data acquired)

### SC2EGSet (71 tournaments)
- **Location:** `data/sc2egset/` (71 ZIPs; 75 tournament dirs after Spawning Tool additions, which hold no NPZ today; the 26 `blizzard_ladder_*` dirs beside them do)
- **Format:** Pre-processed JSON inside nested ZIPs
- **Pipeline:** `prepare_real_data.py`
- **Size:** ~17,930 replays
- **Acquired:** 2026-09-23 (issue #306)

### Spawning Tool Packs (6 of 6 tournaments)
- **Location:** `data/replay_packs/` (one folder per tournament, most also as ZIP)
- **Downloaded:** 2025_DreamHack_Dallas (64), 2025_Esports_World_Cup (113), 2025_FEL_Cracow (77), 2025_HomeStory_Cup_XXVII (61), 2026_HomeStory_Cup_XXVIII (88), 2026_HomeStory_Cup_XXIX (54 of about 160). Also in this folder, from SC2ReSet: 2018_IEM_PyeongChang (62), 2020_ASUS_ROG_Online (107)
- **Format:** Raw .SC2Replay files in ZIPs or folders
- **Pipeline:** `prepare_replay_pack.py`
- **Acquired:** 2026-09-25 (issue #312)

### AI Arena Bot Replays (29 Protoss games)
- **Location:** `quarkmind-sc2/replays/aiarena_protoss/`
- **Format:** Raw .SC2Replay files
- **Used by:** Java calibration tests only (not in Python training pipeline)

### Blizzard Ladder Packs
- **Location:** `data/replay_packs/blizzard_ladder/`, versions 4.9.1, 4.9.2, 4.9.3 and 4.10.1. Reconstituted JSON is kept for 4.9.3 and 4.10.1; 4.9.1 and 4.9.2 were processed in chunks, whose JSON is deleted after each chunk
- **What:** Anonymous 1v1 ladder replays: 641,922 (4.9.1), 928,214 (4.9.2), 148,640 (4.9.3), 2,837 (4.10.1)
- **API:** `download_replays.py` from [s2client-proto](https://github.com/Blizzard/s2client-proto/tree/master/samples/replay-api)
- **Auth:** Blizzard Developer Portal account — register at [dev.battle.net](https://dev.battle.net)
- **Credentials:** Client key + secret from "My Account" page
- **Command:** `python download_replays.py --key=<key> --secret=<secret> --version=<version> --replays_dir=<dir> --extract`
- **EULA:** Files password-protected with `iagreetotheeula`
- **Version list:** `s2client-proto/buildinfo/versions.json`
- **Pipeline:** `batch_reconstitute.py`: the Java test `ReconstitutionExportTest` writes JSON, `prepare_replay_pack.py --format json` makes NPZ of it
- **Why:** Ladder games have far more cheese/rush/all-in strategies than tournament data

## Pending Sources (APIs documented, not yet accessed)

### SC2ReplayStats (4.4M replays in 2020)
- **What:** Community-uploaded ladder replays with stats
- **API:** [api.sc2replaystats.com/docs](https://api.sc2replaystats.com/docs/index.html)
- **Auth:** Account + API key (Elite membership for filtered search)
- **Bulk tool:** [sc2-rsu](https://github.com/AlbinoGeek/sc2-rsu)
- **Pipeline:** `prepare_replay_pack.py`
- **Why:** Massive volume, filterable by matchup and game length

### AI Arena Data API (bulk bot replays)
- **What:** Bot vs bot replays from the SC2 AI ladder
- **API:** `https://aiarena.net/api/match-participations/?bot=<BOT_ID>`
- **Auth:** Token from [aiarena.net/profile/token/](https://aiarena.net/profile/token/)
- **Example:** See `aiarena.net/wiki/data-api/` for Python bulk download script
- **Pipeline:** `prepare_replay_pack.py`
- **Why:** Bots play unconventional strategies; good for rare archetypes

## Data Retention Policy

**Keep all copies of all datasets.** Never delete raw replay files or extracted NPZ data.
Source data in `data/replay_packs/` and `data/sc2egset/` is irreplaceable.
Processed data in `data/sc2egset/<tournament>/` and `data/combined/` can be regenerated.
