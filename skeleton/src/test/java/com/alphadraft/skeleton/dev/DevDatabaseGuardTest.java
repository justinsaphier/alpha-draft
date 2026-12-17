package com.alphadraft.skeleton.dev;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.alphadraft.skeleton.SkeletonApplication;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;

class DevDatabaseGuardTest {

    @Test
    void onlyH2PassesAndTheMessageNeverRepeatsTheAddress() {
        assertDoesNotThrow(() -> DevDatabaseGuard.requireLocalDatabase("jdbc:h2:file:./.dev-data/alphadraft"));
        assertDoesNotThrow(() -> DevDatabaseGuard.requireLocalDatabase("jdbc:h2:mem:test"));

        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> DevDatabaseGuard
                .requireLocalDatabase("jdbc:postgresql://db.secret-host.supabase.co:5432/postgres?password=hunter2"));
        assertTrue(refused.getMessage().contains("jdbc:postgresql"));
        assertFalse(refused.getMessage().contains("secret-host"));
        assertFalse(refused.getMessage().contains("hunter2"));
        assertThrows(IllegalStateException.class, () -> DevDatabaseGuard.requireLocalDatabase(""));
    }

    // A SPRING_DATASOURCE_URL left in the environment outranks application-dev.properties. The dev
    // profile must then refuse to start, before it opens any connection.
    @Test
    void theDevProfileWillNotStartOnARealDatabase() {
        SpringApplicationBuilder app = new SpringApplicationBuilder(SkeletonApplication.class)
                .profiles("dev")
                .web(WebApplicationType.NONE);

        Exception failure = assertThrows(Exception.class, () -> app.run(
                "--spring.datasource.url=jdbc:postgresql://127.0.0.1:1/never",
                "--app.dev.data-dir=./target/dev-guard-test"));

        Throwable cause = failure;
        while (cause.getCause() != null && !(cause instanceof IllegalStateException
                && cause.getMessage().startsWith("The dev profile only runs"))) {
            cause = cause.getCause();
        }
        assertTrue(cause.getMessage().startsWith("The dev profile only runs"), cause.getMessage());
    }
}
