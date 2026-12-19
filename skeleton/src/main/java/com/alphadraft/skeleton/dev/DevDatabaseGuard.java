package com.alphadraft.skeleton.dev;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Environment;
import org.springframework.core.env.MapPropertySource;

// Runs before any bean is created, so before a database connection opens.
//  1. Refuses to start the dev profile on anything but H2. The demo seeder writes made-up leagues and
//     prices, and a SPRING_DATASOURCE_URL left in the environment would otherwise point it at a real
//     database.
//  2. With app.dev.reset=true, has Hibernate drop and recreate every table, so the dev database starts
//     empty and the seeders fill it again.
public class DevDatabaseGuard implements BeanFactoryPostProcessor, EnvironmentAware {

    private static final Logger log = LoggerFactory.getLogger(DevDatabaseGuard.class);

    private ConfigurableEnvironment environment;

    @Override
    public void setEnvironment(Environment environment) {
        this.environment = (ConfigurableEnvironment) environment;
    }

    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
        requireLocalDatabase(environment.getProperty("spring.datasource.url", ""));
        if (environment.getProperty("app.dev.reset", Boolean.class, false)) {
            environment.getPropertySources().addFirst(new MapPropertySource("devReset",
                    Map.of("spring.jpa.hibernate.ddl-auto", "create")));
            log.warn("app.dev.reset=true: wiping the dev database; the demo data will be seeded again");
        }
    }

    static void requireLocalDatabase(String url) {
        if (url == null || !url.startsWith("jdbc:h2:")) {
            throw new IllegalStateException("The dev profile only runs on its own H2 database, but "
                    + "spring.datasource.url points at " + kind(url) + ". Remove SPRING_DATASOURCE_URL (or that "
                    + "property) from the environment, or start without the dev profile.");
        }
    }

    // Only the start of the URL ("jdbc:postgresql"), never a host or password.
    private static String kind(String url) {
        if (url == null || url.isBlank()) {
            return "nothing";
        }
        int second = url.indexOf(':', url.indexOf(':') + 1);
        return second > 0 ? url.substring(0, second) : "an unknown database";
    }
}
