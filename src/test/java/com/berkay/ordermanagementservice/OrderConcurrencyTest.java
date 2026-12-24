package com.berkay.ordermanagementservice;

import com.berkay.ordermanagementservice.dto.OrderRequest.Item;
import com.berkay.ordermanagementservice.enums.OrderStatus;
import com.berkay.ordermanagementservice.exception.InsufficientStockException;
import com.berkay.ordermanagementservice.exception.InvalidOrderStatusException;
import com.berkay.ordermanagementservice.service.OrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.IntConsumer;

import static org.assertj.core.api.Assertions.assertThat;

class OrderConcurrencyTest extends IntegrationTest
{
    @Autowired
    private OrderService orderService;

    @BeforeEach
    void setUp()
    {
        createCustomer(USER, "ROLE_USER");
    }

    /** Starts all calls at the same moment and returns what each one threw, or null if it succeeded. */
    private static List<Throwable> runTogether(int calls, IntConsumer action) throws Exception
    {
        ExecutorService pool = Executors.newFixedThreadPool(calls);
        CyclicBarrier start = new CyclicBarrier(calls);
        try
        {
            List<Future<Throwable>> futures = new ArrayList<>();
            for (int i = 0; i < calls; i++)
            {
                int n = i;
                futures.add(pool.submit(() ->
                {
                    start.await(10, TimeUnit.SECONDS);
                    try
                    {
                        action.accept(n);
                        return null;
                    }
                    catch (RuntimeException e)
                    {
                        return e;
                    }
                }));
            }
            List<Throwable> results = new ArrayList<>();
            for (Future<Throwable> future : futures)
            {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        }
        finally
        {
            pool.shutdownNow();
        }
    }

    @Test
    void neverSellsMoreThanTheStock() throws Exception
    {
        long product = createProduct("Laptop", "100", 10);

        List<Throwable> results = runTogether(30, i -> orderService.placeOrder(USER, List.of(new Item(product, 1))));

        assertThat(results).filteredOn(r -> r == null).hasSize(10);
        assertThat(results).filteredOn(r -> r != null).hasSize(20).allMatch(InsufficientStockException.class::isInstance);
        assertThat(stockOf(product)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM orders", Integer.class)).isEqualTo(10);
    }

    @Test
    void ordersForTheSameProductsInOppositeOrderDoNotDeadlock() throws Exception
    {
        long a = createProduct("A", "1", 100);
        long b = createProduct("B", "1", 100);

        List<Throwable> results = runTogether(30, i -> orderService.placeOrder(USER, i % 2 == 0
                ? List.of(new Item(a, 1), new Item(b, 1))
                : List.of(new Item(b, 1), new Item(a, 1))));

        assertThat(results).containsOnlyNulls();
        assertThat(stockOf(a)).isEqualTo(70);
        assertThat(stockOf(b)).isEqualTo(70);
    }

    @Test
    void concurrentCancelsReturnTheStockOnce() throws Exception
    {
        long product = createProduct("Laptop", "100", 5);
        Long order = orderService.placeOrder(USER, List.of(new Item(product, 3))).id();

        List<Throwable> results = runTogether(10, i -> orderService.cancelOrder(order, USER));

        assertThat(results).filteredOn(r -> r == null).hasSize(1);
        assertThat(results).filteredOn(r -> r != null).allMatch(InvalidOrderStatusException.class::isInstance);
        assertThat(stockOf(product)).isEqualTo(5);
    }

    @Test
    void cancelAndShipCannotBothSucceed() throws Exception
    {
        long product = createProduct("Laptop", "100", 5);
        Long order = orderService.placeOrder(USER, List.of(new Item(product, 3))).id();
        orderService.updateOrderStatus(order, OrderStatus.APPROVED);

        List<Throwable> results = runTogether(2, i -> orderService.updateOrderStatus(order, i == 0 ? OrderStatus.CANCELLED : OrderStatus.SHIPPED));

        assertThat(results).filteredOn(r -> r == null).hasSize(1);
        assertThat(stockOf(product)).isEqualTo(results.get(0) == null ? 5 : 2);
    }
}
