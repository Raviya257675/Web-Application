package com.meridian.hms.config;

import com.meridian.hms.domain.User;
import com.meridian.hms.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Lets the owner sign in as one sample person of each role while APP_DEMO_PASSWORD is set.
 * Starting without it closes these accounts again and ends their sessions.
 */
@Component
@Order(30)
public class DemoAccounts implements CommandLineRunner {

    static final String DOCTOR = "kavindu.rathnayake@example.com";
    static final String PATIENT = "kumudu.munasinghe@example.com";
    static final String RECEPTIONIST = "gayani.kodikara@example.com";
    static final String PHARMACIST = "shehan.mendis@example.com";
    static final List<String> ALL = List.of(DOCTOR, PATIENT, RECEPTIONIST, PHARMACIST);

    private static final Logger log = LoggerFactory.getLogger(DemoAccounts.class);

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final String password;

    public DemoAccounts(UserRepository users, PasswordEncoder passwords, @Value("${app.demo.password:}") String password) {
        this.users = users;
        this.passwords = passwords;
        this.password = password;
    }

    @Override
    @Transactional
    public void run(String... args) {
        boolean open = !password.isBlank();
        if (open && (password.length() < 12 || password.getBytes(StandardCharsets.UTF_8).length > 72)) {
            log.error("APP_DEMO_PASSWORD was ignored because it must have 12 to 72 characters.");
            open = false;
        }
        for (String email : ALL) {
            User user = users.findByEmailIgnoreCase(email).orElse(null);
            if (user == null) {
                continue;
            }
            boolean closed = User.NO_PASSWORD.equals(user.getPasswordHash());
            if (open ? !closed && passwords.matches(password, user.getPasswordHash()) : closed) {
                continue;
            }
            user.setPasswordHash(open ? passwords.encode(password) : User.NO_PASSWORD);
            user.setTokenVersion(user.getTokenVersion() + 1);
            users.save(user);
        }
        if (open) {
            log.warn("Demo sign-in is open for {}. Remove APP_DEMO_PASSWORD after the demonstration.", ALL);
        }
    }
}
