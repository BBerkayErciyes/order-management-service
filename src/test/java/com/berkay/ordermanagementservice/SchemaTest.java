package com.berkay.ordermanagementservice;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SchemaTest extends IntegrationTest
{
    @Test
    void flywayMigrationsApplyAndMatchTheEntities()
    {
        Integer failed = jdbc.queryForObject("SELECT count(*) FROM flyway_schema_history WHERE NOT success", Integer.class);
        assertThat(failed).isZero();
    }

    @Test
    void databaseRejectsNegativeStock()
    {
        assertThatThrownBy(() -> jdbc.update("INSERT INTO products (name, price, stock_quantity) VALUES ('X', 1, -1)"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
