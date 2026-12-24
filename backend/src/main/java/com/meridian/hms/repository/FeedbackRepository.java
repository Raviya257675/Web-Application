package com.meridian.hms.repository;

import com.meridian.hms.domain.Feedback;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FeedbackRepository extends JpaRepository<Feedback, Long> {

    List<Feedback> findTop200ByOrderByCreatedAtDescIdDesc();

    List<Feedback> findTop200ByUserIdOrderByCreatedAtDescIdDesc(Long userId);

    long countByUserIdAndCreatedAtAfter(Long userId, java.time.LocalDateTime after);
}
