package io.quarkmind.sc2.emulated;

import io.smallrye.config.SmallRyeConfig;
import io.smallrye.config.SmallRyeConfigBuilder;

public final class PhysicsConfigLoader {

    private static volatile PhysicsConfig cached;

    public static PhysicsConfig load() {
        if (cached != null) return cached;
        SmallRyeConfig config = new SmallRyeConfigBuilder()
                .withMapping(PhysicsConfig.class)
                .addDefaultSources()
                .addDefaultInterceptors()
                .build();
        cached = config.getConfigMapping(PhysicsConfig.class);
        return cached;
    }

    public static void reset() { cached = null; }

    private PhysicsConfigLoader() {}
}
