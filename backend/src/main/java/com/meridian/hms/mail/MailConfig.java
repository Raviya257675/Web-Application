package com.meridian.hms.mail;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MailConfig {

    @Bean
    EmailSender emailSender(ObjectMapper mapper,
                            @Value("${app.mail.provider}") String provider,
                            @Value("${app.mail.brevo-endpoint}") String endpoint,
                            @Value("${app.mail.brevo-api-key}") String apiKey,
                            @Value("${app.mail.from}") String from,
                            @Value("${app.mail.from-name}") String fromName) {
        return switch (provider.strip().toLowerCase(java.util.Locale.ROOT)) {
            case "log" -> new LogEmailSender();
            case "brevo" -> new BrevoEmailSender(mapper, endpoint, apiKey, from, fromName);
            default -> throw new IllegalStateException("APP_MAIL_PROVIDER must be 'log' or 'brevo'.");
        };
    }
}
