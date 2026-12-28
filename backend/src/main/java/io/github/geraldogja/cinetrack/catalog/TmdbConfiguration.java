package io.github.geraldogja.cinetrack.catalog;

import java.net.URI;
import java.time.Duration;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotatedTypeMetadata;
import tools.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
@Profile("postgres")
@ConditionalOnProperty(name = "cinetrack.mode", havingValue = "real")
@Conditional(TmdbConfiguration.HasToken.class)
class TmdbConfiguration {

    private static final String TOKEN = "tmdb.read.access.token";

    static class HasToken implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return !context.getEnvironment().getProperty(TOKEN, "").isBlank();
        }
    }

    @Bean
    TmdbClient tmdbClient(Environment environment, ObjectMapper json) {
        return new TmdbClient(URI.create("https://api.themoviedb.org/3/"),
                environment.getRequiredProperty(TOKEN).strip(), json, Duration.ofSeconds(6));
    }

    @Bean
    Catalog tmdbCatalog(TmdbClient client) {
        return new TmdbCatalog(client);
    }
}
