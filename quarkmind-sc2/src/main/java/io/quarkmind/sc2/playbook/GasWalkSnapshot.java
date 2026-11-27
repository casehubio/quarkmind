package io.quarkmind.sc2.playbook;

import java.util.List;

public record GasWalkSnapshot(
    int gameLoop,
    List<WorkerSnapshot> workers
) {}
