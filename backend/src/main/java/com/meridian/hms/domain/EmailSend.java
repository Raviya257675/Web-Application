package com.meridian.hms.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** One row per outgoing email, kept for a day, so sending limits survive restarts. */
@Entity
@Table(name = "email_sends", indexes = @Index(name = "idx_email_sends_sent", columnList = "sentAt"))
@Getter
@NoArgsConstructor
public class EmailSend {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private String email;
    @Column(nullable = false)
    private LocalDateTime sentAt;
    /** True for codes a visitor asked for; only these count toward the per-address limits. */
    @Column(nullable = false)
    private boolean requested;

    public EmailSend(String email, boolean requested) {
        this.email = email;
        this.requested = requested;
        this.sentAt = LocalDateTime.now();
    }
}
