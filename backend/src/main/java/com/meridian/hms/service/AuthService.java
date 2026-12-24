package com.meridian.hms.service;

import com.meridian.hms.common.ApiException;
import com.meridian.hms.domain.Department;
import com.meridian.hms.domain.Doctor;
import com.meridian.hms.domain.Enums.Gender;
import com.meridian.hms.domain.Enums.NotificationType;
import com.meridian.hms.domain.Enums.Role;
import com.meridian.hms.domain.PasswordResetCode;
import com.meridian.hms.domain.Patient;
import com.meridian.hms.domain.PendingRegistration;
import com.meridian.hms.domain.User;
import com.meridian.hms.dto.Dtos.AuthResponse;
import com.meridian.hms.dto.Dtos.PendingRegistrationDto;
import com.meridian.hms.dto.Dtos.TokenResponse;
import com.meridian.hms.dto.Dtos.UserDto;
import com.meridian.hms.dto.Requests.ChangePasswordRequest;
import com.meridian.hms.dto.Requests.LoginRequest;
import com.meridian.hms.dto.Requests.PatientIntakeRequest;
import com.meridian.hms.dto.Requests.ProfileRequest;
import com.meridian.hms.dto.Requests.RegisterRequest;
import com.meridian.hms.dto.Requests.ResetPasswordRequest;
import com.meridian.hms.mail.EmailTemplates;
import com.meridian.hms.mail.MailService;
import com.meridian.hms.repository.DepartmentRepository;
import com.meridian.hms.repository.DoctorRepository;
import com.meridian.hms.repository.PasswordResetCodeRepository;
import com.meridian.hms.repository.PatientRepository;
import com.meridian.hms.repository.PendingRegistrationRepository;
import com.meridian.hms.repository.UserRepository;
import com.meridian.hms.security.AuthUser;
import com.meridian.hms.security.CodeGenerator;
import com.meridian.hms.security.JwtService;
import io.jsonwebtoken.Claims;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {

    private static final int MAX_ATTEMPTS = 5;

    private final UserRepository userRepository;
    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final NotificationService notificationService;
    private final DepartmentRepository departments;
    private final PendingRegistrationRepository pendingRegistrations;
    private final PasswordResetCodeRepository resetCodes;
    private final MailService mail;
    private final CodeGenerator codes;
    private final TransactionTemplate tx;
    private final long codeMinutes;

    public AuthService(UserRepository userRepository, PatientRepository patientRepository,
                       DoctorRepository doctorRepository, PasswordEncoder passwordEncoder,
                       JwtService jwtService, NotificationService notificationService,
                       DepartmentRepository departments, PendingRegistrationRepository pendingRegistrations,
                       PasswordResetCodeRepository resetCodes, MailService mail, CodeGenerator codes,
                       PlatformTransactionManager transactions,
                       @Value("${app.mail.code-minutes}") long codeMinutes) {
        this.userRepository = userRepository;
        this.patientRepository = patientRepository;
        this.doctorRepository = doctorRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.notificationService = notificationService;
        this.departments = departments;
        this.pendingRegistrations = pendingRegistrations;
        this.resetCodes = resetCodes;
        this.mail = mail;
        this.codes = codes;
        this.tx = new TransactionTemplate(transactions);
        this.codeMinutes = codeMinutes;
    }

    // ---------------------------------------------------------- registration

    /** Step 1: validate, store the sign-up and email a code. No account exists yet. */
    public PendingRegistrationDto register(RegisterRequest request) {
        String email = normalise(request.email());
        Role role = request.role() == null ? Role.PATIENT : request.role();
        if (role == Role.ADMIN) {
            throw ApiException.forbidden("ADMIN_REGISTRATION_DISABLED", "Administrator accounts cannot be registered here");
        }
        requirePasswordFits(request.password());
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw emailTaken();
        }
        if ((role == Role.DOCTOR || role == Role.PHARMACIST) && blank(request.professionalLicense())) {
            throw ApiException.badRequest("LICENSE_REQUIRED", "Enter your professional registration number for verification");
        }
        if (role == Role.DOCTOR) {
            requireDepartment(request.departmentId());
        }
        mail.reserve(email, true);

        String code = codes.next();
        PendingRegistration pending = new PendingRegistration();
        pending.setId(UUID.randomUUID().toString());
        pending.setEmail(email);
        pending.setPasswordHash(passwordEncoder.encode(request.password()));
        pending.setName(request.name().trim());
        pending.setPhone(request.phone());
        pending.setDob(request.dob());
        pending.setGender(request.gender());
        pending.setRole(role);
        pending.setProfessionalLicense(request.professionalLicense());
        pending.setApplicationNote(request.applicationNote());
        pending.setDepartmentId(role == Role.DOCTOR ? request.departmentId() : null);
        pending.setSpecialization(request.specialization());
        setCode(pending, code);
        tx.executeWithoutResult(status -> {
            pendingRegistrations.deleteOlderThan(LocalDateTime.now().minusDays(1));
            pendingRegistrations.save(pending);
        });
        try {
            mail.deliver(email, EmailTemplates.verification(pending.getName(), code, codeMinutes));
        } catch (ApiException e) {
            pendingRegistrations.deleteById(pending.getId());
            throw e;
        }
        return describe(pending);
    }

    public PendingRegistrationDto resendRegistrationCode(String registrationId) {
        PendingRegistration existing = pendingRegistrations.findById(registrationId).orElseThrow(AuthService::registrationGone);
        if (userRepository.existsByEmailIgnoreCase(existing.getEmail())) {
            throw emailTaken();
        }
        mail.reserve(existing.getEmail(), true);
        String code = codes.next();
        PendingRegistration pending = tx.execute(status -> {
            PendingRegistration locked = pendingRegistrations.lockById(registrationId).orElseThrow(AuthService::registrationGone);
            setCode(locked, code);
            return pendingRegistrations.save(locked);
        });
        mail.deliver(pending.getEmail(), EmailTemplates.verification(pending.getName(), code, codeMinutes));
        return describe(pending);
    }

    /** Step 2: the correct code proves the address, so the account is created now. */
    public UserDto verifyRegistration(String registrationId, String code) {
        // The lambda returns failures instead of throwing, so that a counted attempt is committed.
        Object outcome;
        try {
            outcome = tx.execute(status -> {
                PendingRegistration pending = pendingRegistrations.lockById(registrationId).orElse(null);
                if (pending == null) {
                    return registrationGone();
                }
                if (pending.getAttempts() >= MAX_ATTEMPTS) {
                    return tooManyAttempts();
                }
                if (pending.getCodeExpiresAt().isBefore(LocalDateTime.now())) {
                    return ApiException.badRequest("CODE_EXPIRED", "That code has expired. Request a new one.");
                }
                if (!codes.matches("register:" + pending.getId(), code, pending.getCodeHash())) {
                    pending.setAttempts(pending.getAttempts() + 1);
                    return pending.getAttempts() >= MAX_ATTEMPTS ? tooManyAttempts()
                            : ApiException.badRequest("CODE_INVALID", "That code is not correct. Check the latest email and try again.");
                }
                pendingRegistrations.delete(pending);
                if (userRepository.existsByEmailIgnoreCase(pending.getEmail())) {
                    return emailTaken();
                }
                return createVerifiedAccount(pending);
            });
        } catch (DataIntegrityViolationException e) {
            // Someone else verified the same address a moment earlier.
            throw emailTaken();
        }
        if (outcome instanceof ApiException failure) {
            throw failure;
        }
        return (UserDto) outcome;
    }

    private UserDto createVerifiedAccount(PendingRegistration pending) {
        Role role = pending.getRole();
        User user = new User(pending.getName(), pending.getEmail(), pending.getPasswordHash(), role, pending.getPhone());
        boolean immediateAccess = role == Role.PATIENT;
        user.setActive(immediateAccess);
        user.setApprovalStatus(immediateAccess ? "APPROVED" : "PENDING");
        user.setProfessionalLicense(pending.getProfessionalLicense());
        user.setApplicationNote(pending.getApplicationNote());
        user = userRepository.saveAndFlush(user);

        if (role == Role.PATIENT) {
            return createPatientProfile(user, pending.getDob(), pending.getGender());
        }
        Long doctorId = null;
        if (role == Role.DOCTOR) {
            Department department = requireDepartment(pending.getDepartmentId());
            Doctor doctor = new Doctor(user,
                    blank(pending.getSpecialization()) ? department.getName() : pending.getSpecialization().trim(),
                    department, department.getConsultationFee());
            doctor.setActive(false);
            doctor.setLicenseNo(pending.getProfessionalLicense());
            doctorId = doctorRepository.save(doctor).getId();
        }
        notificationService.sendToRole(Role.ADMIN, "Staff application awaiting review",
                user.getName() + " applied as " + role.name() + ". Verify their details before approving access.",
                NotificationType.SYSTEM, "/admin/approvals");
        return UserDto.of(user, null, doctorId);
    }

    /** Reception desk intake. The patient receives a code and chooses their own password. */
    public UserDto registerAtReception(PatientIntakeRequest request) {
        String email = normalise(request.email());
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw emailTaken();
        }
        UserDto created = tx.execute(status -> {
            User user = userRepository.save(new User(request.name().trim(), email, User.NO_PASSWORD, Role.PATIENT, request.phone()));
            return createPatientProfile(user, request.dob(), request.gender());
        });
        invite(created.id());
        return created;
    }

    private UserDto createPatientProfile(User user, LocalDate dob, Gender gender) {
        Patient patient = new Patient(user);
        patient.setDob(dob);
        patient.setGender(gender);
        patient = patientRepository.save(patient);
        notificationService.send(user, "Welcome to Meridian",
                "Your patient portal is ready. Book your first appointment from the dashboard.",
                NotificationType.SYSTEM, "/patient/book");
        return UserDto.of(user, patient.getId(), null);
    }

    // ------------------------------------------------------- password by email

    /** Sends a set-password code to an account created by staff. */
    public void invite(Long userId) {
        mail.runLater(() -> sendResetCode(userId, false));
    }

    /** Always silent, so that the response does not reveal whether an account exists. */
    public void forgotPassword(String email) {
        String address = normalise(email);
        mail.runLater(() -> userRepository.findByEmailIgnoreCase(address)
                .filter(user -> user.isActive() || "PENDING".equals(user.getApprovalStatus()))
                .ifPresent(user -> sendResetCode(user.getId(), true)));
    }

    private void sendResetCode(Long userId, boolean requested) {
        User user = userRepository.findById(userId).orElseThrow();
        mail.reserve(user.getEmail(), requested);
        String code = codes.next();
        tx.executeWithoutResult(status -> {
            PasswordResetCode reset = resetCodes.lockById(userId).orElseGet(PasswordResetCode::new);
            reset.setUserId(userId);
            reset.setCodeHash(codes.hash("reset:" + userId, code));
            reset.setExpiresAt(LocalDateTime.now().plusMinutes(codeMinutes));
            reset.setAttempts(0);
            resetCodes.save(reset);
        });
        mail.deliver(user.getEmail(), requested
                ? EmailTemplates.passwordReset(user.getName(), code, codeMinutes)
                : EmailTemplates.invitation(user.getName(), code, codeMinutes));
    }

    /** One error for every failure, for the same reason forgotPassword is silent. */
    public void resetPassword(ResetPasswordRequest request) {
        requirePasswordFits(request.newPassword());
        Boolean changed = tx.execute(status -> {
            User user = userRepository.findByEmailIgnoreCase(normalise(request.email())).orElse(null);
            PasswordResetCode reset = user == null ? null : resetCodes.lockById(user.getId()).orElse(null);
            if (reset == null || reset.getAttempts() >= MAX_ATTEMPTS || reset.getExpiresAt().isBefore(LocalDateTime.now())) {
                return false;
            }
            if (!codes.matches("reset:" + user.getId(), request.code(), reset.getCodeHash())) {
                reset.setAttempts(reset.getAttempts() + 1);
                return false;
            }
            resetCodes.delete(reset);
            setPassword(user, request.newPassword());
            return true;
        });
        if (!Boolean.TRUE.equals(changed)) {
            throw ApiException.badRequest("CODE_INVALID", "That code is incorrect or has expired. Request a new one.");
        }
    }

    // --------------------------------------------------------------- helpers

    private void setCode(PendingRegistration pending, String code) {
        pending.setCodeHash(codes.hash("register:" + pending.getId(), code));
        pending.setCodeExpiresAt(LocalDateTime.now().plusMinutes(codeMinutes));
        pending.setAttempts(0);
    }

    private PendingRegistrationDto describe(PendingRegistration pending) {
        return new PendingRegistrationDto(pending.getId(), pending.getEmail(), pending.getCodeExpiresAt(), mail.cooldownSeconds());
    }

    private void setPassword(User user, String password) {
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
    }

    private Department requireDepartment(Long id) {
        if (id == null) {
            throw ApiException.badRequest("DEPARTMENT_REQUIRED", "Choose your hospital department");
        }
        return departments.findById(id).filter(Department::isActive)
                .orElseThrow(() -> ApiException.badRequest("DEPARTMENT_REQUIRED", "Choose an active hospital department"));
    }

    /** BCrypt reads only 72 bytes, and one Sinhala or Tamil letter takes three. */
    private static void requirePasswordFits(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw ApiException.badRequest("PASSWORD_TOO_LONG", "That password is too long. Use a shorter one.");
        }
    }

    private static String normalise(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static ApiException emailTaken() {
        return ApiException.conflict("EMAIL_TAKEN", "An account with that email already exists");
    }

    private static ApiException registrationGone() {
        return ApiException.badRequest("CODE_EXPIRED", "This sign-up is no longer available. Please register again.");
    }

    private static ApiException tooManyAttempts() {
        return ApiException.badRequest("TOO_MANY_ATTEMPTS", "Too many incorrect codes. Request a new one.");
    }

    // --------------------------------------------------------------- sessions

    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(() -> ApiException.unauthorized("INVALID_CREDENTIALS", "Email or password is incorrect"));
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw ApiException.unauthorized("INVALID_CREDENTIALS", "Email or password is incorrect");
        }
        if (!user.isActive()) {
            if ("PENDING".equals(user.getApprovalStatus())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "APPROVAL_PENDING", "Your staff application is awaiting hospital administrator approval.");
            }
            if ("REJECTED".equals(user.getApprovalStatus())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "APPLICATION_REJECTED", "Your staff application was not approved. Contact the hospital administrator.");
            }
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED",
                    "This account has been deactivated. Contact the administrator.");
        }
        Long patientId = patientRepository.findByUserId(user.getId()).map(Patient::getId).orElse(null);
        Long doctorId = doctorRepository.findByUserId(user.getId()).map(d -> d.getId()).orElse(null);
        return issueTokens(user, patientId, doctorId);
    }

    public TokenResponse refresh(String refreshToken) {
        try {
            Claims claims = jwtService.parse(refreshToken);
            if (!jwtService.isRefreshToken(claims)) {
                throw ApiException.unauthorized("REFRESH_INVALID", "That is not a refresh token");
            }
            User user = userRepository.findById(Long.valueOf(claims.getSubject()))
                    .filter(User::isActive)
                    .filter(u -> u.getTokenVersion() == jwtService.version(claims))
                    .orElseThrow(() -> ApiException.unauthorized("REFRESH_INVALID", "Session is no longer valid"));
            return new TokenResponse(jwtService.generateAccessToken(user.getId(), user.getRole().name(), user.getTokenVersion()));
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw ApiException.unauthorized("REFRESH_INVALID", "Your session has expired, please sign in again");
        }
    }

    public UserDto me(AuthUser principal) {
        User user = userRepository.findById(principal.userId())
                .orElseThrow(() -> ApiException.notFound("Account"));
        return UserDto.of(user, principal.patientId(), principal.doctorId());
    }

    @Transactional
    public UserDto updateProfile(AuthUser principal, ProfileRequest request) {
        User user = userRepository.findById(principal.userId()).orElseThrow(() -> ApiException.notFound("Account"));
        user.setName(request.name().trim());
        user.setPhone(request.phone());
        userRepository.save(user);
        return UserDto.of(user, principal.patientId(), principal.doctorId());
    }

    @Transactional
    /** Ends every other session and returns a new one for this device. */
    public AuthResponse changePassword(AuthUser principal, ChangePasswordRequest request) {
        User user = userRepository.findById(principal.userId()).orElseThrow(() -> ApiException.notFound("Account"));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw ApiException.badRequest("PASSWORD_MISMATCH", "Your current password is incorrect");
        }
        requirePasswordFits(request.newPassword());
        setPassword(user, request.newPassword());
        return issueTokens(user, principal.patientId(), principal.doctorId());
    }

    private AuthResponse issueTokens(User user, Long patientId, Long doctorId) {
        String access = jwtService.generateAccessToken(user.getId(), user.getRole().name(), user.getTokenVersion());
        String refresh = jwtService.generateRefreshToken(user.getId(), user.getTokenVersion());
        return new AuthResponse(UserDto.of(user, patientId, doctorId), access, refresh);
    }

    public User requireUser(Long id) {
        return userRepository.findById(id).orElseThrow(() -> ApiException.notFound("Account"));
    }

    public List<User> admins() {
        return userRepository.findByRoleOrderByNameAsc(Role.ADMIN);
    }
}
