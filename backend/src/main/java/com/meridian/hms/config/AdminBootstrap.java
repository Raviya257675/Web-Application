package com.meridian.hms.config;

import com.meridian.hms.domain.User;
import com.meridian.hms.domain.Enums.Role;
import com.meridian.hms.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.util.Locale;

/** The only way to create the hospital's single administrator. */
@Component
@org.springframework.core.annotation.Order(0)
public class AdminBootstrap implements CommandLineRunner {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final String email;
    private final String password;

    public AdminBootstrap(UserRepository users, PasswordEncoder passwords,
            @Value("${APP_ADMIN_EMAIL:}") String email,
            @Value("${APP_ADMIN_PASSWORD:}") String password) {
        this.users = users;
        this.passwords = passwords;
        this.email = email.trim().toLowerCase(Locale.ROOT);
        this.password = password;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (email.isEmpty() && password.isEmpty()) return;
        if (!email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+") || password.length() < 12
                || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("Set APP_ADMIN_EMAIL and APP_ADMIN_PASSWORD (12 to 72 UTF-8 bytes) together.");
        }
        if (users.findByRoleOrderByNameAsc(Role.ADMIN).stream().anyMatch(u -> "APPROVED".equals(u.getApprovalStatus()))) {
            log.info("An administrator already exists; APP_ADMIN_EMAIL and APP_ADMIN_PASSWORD were ignored. Remove them now.");
            return;
        }
        var existing = users.findByEmailIgnoreCase(email);
        if (existing.isPresent()) {
            var user = existing.get();
            if (user.getRole() == Role.ADMIN && "PENDING".equals(user.getApprovalStatus()) && passwords.matches(password, user.getPasswordHash())) {
                user.setActive(true); user.setApprovalStatus("APPROVED");
                user.setReviewedBy("Local hospital setup"); user.setReviewedAt(java.time.LocalDateTime.now());
                users.save(user);
                log.info("The pending administrator account was approved.");
                return;
            }
            log.warn("The administrator was not created: APP_ADMIN_EMAIL already belongs to another account.");
            return;
        }
        users.save(new User("Hospital Administrator", email, passwords.encode(password), Role.ADMIN, null));
        log.info("Administrator created. Remove APP_ADMIN_EMAIL and APP_ADMIN_PASSWORD now.");
    }
}
