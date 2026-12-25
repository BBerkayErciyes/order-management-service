package com.berkay.ordermanagementservice.service;

import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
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

    @Test
    void rejectsTokenWithChangedContent()
    {
        String[] parts = service.generateToken("a@example.com").split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
        String changed = encode(payload.replace("a@example.com", "b@example.com"));

        assertThat(changed).isNotEqualTo(parts[1]);
        assertThat(service.extractEmail(parts[0] + "." + changed + "." + parts[2])).isEmpty();
    }

    @Test
    void rejectsTokenWithoutSignature()
    {
        String[] parts = service.generateToken("a@example.com").split("\\.");

        assertThat(service.extractEmail(parts[0] + "." + parts[1] + ".")).isEmpty();
        assertThat(service.extractEmail(encode("{\"alg\":\"none\"}") + "." + parts[1] + ".")).isEmpty();
    }

    private static String encode(String json)
    {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }
}
