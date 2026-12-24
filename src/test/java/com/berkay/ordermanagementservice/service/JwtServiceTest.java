package com.berkay.ordermanagementservice.service;

import org.junit.jupiter.api.Test;
import java.time.Duration;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest
{
    private static final String KEY = Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes());
    private static final String OTHER_KEY = Base64.getEncoder().encodeToString("fedcba9876543210fedcba9876543210".getBytes());

    private final JwtService service = new JwtService(KEY, Duration.ofHours(1));

    @Test
    void readsBackTheEmail()
    {
        assertThat(service.extractEmail(service.generateToken("a@example.com"))).contains("a@example.com");
    }

    @Test
    void rejectsExpiredToken()
    {
        String expired = new JwtService(KEY, Duration.ofMinutes(-1)).generateToken("a@example.com");
        assertThat(service.extractEmail(expired)).isEmpty();
    }

    @Test
    void rejectsTokenSignedWithAnotherKey()
    {
        String forged = new JwtService(OTHER_KEY, Duration.ofHours(1)).generateToken("a@example.com");
        assertThat(service.extractEmail(forged)).isEmpty();
    }

    @Test
    void rejectsGarbage()
    {
        assertThat(service.extractEmail("junk")).isEmpty();
        assertThat(service.extractEmail("")).isEmpty();
    }

    @Test
    void refusesMissingOrShortKeys()
    {
        assertThatThrownBy(() -> new JwtService("", Duration.ofHours(1))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtService("c2hvcnQ=", Duration.ofHours(1)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("32 bytes");
    }
}
