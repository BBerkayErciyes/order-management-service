package com.berkay.ordermanagementservice.service;

import com.berkay.ordermanagementservice.entity.Customer;
import com.berkay.ordermanagementservice.entity.LoginSession;
import com.berkay.ordermanagementservice.exception.InvalidRefreshTokenException;
import com.berkay.ordermanagementservice.repository.CustomerRepository;
import com.berkay.ordermanagementservice.repository.LoginSessionRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

/** Refresh tokens look like "sessionId.secret". Each one works once. */
@Service
public class RefreshTokenService
{
    private static final int SECRET_BYTES = 32;

    private final LoginSessionRepository sessionRepository;
    private final CustomerRepository customerRepository;
    private final Duration expiration;
    private final SecureRandom random = new SecureRandom();

    public RefreshTokenService(LoginSessionRepository sessionRepository, CustomerRepository customerRepository,
                               @Value("${app.refresh-token.expiration}") Duration expiration)
    {
        this.sessionRepository = sessionRepository;
        this.customerRepository = customerRepository;
        this.expiration = expiration;
    }

    public record Rotated(String email, String refreshToken)
    {
    }

    private record Token(UUID sessionId, String secret)
    {
        static Optional<Token> parse(String value)
        {
            String[] parts = value.split("\\.", 2);
            try
            {
                return parts.length == 2 ? Optional.of(new Token(UUID.fromString(parts[0]), parts[1])) : Optional.empty();
            }
            catch (IllegalArgumentException e)
            {
                return Optional.empty();
            }
        }
    }

    @Transactional
    public String startSession(String email)
    {
        Customer customer = customerRepository.findByEmail(email).orElseThrow(InvalidRefreshTokenException::new);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        sessionRepository.deleteExpired(customer.getId(), now);

        String secret = newSecret();
        LoginSession session = sessionRepository.save(new LoginSession(customer, hash(secret), now.plus(expiration)));
        return session.getId() + "." + secret;
    }

    /**
     * Swaps the token for a new one. An old token means it was stolen or used twice, and we can't tell
     * who holds the current one, so the whole session ends. That delete has to survive the exception.
     */
    @Transactional(noRollbackFor = InvalidRefreshTokenException.class)
    public Rotated rotate(String refreshToken)
    {
        Token token = Token.parse(refreshToken).orElseThrow(InvalidRefreshTokenException::new);
        LoginSession session = sessionRepository.findByIdForUpdate(token.sessionId()).orElseThrow(InvalidRefreshTokenException::new);

        if (!isCurrent(session, token) || session.getExpiresAt().isBefore(Instant.now()))
        {
            sessionRepository.delete(session);
            throw new InvalidRefreshTokenException();
        }

        String secret = newSecret();
        session.setTokenHash(hash(secret));
        return new Rotated(session.getCustomer().getEmail(), session.getId() + "." + secret);
    }

    /** Unknown tokens are ignored: the caller is logged out either way. */
    @Transactional
    public void endSession(String refreshToken)
    {
        Token.parse(refreshToken)
                .flatMap(token -> sessionRepository.findByIdForUpdate(token.sessionId()))
                .ifPresent(sessionRepository::delete);
    }

    private static boolean isCurrent(LoginSession session, Token token)
    {
        return MessageDigest.isEqual(session.getTokenHash().getBytes(StandardCharsets.US_ASCII),
                hash(token.secret()).getBytes(StandardCharsets.US_ASCII));
    }

    private String newSecret()
    {
        byte[] bytes = new byte[SECRET_BYTES];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** A plain hash is enough: the secret is 32 random bytes, so it can't be guessed like a password. */
    private static String hash(String secret)
    {
        try
        {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(secret.getBytes(StandardCharsets.UTF_8)));
        }
        catch (NoSuchAlgorithmException e)
        {
            throw new IllegalStateException(e);
        }
    }
}
