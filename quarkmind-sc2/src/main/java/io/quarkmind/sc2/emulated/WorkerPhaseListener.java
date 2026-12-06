package io.quarkmind.sc2.emulated;

public interface WorkerPhaseListener {
    void onPhaseChange(String workerTag, WorkerPhase from, WorkerPhase to, double gameLoop);

    void onDelivery(String workerTag, double minerals, double gameLoop);

    default void onWalkToPatchComplete(String workerTag, double distance, double gameLoop) {}

    default void onWalkToBaseComplete(String workerTag, double distance, double gameLoop)  {}


}