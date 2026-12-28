package io.github.geraldogja.cinetrack.catalog;

import java.util.concurrent.TimeUnit;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Profile("postgres")
@ConditionalOnProperty(name = "cinetrack.mode", havingValue = "real")
@EnableScheduling
class TmdbRetention {

    private final MediaSnapshots snapshots;

    TmdbRetention(MediaSnapshots snapshots) {
        this.snapshots = snapshots;
    }

    // Run even when the real catalog has no token or the network is down.
    @EventListener(ContextRefreshedEvent.class)
    @Scheduled(initialDelay = 1, fixedDelay = 1, timeUnit = TimeUnit.HOURS)
    void expire() {
        snapshots.expireTmdbMetadata();
    }
}
