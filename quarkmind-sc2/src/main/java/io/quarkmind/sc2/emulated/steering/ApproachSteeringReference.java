package io.quarkmind.sc2.emulated.steering;

/**
 * SC2 walk extension calibration data and the lateral-force steering model
 * that used it. Preserved as validation targets — any physics model must
 * produce walk extensions that match these SC2 profiler measurements.
 *
 * Shape functions are piecewise linear interpolations of SC2 per-loop
 * profiler data (#772, TorchesAIE, Protoss, controlled economy-only runs).
 *
 * The steering model approximated SC2's local avoidance by applying
 * lateral forces between workers in MINING_MINERALS/RETURNING_MINERALS
 * states. It matched SC2 walk distances at 1.0-3.0 w/p but broke down
 * at 4.5 w/p due to state-filtered visibility — waiting/idle workers
 * were invisible to the steering system. See #826.
 */
public final class ApproachSteeringReference {

    private ApproachSteeringReference() {}

    // --- SC2 walk extension targets (like-for-like baselines #850, TorchesAIE) ---

    /** SC2 approach-leg walk distance by saturation. */
    public static final double[] SC2_APPROACH_WALK = {2.92, 2.99, 3.162, 3.948, 4.296};
    /** SC2 return-leg walk distance by saturation. */
    public static final double[] SC2_RETURN_WALK = {2.94, 2.99, 3.14, 3.13, 3.31};
    /** Workers-per-patch for each measurement. */
    public static final double[] WP_LEVELS = {1.0, 1.5, 2.0, 3.0, 4.5};

    // --- Calibrated steering constants ---

    /** Approach steering force constant. Calibrated #829: K sweep, R=2.0, combined error 3.7%. */
    public static final double K_BASE = 0.5;
    /** Return steering force constant. Calibrated #828: K sweep, combined error 0.661. */
    public static final double K_RETURN = 0.10;
    /** Steering interaction radius. Calibrated #787: limits repulsion to immediate neighbors. */
    public static final double INTERACTION_RADIUS = 2.0;

    // --- Shape functions: SC2 walk extension by saturation ---

    /**
     * Approach-leg walk extension shape. Peaks at 3.0 w/p (+1.51u), drops at 4.5 w/p (+0.47u).
     * SC2 profiler data (#772): walk distance increases with saturation due to local avoidance
     * routing workers around occupied patches, then decreases at extreme saturation as workers
     * accept crowding rather than taking long detours.
     */
    public static double empiricalShape(double workersPerPatch) {
        if (workersPerPatch <= 1.0) return 0;
        if (workersPerPatch <= 1.5) return 0.06 * (workersPerPatch - 1.0) / 0.5;
        if (workersPerPatch <= 2.0) return 0.06 + (0.56 - 0.06) * (workersPerPatch - 1.5) / 0.5;
        if (workersPerPatch <= 3.0) return 0.56 + (1.51 - 0.56) * (workersPerPatch - 2.0) / 1.0;
        if (workersPerPatch <= 4.5) return 1.51 + (0.47 - 1.51) * (workersPerPatch - 3.0) / 1.5;
        return 0.47;
    }

    /**
     * Return-leg walk extension shape. Monotonically increasing — unlike approach-leg which peaks.
     * SC2 profiler data (#772): return walks extend due to walker-vs-walker avoidance near the TH.
     */
    public static double returnShape(double workersPerPatch) {
        if (workersPerPatch <= 1.0) return 0;
        if (workersPerPatch <= 1.5) return 0.05 * (workersPerPatch - 1.0) / 0.5;
        if (workersPerPatch <= 2.0) return 0.05 + (0.20 - 0.05) * (workersPerPatch - 1.5) / 0.5;
        if (workersPerPatch <= 3.0) return 0.20 + (0.19 - 0.20) * (workersPerPatch - 2.0) / 1.0;
        if (workersPerPatch <= 4.5) return 0.19 + (0.37 - 0.19) * (workersPerPatch - 3.0) / 1.5;
        return 0.37;
    }
}
