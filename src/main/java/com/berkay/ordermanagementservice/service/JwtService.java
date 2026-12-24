package com.berkay.ordermanagementservice.service;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.io.DecodingException;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.security.Key;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

@Service
public class JwtService
{
    private static final int MIN_KEY_BYTES = 32;

    private final Key key;
    private final Duration expiration;

    public JwtService(@Value("${app.jwt.secret}") String secret, @Value("${app.jwt.expiration}") Duration expiration)
    {
        this.key = Keys.hmacShaKeyFor(decode(secret));
        this.expiration = expiration;
    }

    public String generateToken(String email)
    {
        Instant now = Instant.now();
        return Jwts.builder()
                .setSubject(email)
                .setIssuedAt(Date.from(now))
                .setExpiration(Date.from(now.plus(expiration)))
                .signWith(key, SignatureAlgorithm.HS256)
                .compact();
    }

    /** Returns the email in the token, or empty if the token is malformed, expired or signed with another key. */
    public Optional<String> extractEmail(String token)
    {
        try
        {
            return Optional.ofNullable(Jwts.parserBuilder().setSigningKey(key).build()
                    .parseClaimsJws(token).getBody().getSubject());
        }
        catch (JwtException | IllegalArgumentException e)
        {
            return Optional.empty();
        }
    }

    public Duration getExpiration()
    {
        return expiration;
    }

    private static byte[] decode(String secret)
    {
        byte[] bytes;
        try
        {
            bytes = Decoders.BASE64.decode(secret);
        }
        catch (DecodingException e)
        {
            throw new IllegalStateException("JWT_SECRET must be Base64");
        }
        if (bytes.length < MIN_KEY_BYTES)
        {
            throw new IllegalStateException("JWT_SECRET must decode to at least " + MIN_KEY_BYTES + " bytes");
        }
        return bytes;
    }
}
