package com.meridian.hms.repository;

import com.meridian.hms.domain.PendingRegistration;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface PendingRegistrationRepository extends JpaRepository<PendingRegistration, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PendingRegistration p where p.id = :id")
    Optional<PendingRegistration> lockById(@Param("id") String id);

    @Modifying
    @Query("delete from PendingRegistration p where p.createdAt < :before")
    int deleteOlderThan(@Param("before") LocalDateTime before);
}
