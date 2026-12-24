package com.berkay.ordermanagementservice;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ProductApiTest extends IntegrationTest
{
    @BeforeEach
    void setUp()
    {
        createCustomer(USER, "ROLE_USER");
        createCustomer(ADMIN, "ROLE_ADMIN");
    }

    @Test
    void adminCreatesUpdatesAndDeletes() throws Exception
    {
        mvc.perform(post("/api/products").with(as(ADMIN)).contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Laptop","price":999.90,"stockQuantity":5}"""))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/products/1"));
        mvc.perform(put("/api/products/1").with(as(ADMIN)).contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Laptop 2","price":899,"stockQuantity":7}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Laptop 2"));
        mvc.perform(get("/api/products/1").with(as(USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQuantity").value(7));
        mvc.perform(delete("/api/products/1").with(as(ADMIN))).andExpect(status().isNoContent());
        mvc.perform(get("/api/products/1").with(as(USER)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
        mvc.perform(delete("/api/products/1").with(as(ADMIN))).andExpect(status().isNotFound());
    }

    @Test
    void orderedProductCanBeDeletedAndTheOrderKeepsItsName() throws Exception
    {
        long id = createProduct("Mouse", "30", 5);
        mvc.perform(post("/api/orders").with(as(USER)).contentType(MediaType.APPLICATION_JSON).content("""
                {"items":[{"productId":%d,"quantity":1}]}""".formatted(id))).andExpect(status().isCreated());

        mvc.perform(delete("/api/products/" + id).with(as(ADMIN))).andExpect(status().isNoContent());

        mvc.perform(get("/api/products").with(as(USER))).andExpect(jsonPath("$.content", hasSize(0)));
        mvc.perform(get("/api/orders/1").with(as(USER))).andExpect(jsonPath("$.items[0].productName").value("Mouse"));
        mvc.perform(put("/api/orders/1/cancel").with(as(USER))).andExpect(status().isOk());
        assertThat(stockOf(id)).isEqualTo(5);
    }

    @Test
    void listsAndSearchesInPages() throws Exception
    {
        createProduct("Gaming Laptop", "999", 1);
        createProduct("Mouse", "30", 1);
        createProduct("Office laptop", "500", 1);

        mvc.perform(get("/api/products?page=1&size=2").with(as(USER)))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));
        mvc.perform(get("/api/products/search?name=LAPTOP").with(as(USER)))
                .andExpect(jsonPath("$.content", hasSize(2)));
    }

    @Test
    void rejectsBadInput() throws Exception
    {
        mvc.perform(get("/api/products?size=1000").with(as(USER)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors[0].field").value("size"));
        mvc.perform(get("/api/products/abc").with(as(USER))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/products").with(as(ADMIN)).contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":" ","price":-1,"stockQuantity":-1}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasSize(3)));
        mvc.perform(post("/api/products").with(as(ADMIN)).contentType(MediaType.APPLICATION_JSON).content("{oops"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void textThatPostgresCannotStoreIsABadRequest() throws Exception
    {
        mvc.perform(get("/api/products/search").param("name", "a\0b").with(as(USER)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
        mvc.perform(post("/api/products").with(as(ADMIN)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"a\\u0000b\",\"price\":1,\"stockQuantity\":1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void updateWithoutStockLeavesTheStockAlone() throws Exception
    {
        long id = createProduct("Mouse", "30", 5);
        mvc.perform(put("/api/products/" + id).with(as(ADMIN)).contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Mouse","price":25}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.price").value(25))
                .andExpect(jsonPath("$.stockQuantity").value(5));
    }
}
