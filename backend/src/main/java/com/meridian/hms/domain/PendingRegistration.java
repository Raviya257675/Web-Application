package com.meridian.hms.domain;

import com.meridian.hms.domain.Enums.Gender;
import com.meridian.hms.domain.Enums.Role;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** A sign-up whose email address is not proved yet. It becomes a User only after the code is confirmed. */
@Entity
@Table(name = "pending_registrations", indexes = @Index(name = "idx_pending_created", columnList = "createdAt"))
@Getter
@Setter
@NoArgsConstructor
public class PendingRegistration {

    @Id
    @Column(length = 36)
    private String id;

    @Column(nullable = false)
    private String email;
    @Column(nullable = false)
    private String passwordHash;
    @Column(nullable = false)
    private String name;
    private String phone;
    private LocalDate dob;
    @Enumerated(EnumType.STRING)
    private Gender gender;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;
    private String professionalLicense;
    @Column(length = 1000)
    private String applicationNote;
    private Long departmentId;
    private String specialization;

    @Column(nullable = false, length = 64)
    private String codeHash;
    @Column(nullable = false)
    private LocalDateTime codeExpiresAt;
    @Column(nullable = false)
    private int attempts;
    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
