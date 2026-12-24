package com.berkay.ordermanagementservice.service;

import com.berkay.ordermanagementservice.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.time.Clock;

/** Expires unpaid orders. Several instances can run it at once: the order lock lets only one of them act. */
@Component
public class OrderExpiryJob
{
    private static final Logger log = LoggerFactory.getLogger(OrderExpiryJob.class);
    private static final Limit BATCH = Limit.of(200);

    private final OrderRepository orderRepository;
    private final OrderService orderService;
    private final Clock clock;

    public OrderExpiryJob(OrderRepository orderRepository, OrderService orderService, Clock clock)
    {
        this.orderRepository = orderRepository;
        this.orderService = orderService;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${app.payment.expiry-interval}", initialDelayString = "${app.payment.expiry-interval}")
    public void expireUnpaidOrders()
    {
        for (Long id : orderRepository.findUnpaidDueBefore(clock.instant(), BATCH))
        {
            try
            {
                orderService.expireOrder(id);
            }
            catch (RuntimeException e)
            {
                // One bad order must not keep the others from expiring. The next run tries it again.
                log.error("Could not expire order {}", id, e);
            }
        }
    }
}
