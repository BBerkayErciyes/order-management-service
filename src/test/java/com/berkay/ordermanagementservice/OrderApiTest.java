package com.berkay.ordermanagementservice;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class OrderApiTest extends IntegrationTest
{
    private static final String OTHER = "other@example.com";

    private long laptop;
    private long mouse;

    @BeforeEach
    void setUp()
    {
        createCustomer(USER, "ROLE_USER");
        createCustomer(OTHER, "ROLE_USER");
        createCustomer(ADMIN, "ROLE_ADMIN");
        laptop = createProduct("Laptop", "999.90", 10);
        mouse = createProduct("Mouse", "30", 5);
    }

    private ResultActions order(String email, String items) throws Exception
    {
        return mvc.perform(post("/api/orders").with(as(email)).contentType(MediaType.APPLICATION_JSON).content("{\"items\":[" + items + "]}"));
    }

    private static String item(long productId, int quantity)
    {
        return "{\"productId\":" + productId + ",\"quantity\":" + quantity + "}";
    }

    private ResultActions setStatus(String status) throws Exception
    {
        return mvc.perform(patch("/api/orders/1/status?status=" + status).with(as(ADMIN)));
    }

    private int count(String table)
    {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    @Test
    void placesAnOrderWithSeveralItems() throws Exception
    {
        order(USER, item(laptop, 2) + "," + item(mouse, 1))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/orders/1"))
                .andExpect(jsonPath("$.customerId").value(1))
                .andExpect(jsonPath("$.status").value("NEW"))
                .andExpect(jsonPath("$.totalPrice").value(2029.80))
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.items[0].productName").value("Laptop"))
                .andExpect(jsonPath("$.items[0].lineTotal").value(1999.80));
        assertThat(stockOf(laptop)).isEqualTo(8);
        assertThat(stockOf(mouse)).isEqualTo(4);
    }

    @Test
    void customerIdInTheBodyIsIgnored() throws Exception
    {
        mvc.perform(post("/api/orders").with(as(USER)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":2,\"items\":[" + item(mouse, 1) + "]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customerId").value(1));
    }

    @Test
    void insufficientStockChangesNothing() throws Exception
    {
        order(USER, item(laptop, 1) + "," + item(mouse, 6))
                .andExpect(status().isConflict())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Insufficient stock"));
        assertThat(stockOf(laptop)).isEqualTo(10);
        assertThat(count("orders")).isZero();
    }

    @Test
    void failureAfterTheOrderIsWrittenRollsEverythingBack() throws Exception
    {
        // The order rows are inserted before the stock update, so failing the update proves the rollback.
        jdbc.execute("""
                CREATE FUNCTION fail_mouse() RETURNS trigger AS $$ BEGIN
                    IF NEW.name = 'Mouse' THEN RAISE EXCEPTION 'test failure'; END IF; RETURN NEW;
                END $$ LANGUAGE plpgsql;
                CREATE TRIGGER fail_mouse BEFORE UPDATE ON products FOR EACH ROW EXECUTE FUNCTION fail_mouse()""");
        try
        {
            order(USER, item(laptop, 1) + "," + item(mouse, 1))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.detail").value("Something went wrong."));
        }
        finally
        {
            jdbc.execute("DROP FUNCTION fail_mouse() CASCADE");
        }
        assertThat(stockOf(laptop)).isEqualTo(10);
        assertThat(count("orders")).isZero();
        assertThat(count("order_items")).isZero();
    }

    @Test
    void rejectsBadOrders() throws Exception
    {
        order(USER, "").andExpect(status().isBadRequest());
        order(USER, "null").andExpect(status().isBadRequest());
        order(USER, item(mouse, 0)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("items[0].quantity"));
        order(USER, item(999, 1)).andExpect(status().isNotFound());
    }

    @Test
    void cancelReturnsTheStockOnlyOnce() throws Exception
    {
        order(USER, item(laptop, 2) + "," + item(mouse, 1));
        mvc.perform(put("/api/orders/1/cancel").with(as(USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        mvc.perform(put("/api/orders/1/cancel").with(as(USER))).andExpect(status().isConflict());
        assertThat(stockOf(laptop)).isEqualTo(10);
        assertThat(stockOf(mouse)).isEqualTo(5);
    }

    @Test
    void adminCancelAlsoReturnsTheStock() throws Exception
    {
        order(USER, item(mouse, 3));
        setStatus("CANCELLED").andExpect(status().isOk());
        assertThat(stockOf(mouse)).isEqualTo(5);
    }

    @Test
    void statusFollowsTheAllowedPath() throws Exception
    {
        order(USER, item(mouse, 1));
        payOrder(1);
        setStatus("SHIPPED").andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Invalid order status"));
        setStatus("APPROVED").andExpect(status().isOk());
        setStatus("SHIPPED").andExpect(status().isOk());
        mvc.perform(put("/api/orders/1/cancel").with(as(USER))).andExpect(status().isConflict());
        setStatus("DELIVERED").andExpect(status().isOk());
        setStatus("NEW").andExpect(status().isConflict());
        setStatus("LOST").andExpect(status().isBadRequest());
        assertThat(stockOf(mouse)).isEqualTo(4);
    }

    @Test
    void customersSeeOnlyTheirOwnOrders() throws Exception
    {
        order(USER, item(mouse, 1));
        order(OTHER, item(mouse, 1));

        mvc.perform(get("/api/orders/1").with(as(USER))).andExpect(status().isOk());
        mvc.perform(get("/api/orders/2").with(as(USER))).andExpect(status().isNotFound());
        mvc.perform(put("/api/orders/2/cancel").with(as(USER))).andExpect(status().isNotFound());
        mvc.perform(get("/api/orders").with(as(USER)))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(1));
        mvc.perform(get("/api/orders/admin/all?size=1").with(as(ADMIN)))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(2));
    }

    @Test
    void fractionalQuantityIsRejectedInsteadOfRoundedDown() throws Exception
    {
        order(USER, "{\"productId\":" + mouse + ",\"quantity\":1.9}").andExpect(status().isBadRequest());
        assertThat(stockOf(mouse)).isEqualTo(5);
    }

    @Test
    void historyShowsWhoChangedTheStatus() throws Exception
    {
        order(USER, item(mouse, 1));
        payOrder(1);
        setStatus("APPROVED").andExpect(status().isOk());
        setStatus("DELIVERED").andExpect(status().isConflict());
        mvc.perform(put("/api/orders/1/cancel").with(as(USER))).andExpect(status().isOk());

        mvc.perform(get("/api/orders/1/history").with(as(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(4)))
                .andExpect(jsonPath("$[0].from").doesNotExist())
                .andExpect(jsonPath("$[0].to").value("NEW"))
                .andExpect(jsonPath("$[0].changedBy").value("CUSTOMER"))
                .andExpect(jsonPath("$[0].changedAt").isNotEmpty())
                .andExpect(jsonPath("$[2].from").value("PAID"))
                .andExpect(jsonPath("$[2].to").value("APPROVED"))
                .andExpect(jsonPath("$[2].changedBy").value("ADMIN"))
                .andExpect(jsonPath("$[2].changedById").value(3))
                .andExpect(jsonPath("$[3].to").value("CANCELLED"))
                .andExpect(jsonPath("$[3].changedById").value(1));
        // Customers don't learn which admin account it was
        mvc.perform(get("/api/orders/1/history").with(as(USER)))
                .andExpect(jsonPath("$[2].changedBy").value("ADMIN"))
                .andExpect(jsonPath("$[2].changedById").doesNotExist());
        mvc.perform(get("/api/orders/1/history").with(as(OTHER))).andExpect(status().isNotFound());
    }
}
