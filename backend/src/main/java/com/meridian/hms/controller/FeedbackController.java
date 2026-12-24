package com.meridian.hms.controller;

import com.meridian.hms.audit.Audited;
import com.meridian.hms.common.ApiException;
import com.meridian.hms.common.ApiResponse;
import com.meridian.hms.domain.Enums.FeedbackCategory;
import com.meridian.hms.domain.Enums.FeedbackStatus;
import com.meridian.hms.domain.Enums.Role;
import com.meridian.hms.domain.Feedback;
import com.meridian.hms.repository.FeedbackRepository;
import com.meridian.hms.repository.UserRepository;
import com.meridian.hms.security.AuthUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

/** Feedback and support requests. People see their own; the administrator sees and updates all. */
@RestController
@RequestMapping("/api/feedback")
public class FeedbackController {

    public record FeedbackRequest(@NotNull FeedbackCategory category,
                                  @NotBlank @Size(max = 120) String subject,
                                  @NotBlank @Size(max = 2000) String message) {
    }

    public record StatusChange(@NotNull FeedbackStatus status) {
    }

    public record FeedbackDto(Long id, String userName, Role role, FeedbackCategory category, String subject,
                              String message, FeedbackStatus status, LocalDateTime createdAt, LocalDateTime updatedAt) {
        static FeedbackDto of(Feedback f) {
            return new FeedbackDto(f.getId(), f.getUser().getName(), f.getUser().getRole(), f.getCategory(),
                    f.getSubject(), f.getMessage(), f.getStatus(), f.getCreatedAt(), f.getUpdatedAt());
        }
    }

    private final FeedbackRepository feedback;
    private final UserRepository users;

    public FeedbackController(FeedbackRepository feedback, UserRepository users) {
        this.feedback = feedback;
        this.users = users;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<FeedbackDto> create(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody FeedbackRequest request) {
        if (feedback.countByUserIdAndCreatedAtAfter(user.userId(), LocalDateTime.now().minusHours(1)) >= 20) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "FEEDBACK_LIMIT", "Please wait before sending more requests.");
        }
        Feedback item = new Feedback();
        item.setUser(users.getReferenceById(user.userId()));
        item.setCategory(request.category());
        item.setSubject(request.subject().trim());
        item.setMessage(request.message().trim());
        return ApiResponse.ok(FeedbackDto.of(feedback.save(item)));
    }

    @GetMapping("/mine")
    public ApiResponse<List<FeedbackDto>> mine(@AuthenticationPrincipal AuthUser user) {
        return ApiResponse.ok(feedback.findTop200ByUserIdOrderByCreatedAtDescIdDesc(user.userId()).stream().map(FeedbackDto::of).toList());
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<List<FeedbackDto>> all() {
        return ApiResponse.ok(feedback.findTop200ByOrderByCreatedAtDescIdDesc().stream().map(FeedbackDto::of).toList());
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Audited(action = "UPDATE_FEEDBACK_STATUS", entity = "Feedback")
    public ApiResponse<FeedbackDto> update(@PathVariable Long id, @Valid @RequestBody StatusChange change) {
        Feedback item = feedback.findById(id).orElseThrow(() -> ApiException.notFound("Feedback"));
        item.setStatus(change.status());
        item.setUpdatedAt(LocalDateTime.now());
        return ApiResponse.ok(FeedbackDto.of(feedback.save(item)));
    }
}
