package com.meridian.hms.controller;

import com.meridian.hms.common.ApiResponse;
import com.meridian.hms.dto.Dtos.AuthResponse;
import com.meridian.hms.dto.Dtos.PendingRegistrationDto;
import com.meridian.hms.dto.Dtos.TokenResponse;
import com.meridian.hms.dto.Dtos.UserDto;
import com.meridian.hms.dto.Requests.ChangePasswordRequest;
import com.meridian.hms.dto.Requests.ForgotPasswordRequest;
import com.meridian.hms.dto.Requests.LoginRequest;
import com.meridian.hms.dto.Requests.ProfileRequest;
import com.meridian.hms.dto.Requests.RefreshRequest;
import com.meridian.hms.dto.Requests.RegisterRequest;
import com.meridian.hms.dto.Requests.ResendRequest;
import com.meridian.hms.dto.Requests.ResetPasswordRequest;
import com.meridian.hms.dto.Requests.VerifyRegistrationRequest;
import com.meridian.hms.security.AuthUser;
import com.meridian.hms.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ApiResponse<PendingRegistrationDto> register(@Valid @RequestBody RegisterRequest request) {
        return ApiResponse.ok(authService.register(request));
    }

    @PostMapping("/register/verify")
    public ApiResponse<UserDto> verify(@Valid @RequestBody VerifyRegistrationRequest request) {
        return ApiResponse.ok(authService.verifyRegistration(request.registrationId(), request.code()));
    }

    @PostMapping("/register/resend")
    public ApiResponse<PendingRegistrationDto> resend(@Valid @RequestBody ResendRequest request) {
        return ApiResponse.ok(authService.resendRegistrationCode(request.registrationId()));
    }

    @PostMapping("/password/forgot")
    public ApiResponse<Map<String, String>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        authService.forgotPassword(request.email());
        return ApiResponse.ok(Map.of("message", "If an account uses that email address, a code is on its way."));
    }

    @PostMapping("/password/reset")
    public ApiResponse<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
        return ApiResponse.ok(null);
    }

    @PostMapping("/login")
    public ApiResponse<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.ok(authService.login(request));
    }

    @PostMapping("/refresh")
    public ApiResponse<TokenResponse> refresh(@Valid @RequestBody RefreshRequest request) {
        return ApiResponse.ok(authService.refresh(request.refreshToken()));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout() {
        return ApiResponse.ok(null);
    }

    @GetMapping("/me")
    public ApiResponse<UserDto> me(@AuthenticationPrincipal AuthUser user) {
        return ApiResponse.ok(authService.me(user));
    }

    @PatchMapping("/profile")
    public ApiResponse<UserDto> updateProfile(@AuthenticationPrincipal AuthUser user,
                                              @Valid @RequestBody ProfileRequest request) {
        return ApiResponse.ok(authService.updateProfile(user, request));
    }

    @PatchMapping("/password")
    public ApiResponse<AuthResponse> changePassword(@AuthenticationPrincipal AuthUser user,
                                            @Valid @RequestBody ChangePasswordRequest request) {
        return ApiResponse.ok(authService.changePassword(user, request));
    }
}
