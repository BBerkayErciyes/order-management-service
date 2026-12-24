package com.berkay.ordermanagementservice.service;

import com.berkay.ordermanagementservice.enums.OrderStatus;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Business counters. All of them start at zero, so graphs work before the first event. */
@Component
public class AppMetrics
{
    public enum Webhook { PROCESSED, DUPLICATE, REJECTED }

    public enum Login { SUCCESS, FAILED, BLOCKED }

    private final MeterRegistry registry;

    public AppMetrics(MeterRegistry registry)
    {
        this.registry = registry;
        for (OrderStatus status : OrderStatus.values()) orders(status);
        for (Webhook result : Webhook.values()) webhooks(result);
        for (Login result : Login.values()) logins(result);
        refunds();
    }

    public void orderChangedTo(OrderStatus status)
    {
        afterCommit(orders(status));
    }

    public void webhook(Webhook result)
    {
        afterCommit(webhooks(result));
    }

    public void login(Login result)
    {
        logins(result).increment();
    }

    public void refundDue()
    {
        afterCommit(refunds());
    }

    private Counter orders(OrderStatus status)
    {
        return registry.counter("orders.status.changes", "to", status.name());
    }

    private Counter webhooks(Webhook result)
    {
        return registry.counter("payments.webhooks", "result", result.name());
    }

    private Counter logins(Login result)
    {
        return registry.counter("logins", "result", result.name());
    }

    private Counter refunds()
    {
        return registry.counter("payments.refunds.due");
    }

    /** What is rolled back must not be counted. */
    private static void afterCommit(Counter counter)
    {
        if (!TransactionSynchronizationManager.isSynchronizationActive())
        {
            counter.increment();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization()
        {
            @Override
            public void afterCommit()
            {
                counter.increment();
            }
        });
    }
}
