package com.berkay.ordermanagementservice.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
import java.util.UUID;

/** One login. The refresh token changes on every use, the session stays the same. */
@Entity
@Table(name="login_sessions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LoginSession
{
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id")
    private Customer customer;

    /** SHA-256 of the current refresh token's secret. */
    @Setter
    private String tokenHash;
    private Instant expiresAt;

    public LoginSession(Customer customer, String tokenHash, Instant expiresAt)
    {
        this.id = UUID.randomUUID();
        this.customer = customer;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
    }
}
