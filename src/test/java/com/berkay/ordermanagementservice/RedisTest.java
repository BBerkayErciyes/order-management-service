package com.berkay.ordermanagementservice;

import com.berkay.ordermanagementservice.dto.OrderRequest.Item;
import com.berkay.ordermanagementservice.service.OrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class RedisTest extends IntegrationTest
{
    @Autowired
    private OrderService orderService;

    private long product;

    @BeforeEach
    void setUp()
    {
        createCustomer(USER, "ROLE_USER");
        createCustomer(ADMIN, "ROLE_ADMIN");
        jdbc.update("INSERT INTO categories (name) VALUES ('Computers')");
        product = createProduct("Laptop", "100", 10);
        jdbc.update("UPDATE products SET category_id = 1");
    }

    private ResultActions read() throws Exception
    {
        return mvc.perform(get("/api/products/" + product).with(as(USER))).andExpect(status().isOk());
    }

    private void expectStock(int stock) throws Exception
    {
        read().andExpect(jsonPath("$.stockQuantity").value(stock));
    }

    private ResultActions badLogin() throws Exception
    {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + USER + "\",\"password\":\"wrong\"}"));
    }

    @Test
    void secondReadComesFromTheCacheAndExpires() throws Exception
    {
        expectStock(10);
        jdbc.update("UPDATE products SET stock_quantity = 3");
        expectStock(10);
        assertThat(redis.getExpire("products::" + product)).isBetween(1L, 60L);
    }

    @Test
    void ordersAndCancelsEvictTheProduct() throws Exception
    {
        expectStock(10);
        Long order = orderService.placeOrder(USER, null, List.of(new Item(product, 4))).id();
        expectStock(6);
        orderService.cancelOrder(order, USER);
        expectStock(10);
    }

    @Test
    void editsRenamesAndDeletesEvictTheProduct() throws Exception
    {
        read().andExpect(jsonPath("$.category.name").value("Computers"));
        mvc.perform(put("/api/categories/1").with(as(ADMIN)).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"PCs\"}"));
        read().andExpect(jsonPath("$.category.name").value("PCs"));

        mvc.perform(put("/api/products/" + product).with(as(ADMIN)).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Laptop 2\",\"price\":90}"));
        read().andExpect(jsonPath("$.name").value("Laptop 2"));

        mvc.perform(delete("/api/products/" + product).with(as(ADMIN)));
        mvc.perform(get("/api/products/" + product).with(as(USER))).andExpect(status().isNotFound());
    }

    @Test
    void unreadableCacheEntryIsIgnored() throws Exception
    {
        redis.opsForValue().set("products::" + product, "not json");
        expectStock(10);
    }

    @Test
    void appKeepsWorkingWhileRedisHangs() throws Exception
    {
        expectStock(10);
        REDIS.getDockerClient().pauseContainerCmd(REDIS.getContainerId()).exec();
        try
        {
            expectStock(10);
            mvc.perform(post("/api/orders").with(as(USER)).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"items\":[{\"productId\":" + product + ",\"quantity\":1}]}")).andExpect(status().isCreated());
            expectStock(9);
            for (int i = 0; i < 5; i++)
            {
                badLogin().andExpect(status().isUnauthorized());
            }
            badLogin().andExpect(status().isTooManyRequests());
        }
        finally
        {
            REDIS.getDockerClient().unpauseContainerCmd(REDIS.getContainerId()).exec();
        }
    }
}
