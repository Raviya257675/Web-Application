package com.meridian.hms.config;

import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Stops the hosted profile from starting with a missing or unsafe setting. */
public final class ProductionChecks {

    private ProductionChecks() {
    }

    public static void verify(Environment env) {
        if (!env.acceptsProfiles(Profiles.of("postgres"))) {
            return;
        }
        List<String> problems = new ArrayList<>();
        String url = env.getProperty("spring.datasource.url", "");
        if (!url.startsWith("jdbc:postgresql://")) {
            problems.add("DATABASE_URL must start with jdbc:postgresql://");
        }
        if (env.getProperty("spring.datasource.username", "").isBlank()) {
            problems.add("DATABASE_USER is missing");
        }
        if (env.getProperty("spring.datasource.password", "").isBlank()) {
            problems.add("DATABASE_PASSWORD is missing");
        }
        String secret = env.getProperty("app.jwt.secret", "");
        if (secret.getBytes(StandardCharsets.UTF_8).length < 32 || secret.contains("change-me")) {
            problems.add("MERIDIAN_JWT_SECRET must be a private random value of at least 32 characters");
        }
        if (!"brevo".equalsIgnoreCase(env.getProperty("app.mail.provider", "").strip())) {
            problems.add("APP_MAIL_PROVIDER must be brevo, because local mode only prints codes in the log");
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException("The hosted settings are incomplete: " + String.join("; ", problems) + ".");
        }
    }
}
