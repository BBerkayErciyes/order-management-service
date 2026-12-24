package com.berkay.ordermanagementservice.controller;

import com.berkay.ordermanagementservice.dto.PaymentWebhook;
import com.berkay.ordermanagementservice.exception.InvalidRequestException;
import com.berkay.ordermanagementservice.exception.InvalidSignatureException;
import com.berkay.ordermanagementservice.service.AppMetrics;
import com.berkay.ordermanagementservice.service.PaymentService;
import com.berkay.ordermanagementservice.service.WebhookSignature;
import jakarta.validation.Validator;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** Called by the payment provider, not by users. The signature takes the place of a login. */
@RestController
@RequestMapping("/api/webhooks/payments")
public class PaymentWebhookController
{
    private final WebhookSignature signature;
    private final PaymentService paymentService;
    private final JsonMapper jsonMapper;
    private final Validator validator;
    private final AppMetrics metrics;

    public PaymentWebhookController(WebhookSignature signature, PaymentService paymentService, JsonMapper jsonMapper, Validator validator, AppMetrics metrics)
    {
        this.metrics = metrics;
        this.signature = signature;
        this.paymentService = paymentService;
        this.jsonMapper = jsonMapper;
        this.validator = validator;
    }

    /** Takes the raw bytes, because the signature covers exactly what was sent. */
    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void receive(@RequestHeader(name = WebhookSignature.HEADER, required = false) String header, @RequestBody byte[] body)
    {
        try
        {
            signature.verify(header, body);
        }
        catch (InvalidSignatureException e)
        {
            metrics.webhook(AppMetrics.Webhook.REJECTED);
            throw e;
        }
        paymentService.handle(parse(body));
    }

    private PaymentWebhook parse(byte[] body)
    {
        try
        {
            PaymentWebhook event = jsonMapper.readValue(body, PaymentWebhook.class);
            if (event != null && validator.validate(event).isEmpty())
            {
                return event;
            }
        }
        catch (JacksonException e)
        {
            // Reported below
        }
        throw new InvalidRequestException("The webhook body is not a valid payment event.");
    }
}
