package com.berkay.ordermanagementservice.controller;

import com.berkay.ordermanagementservice.dto.PaymentWebhook;
import com.berkay.ordermanagementservice.exception.NotFoundException;
import com.berkay.ordermanagementservice.repository.OrderRepository;
import com.berkay.ordermanagementservice.service.MockPaymentProvider;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

/** Plays the customer paying at the provider. Only exists in the dev profile. */
@RestController
@Profile("dev")
@RequestMapping("/api/dev/payments")
public class DevPaymentController
{
    private final OrderRepository orderRepository;
    private final MockPaymentProvider provider;

    public DevPaymentController(OrderRepository orderRepository, MockPaymentProvider provider)
    {
        this.orderRepository = orderRepository;
        this.provider = provider;
    }

    public record Result(String eventId, int webhookStatus)
    {
    }

    /** Pass the eventId of an earlier call to deliver the same event again. */
    @PostMapping("/{reference}")
    public Result pay(@PathVariable String reference, @RequestParam(defaultValue = "true") boolean succeeded,
                      @RequestParam(required = false) String eventId)
    {
        var amount = orderRepository.findTotalByPaymentReference(reference)
                .orElseThrow(() -> new NotFoundException("Payment " + reference + " not found."));
        String id = eventId != null ? eventId : "evt_" + UUID.randomUUID();
        String type = succeeded ? PaymentWebhook.SUCCEEDED : PaymentWebhook.FAILED;
        return new Result(id, provider.send(new PaymentWebhook(id, type, reference, amount)));
    }
}
