package com.berkay.ordermanagementservice.service;

import com.berkay.ordermanagementservice.dto.PaymentWebhook;
import com.berkay.ordermanagementservice.entity.Order;
import com.berkay.ordermanagementservice.entity.PaymentEvent;
import com.berkay.ordermanagementservice.enums.PaymentStatus;
import com.berkay.ordermanagementservice.exception.InvalidRequestException;
import com.berkay.ordermanagementservice.exception.NotFoundException;
import com.berkay.ordermanagementservice.repository.OrderRepository;
import com.berkay.ordermanagementservice.repository.PaymentEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentService
{
    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final OrderRepository orderRepository;
    private final PaymentEventRepository eventRepository;
    private final AppMetrics metrics;

    public PaymentService(OrderRepository orderRepository, PaymentEventRepository eventRepository, AppMetrics metrics)
    {
        this.metrics = metrics;
        this.orderRepository = orderRepository;
        this.eventRepository = eventRepository;
    }

    /** Safe to call again with the same event. The order lock makes copies that arrive together wait for each other. */
    @Transactional
    public void handle(PaymentWebhook event)
    {
        Order order = orderRepository.findIdByPaymentReference(event.reference())
                .flatMap(orderRepository::findByIdForUpdate)
                .orElseThrow(() -> new NotFoundException("Payment " + event.reference() + " not found."));

        if (eventRepository.existsById(event.id()))
        {
            log.info("Payment event {} was already processed", event.id());
            metrics.webhook(AppMetrics.Webhook.DUPLICATE);
            return;
        }
        eventRepository.save(new PaymentEvent(event.id(), order, event.type()));
        metrics.webhook(AppMetrics.Webhook.PROCESSED);

        switch (event.type())
        {
            case PaymentWebhook.SUCCEEDED -> paymentReceived(order, event);
            // The order stays open, so the customer can try again until it expires.
            case PaymentWebhook.FAILED -> log.info("Payment for order {} failed", order.getId());
            default -> log.info("Ignoring payment event type {}", event.type());
        }
    }

    private void paymentReceived(Order order, PaymentWebhook event)
    {
        if (order.getTotalPrice().compareTo(event.amount()) != 0)
        {
            throw new InvalidRequestException("The amount does not match the order.");
        }

        PaymentStatus before = order.getPayment().getStatus();
        order.paymentReceived();
        PaymentStatus after = order.getPayment().getStatus();
        if (after == before)
        {
            return;
        }
        if (after == PaymentStatus.PAID)
        {
            metrics.orderChangedTo(order.getStatus());
        }
        else
        {
            metrics.refundDue();
            log.warn("Order {} was paid after it ended, a refund is due", order.getId());
        }
    }
}
