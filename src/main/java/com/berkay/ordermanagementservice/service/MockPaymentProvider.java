package com.berkay.ordermanagementservice.service;

import com.berkay.ordermanagementservice.dto.PaymentWebhook;
import com.berkay.ordermanagementservice.entity.Payment;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;
import java.time.Clock;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/** Stands in for a real payment provider. No money is involved. */
@Component
public class MockPaymentProvider
{
    private final WebhookSignature signature;
    private final JsonMapper jsonMapper;
    private final Clock clock;
    private final Duration dueAfter;
    private final String webhookUrl;
    private final RestClient restClient = RestClient.create();

    public MockPaymentProvider(WebhookSignature signature, JsonMapper jsonMapper, Clock clock,
                               @Value("${app.payment.due-after}") Duration dueAfter,
                               @Value("${app.payment.webhook-url}") String webhookUrl)
    {
        this.signature = signature;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
        this.dueAfter = dueAfter;
        this.webhookUrl = webhookUrl;
    }

    public Payment createPayment()
    {
        return new Payment("mock_" + UUID.randomUUID(), clock.instant().plus(dueAfter).truncatedTo(ChronoUnit.MICROS));
    }

    /** Sends the event over HTTP like a real provider would, and returns the status code of the answer. */
    public int send(PaymentWebhook event)
    {
        byte[] body = jsonMapper.writeValueAsBytes(event);
        return restClient.post().uri(webhookUrl)
                .contentType(MediaType.APPLICATION_JSON)
                .header(WebhookSignature.HEADER, signature.sign(body))
                .body(body)
                .exchange((request, response) -> response.getStatusCode().value());
    }
}
