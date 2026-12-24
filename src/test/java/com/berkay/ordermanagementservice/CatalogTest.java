package com.berkay.ordermanagementservice;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CatalogTest extends IntegrationTest
{
    @BeforeEach
    void setUp()
    {
        createCustomer(USER, "ROLE_USER");
        createCustomer(ADMIN, "ROLE_ADMIN");
        jdbc.update("INSERT INTO categories (name) VALUES ('Computers'), ('Accessories')");
        jdbc.update("""
                INSERT INTO products (name, price, stock_quantity, category_id) VALUES
                    ('Laptop', 999, 5, 1), ('Desktop', 799, 0, 1), ('Mouse', 30, 9, 2), ('100% wool pad', 15, 3, 2), ('Gift card', 50, 1, NULL)""");
    }

    private void expectNames(String query, String... names) throws Exception
    {
        mvc.perform(get("/api/products" + query).with(as(USER)))
                .andExpect(status().isOk())
                .andExpect(names.length == 0 ? jsonPath("$.content", hasSize(0)) : jsonPath("$.content[*].name", contains(names)));
    }

    private ResultActions category(String name) throws Exception
    {
        return mvc.perform(post("/api/categories").with(as(ADMIN)).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"" + name + "\"}"));
    }

    @Test
    void filtersCanBeCombined() throws Exception
    {
        expectNames("?categoryId=1", "Laptop", "Desktop");
        expectNames("?categoryId=1&inStock=true", "Laptop");
        expectNames("?inStock=false", "Desktop");
        expectNames("?minPrice=30&maxPrice=799", "Desktop", "Mouse", "Gift card");
        expectNames("?name=TOP&maxPrice=800", "Desktop");
        expectNames("?categoryId=99");
    }

    @Test
    void searchTreatsWildcardsAsText() throws Exception
    {
        mvc.perform(get("/api/products").param("name", "0%").with(as(USER))).andExpect(jsonPath("$.content[*].name", contains("100% wool pad")));
        mvc.perform(get("/api/products").param("name", "%o").with(as(USER))).andExpect(jsonPath("$.content", hasSize(0)));
        expectNames("?name=_");
    }

    @Test
    void sorts() throws Exception
    {
        expectNames("?sort=PRICE_ASC&size=2", "100% wool pad", "Mouse");
        expectNames("?sort=PRICE_ASC&size=2&page=1", "Gift card", "Desktop");
        expectNames("?sort=PRICE_DESC&size=2", "Laptop", "Desktop");
        expectNames("?sort=NAME&categoryId=1", "Desktop", "Laptop");
        jdbc.update("UPDATE products SET name = 'laptop' WHERE name = 'Laptop'");
        expectNames("?sort=NAME", "100% wool pad", "Desktop", "Gift card", "laptop", "Mouse");
        expectNames("?sort=NEWEST&size=1", "Gift card");
    }

    @Test
    void rejectsBadFilters() throws Exception
    {
        mvc.perform(get("/api/products?sort=password").with(as(USER))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/products?minPrice=-1").with(as(USER))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("minPrice"));
        mvc.perform(get("/api/products?minPrice=abc").with(as(USER))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("has the wrong format"));
    }

    @Test
    void adminManagesCategories() throws Exception
    {
        category("Books").andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(3));
        category("BOOKS").andExpect(status().isConflict());
        category(" ").andExpect(status().isBadRequest());
        mvc.perform(put("/api/categories/3").with(as(ADMIN)).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"books\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/categories").with(as(USER))).andExpect(jsonPath("$[*].name", contains("Accessories", "books", "Computers")));
        mvc.perform(delete("/api/categories/3").with(as(ADMIN))).andExpect(status().isNoContent());
        mvc.perform(delete("/api/categories/3").with(as(ADMIN))).andExpect(status().isNotFound());
        mvc.perform(delete("/api/categories/1").with(as(USER))).andExpect(status().isForbidden());
    }

    @Test
    void categoryWithProductsOnSaleCannotBeDeleted() throws Exception
    {
        mvc.perform(delete("/api/categories/2").with(as(ADMIN))).andExpect(status().isConflict());
        jdbc.update("UPDATE products SET active = false WHERE category_id = 2");
        mvc.perform(delete("/api/categories/2").with(as(ADMIN))).andExpect(status().isNoContent());
    }

    @Test
    void productsCarryTheirCategory() throws Exception
    {
        mvc.perform(post("/api/products").with(as(ADMIN)).contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Keyboard","price":80,"stockQuantity":1,"categoryId":2}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.category.name").value("Accessories"));
        mvc.perform(put("/api/products/6").with(as(ADMIN)).contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Keyboard","price":80}"""))
                .andExpect(jsonPath("$.category").isEmpty());
        mvc.perform(post("/api/products").with(as(ADMIN)).contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Keyboard","price":80,"stockQuantity":1,"categoryId":99}"""))
                .andExpect(status().isNotFound());
    }

    @Test
    void postgresUsesTheIndexes()
    {
        jdbc.update("""
                INSERT INTO products (name, price, stock_quantity, category_id)
                SELECT 'Item ' || md5(i::text), i % 5000, 1, 1 + i % 2 FROM generate_series(1, 20000) i""");
        // VACUUM also empties the pending list of the trigram index, as autovacuum would
        jdbc.execute("VACUUM ANALYZE products");

        assertThat(plan("active ORDER BY price, id LIMIT 20")).contains("idx_products_price");
        assertThat(plan("active ORDER BY price DESC, id DESC LIMIT 20")).contains("idx_products_price");
        assertThat(plan("active ORDER BY lower(name), id LIMIT 20")).contains("idx_products_name");
        assertThat(plan("active AND category_id = 1 AND price BETWEEN 100 AND 110 ORDER BY price, id LIMIT 20")).contains("idx_products_category_price");
        // The count for the page info has to find every match
        assertThat(explain("SELECT count(*) FROM products WHERE active AND lower(name) LIKE '%abcde%'")).contains("idx_products_name_search");
    }

    private String plan(String condition)
    {
        return explain("SELECT * FROM products WHERE " + condition);
    }

    private String explain(String sql)
    {
        return String.join("\n", jdbc.queryForList("EXPLAIN " + sql, String.class));
    }
}
