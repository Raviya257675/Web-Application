package com.meridian.hms.repository;

import com.meridian.hms.domain.EmailSend;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

public interface EmailSendRepository extends JpaRepository<EmailSend, Long> {

    long countByEmailAndRequestedTrueAndSentAtAfter(String email, LocalDateTime after);

    long countBySentAtAfter(LocalDateTime after);

    @Modifying
    @Query("delete from EmailSend e where e.sentAt < :before")
    int deleteOlderThan(@Param("before") LocalDateTime before);
}
