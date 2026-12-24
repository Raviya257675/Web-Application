package com.meridian.hms;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.meridian.hms.config.ProductionChecks;
import com.meridian.hms.domain.Enums.Role;
import com.meridian.hms.domain.User;
import com.meridian.hms.repository.UserRepository;
import com.meridian.hms.security.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.datasource.url=${TEST_DB_URL:jdbc:h2:mem:hosted-safety;DB_CLOSE_DELAY=-1}",
        "app.seed.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop", "app.rate-limit.auth-per-minute=3",
        "app.client-ip-header=X-Test-Client", "spring.h2.console.enabled=false",
        "springdoc.api-docs.enabled=false", "springdoc.swagger-ui.enabled=false"})
@AutoConfigureMockMvc
class HostedSafetyTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired JwtService jwt;
    @Autowired ObjectMapper json;

    private MockEnvironment complete() {
        MockEnvironment env = new MockEnvironment().withProperty("spring.datasource.url", "jdbc:postgresql://db/app")
                .withProperty("spring.datasource.username", "u").withProperty("spring.datasource.password", "p")
                .withProperty("app.jwt.secret", "x".repeat(40)).withProperty("app.mail.provider", "brevo");
        env.setActiveProfiles("postgres");
        return env;
    }

    @Test void hostedProfileRefusesUnsafeSettings() {
        assertThatCode(() -> ProductionChecks.verify(complete())).doesNotThrowAnyException();
        assertThatCode(() -> ProductionChecks.verify(new MockEnvironment())).doesNotThrowAnyException();
        Map.of("spring.datasource.url", "postgresql://u:p@db/app", "spring.datasource.password", "", "app.jwt.secret",
                "meridian-hms-spring-boot-jwt-secret-key-change-me-in-production-2026", "app.mail.provider", "log")
                .forEach((key, value) -> assertThatThrownBy(() -> ProductionChecks.verify(complete().withProperty(key, value)))
                        .as(key).isInstanceOf(IllegalStateException.class));
    }

    @Test void loginAttemptsAreLimitedPerVisitor() throws Exception {
        String body = "{\"email\":\"a@example.com\",\"password\":\"wrong\"}";
        for (int i = 0; i < 4; i++) {
            mvc.perform(post("/api/auth/login").header("X-Test-Client", "203.0.113.1").header("X-Forwarded-For", "198.51.100." + i)
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().is(i < 3 ? 401 : 429));
        }
        mvc.perform(post("/api/auth/login").header("X-Test-Client", "203.0.113.2")
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isUnauthorized());
    }

    @Test void developerPagesAreClosedAndHealthIsOpen() throws Exception {
        mvc.perform(get("/api/public/health")).andExpect(status().isOk())
                .andExpect(header().string("Content-Security-Policy", org.hamcrest.Matchers.containsString("script-src 'self'")))
                .andExpect(header().string("X-Frame-Options", "DENY"));
        for (String path : new String[]{"/h2-console", "/swagger-ui.html", "/swagger-ui/index.html", "/v3/api-docs"}) {
            mvc.perform(get(path)).andExpect(status().isNotFound());
        }
    }

    @Test void feedbackIsPrivateToItsAuthorAndTheAdministrator() throws Exception {
        String patient = token("p1", Role.PATIENT), other = token("p2", Role.PATIENT), admin = token("a1", Role.ADMIN);
        String created = mvc.perform(post("/api/feedback").header("Authorization", patient).contentType(MediaType.APPLICATION_JSON)
                .content("{\"category\":\"BILLING\",\"subject\":\"Invoice\",\"message\":\"Please check\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = json.readTree(created).at("/data/id").asLong();
        mvc.perform(post("/api/feedback").header("Authorization", patient).contentType(MediaType.APPLICATION_JSON)
                .content("{\"category\":\"BILLING\",\"subject\":\"" + "x".repeat(121) + "\",\"message\":\"m\"}")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/feedback/mine")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/feedback/mine").header("Authorization", patient)).andExpect(jsonPath("$.data.length()").value(1));
        mvc.perform(get("/api/feedback/mine").header("Authorization", other)).andExpect(jsonPath("$.data.length()").value(0));
        mvc.perform(get("/api/feedback").header("Authorization", patient)).andExpect(status().isForbidden());
        mvc.perform(patch("/api/feedback/" + id).header("Authorization", patient).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"RESOLVED\"}")).andExpect(status().isForbidden());
        mvc.perform(patch("/api/feedback/" + id).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"RESOLVED\"}")).andExpect(jsonPath("$.data.status").value("RESOLVED"));
        mvc.perform(get("/api/feedback").header("Authorization", admin)).andExpect(jsonPath("$.data[0].userName").value("p1"));
    }

    private String token(String name, Role role) {
        User user = users.save(new User(name, name + "@example.com", User.NO_PASSWORD, role, null));
        return "Bearer " + jwt.generateAccessToken(user.getId(), role.name());
    }
}
