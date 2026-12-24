package com.berkay.ordermanagementservice.service;

import com.berkay.ordermanagementservice.exception.InvalidSignatureException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Signs and checks webhooks. The header looks like "t=1735000000,v1=hex", where v1 is the HMAC-SHA256
 * of "t.body". The time is signed too, so a captured request can't be sent again later.
 */
@Component
public class WebhookSignature
{
    public static final String HEADER = "X-Payment-Signature";

    private static final Duration TOLERANCE = Duration.ofMinutes(5);
    private static final int MIN_SECRET_LENGTH = 32;
    private static final Pattern FORMAT = Pattern.compile("t=(\\d{1,12}),v1=([0-9a-f]{64})");

    private final SecretKeySpec key;
    private final Clock clock;

    public WebhookSignature(@Value("${app.payment.webhook-secret}") String secret, Clock clock)
    {
        if (secret.length() < MIN_SECRET_LENGTH)
        {
            throw new IllegalStateException("PAYMENT_WEBHOOK_SECRET must have at least " + MIN_SECRET_LENGTH + " characters");
        }
        this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        this.clock = clock;
    }

    public String sign(byte[] body)
    {
        long time = clock.instant().getEpochSecond();
        return "t=" + time + ",v1=" + HexFormat.of().formatHex(hmac(time, body));
    }

    public void verify(String header, byte[] body)
    {
        Matcher parts = FORMAT.matcher(header == null ? "" : header);
        if (!parts.matches())
        {
            throw new InvalidSignatureException();
        }

        long time = Long.parseLong(parts.group(1));
        boolean recent = Duration.between(Instant.ofEpochSecond(time), clock.instant()).abs().compareTo(TOLERANCE) <= 0;
        boolean genuine = MessageDigest.isEqual(hmac(time, body), HexFormat.of().parseHex(parts.group(2)));
        if (!recent || !genuine)
        {
            throw new InvalidSignatureException();
        }
    }

    private byte[] hmac(long time, byte[] body)
    {
        try
        {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            mac.update((time + ".").getBytes(StandardCharsets.US_ASCII));
            return mac.doFinal(body);
        }
        catch (GeneralSecurityException e)
        {
            throw new IllegalStateException(e);
        }
    }
}
