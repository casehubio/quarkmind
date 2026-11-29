package io.quarkmind.sc2.emulated;

import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;

@ApplicationScoped
class PhysicsConfigInitializer {

    @Inject
    PhysicsConfig physicsConfig;

    void onStartup(@Observes StartupEvent event) {
        SimulatedWorker.configure(physicsConfig);
    }
}
