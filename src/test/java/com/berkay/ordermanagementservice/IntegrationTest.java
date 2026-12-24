package com.berkay.ordermanagementservice;

import com.berkay.ordermanagementservice.service.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.postgresql.PostgreSQLContainer;
import java.math.BigDecimal;

/** Runs the whole app against one PostgreSQL container shared by all integration tests. */
@Tag("integration")
@SpringBootTest(properties = "app.jwt.secret=" + IntegrationTest.JWT_SECRET)
@AutoConfigureMockMvc
public abstract class IntegrationTest
{
    /** Test-only key. */
    protected static final String JWT_SECRET = "dGVzdC1vbmx5LWtleS10ZXN0LW9ubHkta2V5LTEyMzQ1Njc4";
    protected static final String USER = "user@example.com";
    protected static final String ADMIN = "admin@example.com";
    protected static final String PASSWORD = "correct-horse";

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    static
    {
        POSTGRES.start();
    }

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @BeforeEach
    void cleanDatabase()
    {
        jdbc.execute("TRUNCATE login_sessions, order_items, orders, products, customers RESTART IDENTITY");
    }

    protected void createCustomer(String email, String role)
    {
        jdbc.update("INSERT INTO customers (first_name, last_name, email, password, role) VALUES ('Test', 'Person', ?, ?, ?)",
                email, passwordEncoder.encode(PASSWORD), role);
    }

    protected long createProduct(String name, String price, int stock)
    {
        return jdbc.queryForObject("INSERT INTO products (name, price, stock_quantity) VALUES (?, ?, ?) RETURNING id",
                Long.class, name, new BigDecimal(price), stock);
    }

    protected int stockOf(long productId)
    {
        return jdbc.queryForObject("SELECT stock_quantity FROM products WHERE id = ?", Integer.class, productId);
    }

    /** Adds a real token, so the request goes through the JWT filter. */
    protected RequestPostProcessor as(String email)
    {
        return request ->
        {
            request.addHeader("Authorization", "Bearer " + jwtService.generateToken(email));
            return request;
        };
    }
}
