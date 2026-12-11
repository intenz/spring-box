package dev.springbox.interaction.config;

import java.util.Map;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * Excludes Cassandra auto-configuration when {@code app.interactions.storage=memory}
 * so the service can start standalone without a running Cassandra node.
 */
public class CassandraExcludeEnvironmentPostProcessor implements EnvironmentPostProcessor {

    private static final String EXCLUDES = String.join(",",
            "org.springframework.boot.cassandra.autoconfigure.CassandraAutoConfiguration",
            "org.springframework.boot.data.cassandra.autoconfigure.DataCassandraAutoConfiguration",
            "org.springframework.boot.data.cassandra.autoconfigure.DataCassandraRepositoriesAutoConfiguration",
            "org.springframework.boot.cassandra.autoconfigure.health.CassandraHealthContributorAutoConfiguration"
    );

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        String storage = environment.getProperty("app.interactions.storage", "cassandra");
        if ("memory".equalsIgnoreCase(storage) && !environment.containsProperty("spring.autoconfigure.exclude")) {
            environment.getPropertySources().addLast(
                    new MapPropertySource("cassandraExcludeForMemory", Map.of("spring.autoconfigure.exclude", EXCLUDES))
            );
        }
    }
}
