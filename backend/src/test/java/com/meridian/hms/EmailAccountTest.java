package com.meridian.hms;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.meridian.hms.TestMail.Inbox;
import com.meridian.hms.config.AdminBootstrap;
import com.meridian.hms.domain.Enums.Role;
import com.meridian.hms.domain.User;
import com.meridian.hms.repository.*;
import com.meridian.hms.security.JwtService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"spring.datasource.url=${TEST_DB_URL:jdbc:h2:mem:email-accounts;DB_CLOSE_DELAY=-1}",
        "app.seed.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop", "app.rate-limit.auth-per-minute=10000"})
@AutoConfigureMockMvc
@Import(TestMail.class)
class EmailAccountTest {
    static final String PASSWORD = "TestPassword456!";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired Inbox inbox;
    @Autowired UserRepository users;
    @Autowired PendingRegistrationRepository pending;
    @Autowired EmailSendRepository sends;
    @Autowired DepartmentRepository departments;
    @Autowired PasswordEncoder encoder;
    @Autowired JwtService jwt;
    @Autowired JdbcTemplate jdbc;
    String email;
    String admin;

    @BeforeEach void setup() {
        inbox.failing = false;
        sends.deleteAll();
        email = "person-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        User u = users.findByRoleOrderByNameAsc(Role.ADMIN).stream().findFirst()
                .orElseGet(() -> users.save(new User("Owner", "owner@example.com", encoder.encode(PASSWORD), Role.ADMIN, null)));
        admin = jwt.generateAccessToken(u.getId(), "ADMIN");
    }

    JsonNode call(MockHttpServletRequestBuilder req, String token, Object body, int status) throws Exception {
        if (token != null) req.header("Authorization", "Bearer " + token);
        if (body != null) req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        return json.readTree(mvc.perform(req).andExpect(status().is(status)).andReturn().getResponse().getContentAsString());
    }
    String register(String address) throws Exception {
        return call(post("/api/auth/register"), null, Map.of("name", "Person", "email", address, "password", PASSWORD), 200)
                .at("/data/registrationId").asText();
    }
    JsonNode verify(String id, String code, int status) throws Exception {
        return call(post("/api/auth/register/verify"), null, Map.of("registrationId", id, "code", code), status);
    }
    JsonNode login(String address, String password, int status) throws Exception {
        return call(post("/api/auth/login"), null, Map.of("email", address, "password", password), status);
    }
    static String wrong(String code) { return code.equals("000000") ? "111111" : "000000"; }
    static String error(JsonNode n) { return n.at("/error/code").asText(); }

    @Test void noAccountExistsUntilTheEmailedCodeIsConfirmed() throws Exception {
        String id = register(email);
        assertThat(users.existsByEmailIgnoreCase(email)).isFalse();
        login(email, PASSWORD, 401);
        String code = inbox.latestCode(email);
        assertThat(pending.findById(id).orElseThrow().getCodeHash()).doesNotContain(code);
        assertThat(error(verify(id, wrong(code), 400))).isEqualTo("CODE_INVALID");
        assertThat(verify(id, code, 200).at("/data/role").asText()).isEqualTo("PATIENT");
        login(email, PASSWORD, 200);
        assertThat(error(verify(id, code, 400))).isEqualTo("CODE_EXPIRED");
        assertThat(error(call(post("/api/auth/register"), null, Map.of("name", "P", "email", email.toUpperCase(), "password", PASSWORD), 409))).isEqualTo("EMAIL_TAKEN");
    }

    @Test void fiveWrongAttemptsAndExpiryInvalidateTheCode() throws Exception {
        String id = register(email), code = inbox.latestCode(email);
        for (int i = 0; i < 4; i++) assertThat(error(verify(id, wrong(code), 400))).isEqualTo("CODE_INVALID");
        assertThat(error(verify(id, wrong(code), 400))).isEqualTo("TOO_MANY_ATTEMPTS");
        assertThat(error(verify(id, code, 400))).isEqualTo("TOO_MANY_ATTEMPTS");
        assertThat(error(call(post("/api/auth/register/resend"), null, Map.of("registrationId", id), 429))).isEqualTo("RESEND_TOO_SOON");
        sends.deleteAll();
        call(post("/api/auth/register/resend"), null, Map.of("registrationId", id), 200);
        String second = inbox.latestCode(email);
        jdbc.update("update pending_registrations set code_expires_at = ? where id = ?", LocalDateTime.now(java.time.ZoneOffset.UTC).minusMinutes(1), id);
        assertThat(error(verify(id, second, 400))).isEqualTo("CODE_EXPIRED");
        sends.deleteAll();
        call(post("/api/auth/register/resend"), null, Map.of("registrationId", id), 200);
        verify(id, inbox.latestCode(email), 200);
    }

    @Test void hourlyLimitPerAddressIsEnforced() throws Exception {
        String id = register(email);
        for (int i = 0; i < 4; i++) {
            jdbc.update("update email_sends set sent_at = ?", LocalDateTime.now(java.time.ZoneOffset.UTC).minusMinutes(5));
            call(post("/api/auth/register/resend"), null, Map.of("registrationId", id), 200);
        }
        jdbc.update("update email_sends set sent_at = ?", LocalDateTime.now(java.time.ZoneOffset.UTC).minusMinutes(5));
        call(post("/api/auth/register/resend"), null, Map.of("registrationId", id), 429);
        assertThat(inbox.to(email)).hasSize(5);
    }

    @Test void twoSignUpsForOneAddressStaySeparateAndOnlyOneWins() throws Exception {
        String first = register(email), firstCode = inbox.latestCode(email);
        sends.deleteAll();
        String second = register(email), secondCode = inbox.latestCode(email);
        if (!firstCode.equals(secondCode)) verify(first, secondCode, 400);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var start = new CountDownLatch(1);
            List<Future<Integer>> results = new ArrayList<>();
            for (String[] pair : new String[][]{{first, firstCode}, {second, secondCode}}) {
                results.add(pool.submit(() -> {
                    start.await();
                    return mvc.perform(post("/api/auth/register/verify").contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of("registrationId", pair[0], "code", pair[1]))))
                            .andReturn().getResponse().getStatus();
                }));
            }
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (var r : results) statuses.add(r.get(20, TimeUnit.SECONDS));
            assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        } finally { pool.shutdownNow(); }
        assertThat(users.findAll().stream().filter(u -> u.getEmail().equals(email))).hasSize(1);
    }

    @Test void failedDeliveryIsReportedAndLeavesNothingBehind() throws Exception {
        long before = pending.count();
        inbox.failing = true;
        assertThat(error(call(post("/api/auth/register"), null, Map.of("name", "P", "email", email, "password", PASSWORD), 503))).isEqualTo("MAIL_UNAVAILABLE");
        assertThat(pending.count()).isEqualTo(before);
    }

    @Test void forgottenPasswordEndsOldSessionsAndHidesUnknownAddresses() throws Exception {
        verify(register(email), inbox.latestCode(email), 200);
        JsonNode old = login(email, PASSWORD, 200);
        sends.deleteAll();
        JsonNode known = call(post("/api/auth/password/forgot"), null, Map.of("email", email), 200);
        JsonNode unknown = call(post("/api/auth/password/forgot"), null, Map.of("email", "nobody@example.com"), 200);
        assertThat(known).isEqualTo(unknown);
        String code = Inbox.code(inbox.await(email, 2));
        var body = new HashMap<String, String>(Map.of("email", email, "newPassword", "Different789!", "code", wrong(code)));
        assertThat(error(call(post("/api/auth/password/reset"), null, body, 400))).isEqualTo("CODE_INVALID");
        body.put("code", code);
        call(post("/api/auth/password/reset"), null, body, 200);
        call(post("/api/auth/password/reset"), null, body, 400);
        login(email, PASSWORD, 401);
        login(email, "Different789!", 200);
        call(get("/api/auth/me"), old.at("/data/accessToken").asText(), null, 401);
        call(post("/api/auth/refresh"), null, Map.of("refreshToken", old.at("/data/refreshToken").asText()), 401);
        assertThat(inbox.to("nobody@example.com")).isEmpty();
    }

    @Test void changingPasswordKeepsThisSessionAndEndsOthers() throws Exception {
        verify(register(email), inbox.latestCode(email), 200);
        String other = login(email, PASSWORD, 200).at("/data/accessToken").asText();
        String mine = login(email, PASSWORD, 200).at("/data/accessToken").asText();
        String fresh = call(patch("/api/auth/password"), mine, Map.of("currentPassword", PASSWORD, "newPassword", "Different789!"), 200)
                .at("/data/accessToken").asText();
        call(get("/api/auth/me"), fresh, null, 200);
        call(get("/api/auth/me"), other, null, 401);
    }

    @Test void staffCreatedByTheAdministratorSetTheirOwnPassword() throws Exception {
        call(post("/api/users/staff"), admin, Map.of("name", "Desk", "email", email, "role", "RECEPTIONIST"), 200);
        login(email, "!", 401);
        String code = Inbox.code(inbox.await(email, 1));
        call(post("/api/auth/password/reset"), null, Map.of("email", email, "code", code, "newPassword", PASSWORD), 200);
        login(email, PASSWORD, 200);
    }

    @Test void thereIsNoWayToBecomeASecondAdministrator() throws Exception {
        assertThat(error(call(post("/api/auth/register"), null, Map.of("name", "X", "email", email, "password", PASSWORD, "role", "ADMIN"), 403)))
                .isEqualTo("ADMIN_REGISTRATION_DISABLED");
        call(post("/api/users/staff"), admin, Map.of("name", "X", "email", email, "role", "ADMIN"), 403);
        User legacy = new User("Old applicant", email, encoder.encode(PASSWORD), Role.ADMIN, null);
        legacy.setActive(false); legacy.setApprovalStatus("PENDING"); legacy = users.save(legacy);
        call(patch("/api/users/" + legacy.getId() + "/review"), admin, Map.of("approve", true), 403);
        users.delete(legacy);
        new AdminBootstrap(users, encoder, "second@example.com", "LongEnoughPassword1").run();
        assertThat(users.countByRole(Role.ADMIN)).isEqualTo(1);
    }

    @Test void approvalSendsAnEmail() throws Exception {
        String id = call(post("/api/auth/register"), null, Map.of("name", "Desk <b>x</b>", "email", email, "password", PASSWORD, "role", "RECEPTIONIST"), 200)
                .at("/data/registrationId").asText();
        assertThat(inbox.to(email).get(0).message().html()).doesNotContain("<b>x</b>");
        long userId = verify(id, inbox.latestCode(email), 200).at("/data/id").asLong();
        assertThat(error(login(email, PASSWORD, 403))).isEqualTo("APPROVAL_PENDING");
        call(patch("/api/users/" + userId + "/review"), admin, Map.of("approve", true), 200);
        assertThat(inbox.await(email, 2).message().subject()).contains("approved");
        login(email, PASSWORD, 200);
    }
}
