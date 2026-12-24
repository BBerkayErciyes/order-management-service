package com.berkay.ordermanagementservice;

import com.berkay.ordermanagementservice.dto.OrderRequest.Item;
import com.berkay.ordermanagementservice.dto.OrderResponse;
import com.berkay.ordermanagementservice.dto.PaymentWebhook;
import com.berkay.ordermanagementservice.service.OrderExpiryJob;
import com.berkay.ordermanagementservice.service.OrderService;
import com.berkay.ordermanagementservice.service.PaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PaymentTest extends IntegrationTest
{
    @Autowired
    private OrderService orderService;
    @Autowired
    private PaymentService paymentService;
    @Autowired
    private OrderExpiryJob expiryJob;

    private long product;
    private OrderResponse order;

    @BeforeEach
    void setUp()
    {
        createCustomer(USER, "ROLE_USER");
        createCustomer(ADMIN, "ROLE_ADMIN");
        product = createProduct("Laptop", "99.90", 10);
        order = orderService.placeOrder(USER, null, List.of(new Item(product, 2)));
    }

    private String event(String id, String type, String amount)
    {
        return "{\"id\":\"%s\",\"type\":\"%s\",\"reference\":\"%s\",\"amount\":%s}".formatted(id, type, order.payment().reference(), amount);
    }

    private ResultActions send(String body) throws Exception
    {
        return webhook(body, signature.sign(body.getBytes()));
    }

    private void expectState(String orderStatus, String paymentStatus, int stock)
    {
        assertThat(jdbc.queryForMap("SELECT status, payment_status FROM orders")).containsValues(orderStatus, paymentStatus);
        assertThat(stockOf(product)).isEqualTo(stock);
    }

    private void makeOverdue()
    {
        jdbc.update("UPDATE orders SET payment_due_at = now() - interval '1 second'");
    }

    private int count(String sql)
    {
        return jdbc.queryForObject("SELECT count(*) FROM " + sql, Integer.class);
    }

    @Test
    void newOrderWaitsForPayment()
    {
        assertThat(order.payment().reference()).startsWith("mock_");
        expectState("NEW", "PENDING", 8);
    }

    @Test
    void webhookMarksTheOrderPaid() throws Exception
    {
        send(event("evt-1", PaymentWebhook.SUCCEEDED, "199.80")).andExpect(status().isNoContent());
        expectState("PAID", "PAID", 8);
        mvc.perform(get("/api/orders/1/history").with(as(USER)))
                .andExpect(jsonPath("$[1].to").value("PAID"))
                .andExpect(jsonPath("$[1].changedBy").value("PAYMENT_PROVIDER"));
    }

    @Test
    void repeatedEventHasOneEffect() throws Exception
    {
        String body = event("evt-1", PaymentWebhook.SUCCEEDED, "199.80");
        send(body).andExpect(status().isNoContent());
        send(body).andExpect(status().isNoContent());
        send(event("evt-2", PaymentWebhook.SUCCEEDED, "199.80")).andExpect(status().isNoContent());
        expectState("PAID", "PAID", 8);
        assertThat(count("order_status_changes WHERE to_status = 'PAID'")).isEqualTo(1);
    }

    @Test
    void refusesForgedOrChangedWebhooks() throws Exception
    {
        String body = event("evt-1", PaymentWebhook.SUCCEEDED, "199.80");
        String valid = signature.sign(body.getBytes());

        webhook(body, null).andExpect(status().isUnauthorized()).andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
        webhook(body, "t=1,v1=" + "0".repeat(64)).andExpect(status().isUnauthorized());
        webhook(body.replace("evt-1", "evt-9"), valid).andExpect(status().isUnauthorized());
        webhook(body, valid.replaceFirst("t=\\d+", "t=1700000000")).andExpect(status().isUnauthorized());
        expectState("NEW", "PENDING", 8);
    }

    @Test
    void refusesEventsThatDoNotFit() throws Exception
    {
        send(event("evt-1", PaymentWebhook.SUCCEEDED, "1.00")).andExpect(status().isBadRequest());
        send("{\"id\":\"x\"}").andExpect(status().isBadRequest());
        send("null").andExpect(status().isBadRequest());
        send("oops").andExpect(status().isBadRequest());
        send(event("evt-1", PaymentWebhook.SUCCEEDED, "199.80").replace("mock_", "other_")).andExpect(status().isNotFound());
        assertThat(count("payment_events")).isZero();
        expectState("NEW", "PENDING", 8);
    }

    @Test
    void failedPaymentCanBeTriedAgain() throws Exception
    {
        send(event("evt-1", PaymentWebhook.FAILED, "199.80")).andExpect(status().isNoContent());
        send(event("evt-2", "payment.unknown", "199.80")).andExpect(status().isNoContent());
        expectState("NEW", "PENDING", 8);
        send(event("evt-3", PaymentWebhook.SUCCEEDED, "199.80"));
        expectState("PAID", "PAID", 8);
    }

    @Test
    void unpaidOrderExpiresAndReturnsTheStock() throws Exception
    {
        expiryJob.expireUnpaidOrders();
        expectState("NEW", "PENDING", 8);

        makeOverdue();
        expiryJob.expireUnpaidOrders();
        expiryJob.expireUnpaidOrders();
        expectState("EXPIRED", "VOID", 10);
        mvc.perform(get("/api/orders/1/history").with(as(USER))).andExpect(jsonPath("$[1].changedBy").value("SYSTEM"));
    }

    @Test
    void paidOrderDoesNotExpire() throws Exception
    {
        send(event("evt-1", PaymentWebhook.SUCCEEDED, "199.80"));
        makeOverdue();
        expiryJob.expireUnpaidOrders();
        orderService.expireOrder(order.id());
        expectState("PAID", "PAID", 8);
    }

    @Test
    void paymentAfterExpiryIsDueForRefund() throws Exception
    {
        makeOverdue();
        expiryJob.expireUnpaidOrders();
        send(event("evt-1", PaymentWebhook.SUCCEEDED, "199.80")).andExpect(status().isNoContent());
        expectState("EXPIRED", "REFUND_DUE", 10);
    }

    @Test
    void cancellingAPaidOrderIsDueForRefund() throws Exception
    {
        send(event("evt-1", PaymentWebhook.SUCCEEDED, "199.80"));
        orderService.cancelOrder(order.id(), USER);
        expectState("CANCELLED", "REFUND_DUE", 10);
    }

    @Test
    void adminCannotSkipThePayment() throws Exception
    {
        for (String status : List.of("PAID", "EXPIRED", "APPROVED"))
        {
            mvc.perform(patch("/api/orders/1/status?status=" + status).with(as(ADMIN))).andExpect(status().isConflict());
        }
        expectState("NEW", "PENDING", 8);
    }

    @Test
    void copiesOfAnEventArrivingTogetherCountOnce() throws Exception
    {
        var event = new PaymentWebhook("evt-1", PaymentWebhook.SUCCEEDED, order.payment().reference(), new BigDecimal("199.80"));
        assertThat(Concurrently.run(10, i -> paymentService.handle(event))).containsOnlyNulls();
        assertThat(count("payment_events")).isEqualTo(1);
        assertThat(count("order_status_changes WHERE to_status = 'PAID'")).isEqualTo(1);
    }

    @RepeatedTest(5)
    void paymentAndExpiryAtTheSameTimeEndInOneConsistentState() throws Exception
    {
        makeOverdue();
        var event = new PaymentWebhook("evt-1", PaymentWebhook.SUCCEEDED, order.payment().reference(), new BigDecimal("199.80"));

        assertThat(Concurrently.run(6, i ->
        {
            if (i % 2 == 0) paymentService.handle(event);
            else orderService.expireOrder(order.id());
        })).containsOnlyNulls();

        if (count("orders WHERE status = 'PAID'") == 1)
        {
            expectState("PAID", "PAID", 8);
        }
        else
        {
            expectState("EXPIRED", "REFUND_DUE", 10);
        }
    }
}
