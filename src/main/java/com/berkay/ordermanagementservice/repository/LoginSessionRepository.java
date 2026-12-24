package com.berkay.ordermanagementservice.repository;

import com.berkay.ordermanagementservice.entity.LoginSession;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface LoginSessionRepository extends JpaRepository<LoginSession, UUID>
{
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from LoginSession s where s.id = :id")
    Optional<LoginSession> findByIdForUpdate(UUID id);

    @Modifying
    @Query("delete from LoginSession s where s.customer.id = :customerId and s.expiresAt < :now")
    void deleteExpired(Long customerId, Instant now);
}
