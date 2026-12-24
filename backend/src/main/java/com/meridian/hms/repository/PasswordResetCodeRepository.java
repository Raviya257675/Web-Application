package com.meridian.hms.repository;

import com.meridian.hms.domain.PasswordResetCode;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface PasswordResetCodeRepository extends JpaRepository<PasswordResetCode, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from PasswordResetCode c where c.userId = :id")
    Optional<PasswordResetCode> lockById(@Param("id") Long id);
}
