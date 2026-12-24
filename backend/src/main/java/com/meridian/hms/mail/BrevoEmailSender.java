package com.meridian.hms.mail;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/** Brevo transactional email over HTTPS, because free hosts commonly block SMTP ports. */
public class BrevoEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(BrevoEmailSender.class);

    private final ObjectMapper mapper;
    private final URI endpoint;
    private final String apiKey;
    private final String from;
    private final String fromName;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();

    public BrevoEmailSender(ObjectMapper mapper, String endpoint, String apiKey, String from, String fromName) {
        if (apiKey.isBlank() || from.isBlank()) {
            throw new IllegalStateException("APP_MAIL_PROVIDER=brevo needs BREVO_API_KEY and APP_MAIL_FROM.");
        }
        this.mapper = mapper;
        this.endpoint = URI.create(endpoint);
        this.apiKey = apiKey.strip();
        this.from = from.strip();
        this.fromName = fromName.strip();
    }

    @Override
    public void send(String to, EmailMessage message) throws DeliveryException {
        try {
            String body = mapper.writeValueAsString(Map.of(
                    "sender", Map.of("email", from, "name", fromName),
                    "to", List.of(Map.of("email", to)),
                    "subject", message.subject(),
                    "textContent", message.text(),
                    "htmlContent", message.html()));
            HttpRequest request = HttpRequest.newBuilder(endpoint)
                    .timeout(Duration.ofSeconds(15))
                    .header("api-key", apiKey)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<Void> response = client.send(request, HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() / 100 != 2) {
                log.warn("Email provider rejected a message with HTTP {}", response.statusCode());
                throw new DeliveryException("Provider returned HTTP " + response.statusCode());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DeliveryException("Interrupted");
        } catch (java.io.IOException e) {
            log.warn("Email provider could not be reached: {}", e.getClass().getSimpleName());
            throw new DeliveryException("Provider unreachable");
        }
    }
}
