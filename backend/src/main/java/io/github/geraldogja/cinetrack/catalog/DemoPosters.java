package io.github.geraldogja.cinetrack.catalog;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("postgres")
@ConditionalOnProperty(name = "cinetrack.mode", havingValue = "demo", matchIfMissing = true)
@EnableScheduling
class DemoPosters {

    private static final Duration LIFETIME = Duration.ofDays(179);
    private static final Set<String> FILES = Set.of(
            "movie-42.jpg", "movie-44.jpg", "movie-46.jpg", "movie-48.jpg", "movie-49.jpg",
            "series-42.jpg", "series-43.jpg", "series-45.jpg", "series-47.jpg", "series-50.jpg");
    private final Path directory;
    private final DemoMediaRepository media;

    DemoPosters(@Value("${cinetrack.demo.posters:.cinetrack-cache/posters}") String directory,
                DemoMediaRepository media) {
        this.directory = Path.of(directory);
        this.media = media;
    }

    @GetMapping(value = "/demo/posters/{name}", produces = MediaType.IMAGE_JPEG_VALUE)
    ResponseEntity<FileSystemResource> poster(@PathVariable String name) throws IOException {
        if (!FILES.contains(name)) {
            return ResponseEntity.notFound().build();
        }
        var path = directory.resolve(name);
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || expired(path)) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new FileSystemResource(path));
    }

    @EventListener(ContextRefreshedEvent.class)
    @Scheduled(initialDelay = 1, fixedDelay = 1, timeUnit = TimeUnit.HOURS)
    void synchronize() {
        var available = new ArrayList<String>();
        for (String name : FILES) {
            var file = directory.resolve(name);
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                continue;
            }
            try {
                if (expired(file)) {
                    Files.deleteIfExists(file);
                } else {
                    available.add("/demo/posters/" + name);
                }
            } catch (IOException error) {
                System.getLogger(DemoPosters.class.getName()).log(System.Logger.Level.WARNING,
                        "Check the local demo poster and remove it if expired: {0}", name);
            }
        }
        media.syncPosters(available.toArray(String[]::new));
    }

    private boolean expired(Path file) throws IOException {
        return !Files.getLastModifiedTime(file).toInstant().plus(LIFETIME).isAfter(Instant.now());
    }
}
