package com.berkay.ordermanagementservice;

import com.berkay.ordermanagementservice.dto.OrderRequest.Item;
import com.berkay.ordermanagementservice.service.OrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class OrderIdempotencyTest extends IntegrationTest
{
    private static final String OTHER = "other@example.com";

    @Autowired
    private OrderService orderService;

    private long product;

    @BeforeEach
    void setUp()
    {
        createCustomer(USER, "ROLE_USER");
        createCustomer(OTHER, "ROLE_USER");
        product = createProduct("Laptop", "100", 10);
    }

    private ResultActions order(String email, String key, int quantity) throws Exception
    {
        return mvc.perform(post("/api/orders").with(as(email)).header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"items\":[{\"productId\":" + product + ",\"quantity\":" + quantity + "}]}"));
    }

    private int orders()
    {
        return jdbc.queryForObject("SELECT count(*) FROM orders", Integer.class);
    }

    @Test
    void repeatingARequestReturnsTheFirstOrder() throws Exception
    {
        order(USER, "key-1", 2).andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(1));
        order(USER, "key-1", 2).andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/orders/1"))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.items[0].quantity").value(2));
        assertThat(orders()).isEqualTo(1);
        assertThat(stockOf(product)).isEqualTo(8);
    }

    @Test
    void sameKeyWithAnotherOrderIsRejected() throws Exception
    {
        order(USER, "key-1", 2);
        order(USER, "key-1", 3).andExpect(status().is(422))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
        assertThat(stockOf(product)).isEqualTo(8);
    }

    @Test
    void keysBelongToOneCustomer() throws Exception
    {
        order(USER, "key-1", 1).andExpect(jsonPath("$.customerId").value(1));
        order(OTHER, "key-1", 1).andExpect(status().isCreated()).andExpect(jsonPath("$.customerId").value(2));
        assertThat(orders()).isEqualTo(2);
    }

    @Test
    void aFailedOrderDoesNotUseUpTheKey() throws Exception
    {
        order(USER, "key-1", 11).andExpect(status().isConflict());
        jdbc.update("UPDATE products SET stock_quantity = 20");
        order(USER, "key-1", 11).andExpect(status().isCreated());
    }

    @Test
    void rejectsBadKeys() throws Exception
    {
        order(USER, "", 1).andExpect(status().isBadRequest());
        order(USER, "x".repeat(101), 1).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("idempotencyKey"));
    }

    @Test
    void parallelRequestsWithOneKeyCreateOneOrder() throws Exception
    {
        Set<Long> ids = ConcurrentHashMap.newKeySet();

        List<Throwable> results = Concurrently.run(20, i ->
                ids.add(orderService.placeOrder(USER, "key-1", List.of(new Item(product, 1))).id()));

        assertThat(results).containsOnlyNulls();
        assertThat(ids).hasSize(1);
        assertThat(orders()).isEqualTo(1);
        assertThat(stockOf(product)).isEqualTo(9);
    }

    @Test
    void ordersWithAndWithoutAKeyDoNotDeadlock() throws Exception
    {
        jdbc.update("UPDATE products SET stock_quantity = 100");

        List<Throwable> results = Concurrently.run(30, i ->
                orderService.placeOrder(USER, i % 2 == 0 ? "key-" + i : null, List.of(new Item(product, 1))));

        assertThat(results).containsOnlyNulls();
        assertThat(stockOf(product)).isEqualTo(70);
    }
}
