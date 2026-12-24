package com.berkay.ordermanagementservice.util;

import com.berkay.ordermanagementservice.entity.Category;
import com.berkay.ordermanagementservice.entity.Customer;
import com.berkay.ordermanagementservice.entity.Product;
import com.berkay.ordermanagementservice.repository.CategoryRepository;
import com.berkay.ordermanagementservice.repository.CustomerRepository;
import com.berkay.ordermanagementservice.repository.ProductRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.util.Arrays;

/** Demo products and accounts for local use. Never active outside the dev profile. */
@Component
@Profile("dev")
public class DataSeeder implements CommandLineRunner
{

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final CustomerRepository customerRepository;
    private final PasswordEncoder passwordEncoder;


    public DataSeeder(ProductRepository productRepository, CategoryRepository categoryRepository, CustomerRepository customerRepository, PasswordEncoder passwordEncoder)
    {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.customerRepository = customerRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) throws Exception
    {
        if (productRepository.count() == 0 && categoryRepository.count() == 0)
        {
            Category computers = categoryRepository.save(new Category("Computers"));
            Category accessories = categoryRepository.save(new Category("Accessories"));
            Product p1 = new Product();
            p1.setName("Gaming Laptop");
            p1.setPrice(new BigDecimal(999));
            p1.setStockQuantity(10);
            p1.setCategory(computers);
            Product p2 = new Product();
            p2.setName("Wireless Mouse");
            p2.setPrice(new BigDecimal(30));
            p2.setStockQuantity(50);
            p2.setCategory(accessories);
            productRepository.saveAll(Arrays.asList(p1, p2));
        }

        if (customerRepository.count() == 0)
        {
            Customer customer = new Customer();
            customer.setFirstName("John");
            customer.setLastName("Derek");
            customer.setEmail("customer@test.com");
            customer.setPhone("555-123-4567");
            customer.setPassword(passwordEncoder.encode("123456"));
            customer.setRole("ROLE_USER");
            customerRepository.save(customer);
            System.out.println("--- DEMO NEW CUSTOMER ---");


            Customer admin = new Customer();
            admin.setFirstName("Jack");
            admin.setLastName("Johnson");
            admin.setEmail("admin@test.com");
            admin.setPhone("555-999-9999");
            admin.setPassword(passwordEncoder.encode("admin123"));
            admin.setRole("ROLE_ADMIN");
            customerRepository.save(admin);
            System.out.println("--- DEMO NEW ADMIN ---");
        }
    }
}