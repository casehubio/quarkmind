#!/usr/bin/env python3
"""Extract deposit→pickup walk distances from like-for-like SC2 profiler recordings.

Written for #876. The figures it gave then came from recordings with a live enemy, which are no evidence (#899);
it refuses such a file now.

Usage:
    python3 extract-walk-distances.py noenemy/gather-16w-p0-long-top-a-run1.json
"""
import json
import math
import sys
from collections import defaultdict


def extract(path):
    d = json.load(open(path))
    if d.get("opponentRemoved") is not True:
        sys.exit(path + ": a live enemy, no evidence")
    obs = d["observations"]
    th = d.get("thPosition") or list(d["thPositions"].values())[0]
    patch_positions = {str(k): (v[0], v[1]) for k, v in d["patchPositions"].items()}
    patches_sorted = sorted(
        patch_positions.items(),
        key=lambda kv: math.dist(kv[1], (th[0], th[1])),
    )
    patch_index = {tag: i for i, (tag, _) in enumerate(patches_sorted)}

    workers = defaultdict(list)
    for o in obs:
        workers[o["tag"]].append(o)

    workers_by_loop = defaultdict(set)
    for o in obs:
        workers_by_loop[o["gameLoop"]].add(o["tag"])

    target_workers = d.get("targetWorkers", len(set(o["tag"] for o in obs)))

    def nearest_patch(x, y):
        best_tag, best_d = None, float("inf")
        for tag, pos in patch_positions.items():
            dd = math.dist((x, y), pos)
            if dd < best_d:
                best_d, best_tag = dd, tag
        return best_tag

    all_trips = []
    for wtag in sorted(workers.keys()):
        obs_list = sorted(workers[wtag], key=lambda o: o["gameLoop"])
        deposits, pickups = [], []
        for i in range(1, len(obs_list)):
            prev, curr = obs_list[i - 1], obs_list[i]
            if prev["carrying"] and not curr["carrying"]:
                deposits.append({"loop": curr["gameLoop"], "x": curr["x"], "y": curr["y"], "idx": i})
            elif not prev["carrying"] and curr["carrying"]:
                pickups.append({"loop": curr["gameLoop"], "x": curr["x"], "y": curr["y"], "idx": i})

        prev_patch = None
        for dep in deposits:
            wc = len(workers_by_loop.get(dep["loop"], set()))
            if wc != target_workers:
                continue
            pick = None
            for p in pickups:
                if p["loop"] > dep["loop"]:
                    pick = p
                    break
            if pick is None:
                continue
            if len(workers_by_loop.get(pick["loop"], set())) != target_workers:
                continue

            walked = sum(
                math.dist(
                    (obs_list[i]["x"], obs_list[i]["y"]),
                    (obs_list[i + 1]["x"], obs_list[i + 1]["y"]),
                )
                for i in range(dep["idx"], pick["idx"])
            )
            sl = math.dist((dep["x"], dep["y"]), (pick["x"], pick["y"]))
            ptag = nearest_patch(pick["x"], pick["y"])
            pidx = patch_index[ptag]
            rerouted = prev_patch is not None and ptag != prev_patch
            prev_patch = ptag
            all_trips.append({
                "worker": wtag,
                "patch_idx": pidx,
                "sl": sl,
                "walked": walked,
                "rerouted": rerouted,
                "dep_loop": dep["loop"],
            })

    all_trips.sort(key=lambda t: t["dep_loop"])
    steady = [t for t in all_trips if not t["rerouted"]]
    rerouted = [t for t in all_trips if t["rerouted"]]

    print(f"File: {path}")
    print(f"TH: ({th[0]}, {th[1]}), targetWorkers: {target_workers}")
    print(f"Loops with exactly {target_workers} workers: {sum(1 for v in workers_by_loop.values() if len(v) == target_workers)}")
    print()
    print(f"Total trips (deposit AND pickup at {target_workers}w): {len(all_trips)}")
    print(f"  Steady-state (no reroute): {len(steady)}")
    if steady:
        print(f"    SL mean:     {sum(t['sl'] for t in steady) / len(steady):.4f}")
        print(f"    Walked mean: {sum(t['walked'] for t in steady) / len(steady):.4f}")
    print(f"  Rerouted: {len(rerouted)}")
    if rerouted:
        print(f"    SL mean:     {sum(t['sl'] for t in rerouted) / len(rerouted):.4f}")
        print(f"    Walked mean: {sum(t['walked'] for t in rerouted) / len(rerouted):.4f}")
    print(f"  All trips:")
    print(f"    SL mean:     {sum(t['sl'] for t in all_trips) / len(all_trips):.4f}")
    print(f"    Walked mean: {sum(t['walked'] for t in all_trips) / len(all_trips):.4f}")

    print(f"\nPer-patch (steady-state only):")
    print(f"  {'Patch':>5} | {'n':>3} | {'SL mean':>8} | {'Walked':>8}")
    print(f"  {'-' * 35}")
    for i in range(len(patches_sorted)):
        pts = [t for t in steady if t["patch_idx"] == i]
        if pts:
            print(f"  p{i:>3} | {len(pts):3d} | {sum(t['sl'] for t in pts) / len(pts):8.4f} | {sum(t['walked'] for t in pts) / len(pts):8.4f}")
        else:
            print(f"  p{i:>3} |   0 |      --- |      ---")


if __name__ == "__main__":
    if len(sys.argv) < 2:
        print(f"Usage: {sys.argv[0]} <profiler-json>")
        sys.exit(1)
    extract(sys.argv[1])
