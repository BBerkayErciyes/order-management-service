package com.berkay.ordermanagementservice.service;

import com.berkay.ordermanagementservice.dto.OrderRequest.Item;
import com.berkay.ordermanagementservice.dto.OrderResponse;
import com.berkay.ordermanagementservice.entity.Customer;
import com.berkay.ordermanagementservice.entity.Order;
import com.berkay.ordermanagementservice.entity.Product;
import com.berkay.ordermanagementservice.enums.OrderStatus;
import com.berkay.ordermanagementservice.exception.InsufficientStockException;
import com.berkay.ordermanagementservice.exception.InvalidOrderStatusException;
import com.berkay.ordermanagementservice.exception.NotFoundException;
import com.berkay.ordermanagementservice.repository.CustomerRepository;
import com.berkay.ordermanagementservice.repository.OrderRepository;
import com.berkay.ordermanagementservice.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest
{
    private static final String EMAIL = "a@example.com";

    @Mock
    private OrderRepository orders;
    @Mock
    private ProductRepository products;
    @Mock
    private CustomerRepository customers;
    @Mock
    private MockPaymentProvider paymentProvider;
    @Mock
    private AppMetrics metrics;
    @Mock
    private ProductCache productCache;
    @Mock
    private Clock clock;
    @InjectMocks
    private OrderService service;

    private final Customer customer = new Customer();
    private final Product laptop = product(1L, "Laptop", "999.90", 5);
    private final Product mouse = product(2L, "Mouse", "30.00", 5);

    @BeforeEach
    void setUp()
    {
        customer.setId(7L);
        customer.setEmail(EMAIL);
        lenient().when(customers.findByEmail(EMAIL)).thenReturn(Optional.of(customer));
        lenient().when(products.findAllByIdForUpdate(anyCollection())).thenReturn(List.of(laptop, mouse));
        lenient().when(orders.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void addsUpItemsAndMergesDuplicates()
    {
        OrderResponse order = service.placeOrder(EMAIL, null, List.of(new Item(2L, 1), new Item(1L, 2), new Item(2L, 3)));

        assertThat(order.totalPrice()).isEqualByComparingTo("2119.80");
        assertThat(order.items()).hasSize(2);
        assertThat(order.status()).isEqualTo(OrderStatus.NEW);
        assertThat(laptop.getStockQuantity()).isEqualTo(3);
        assertThat(mouse.getStockQuantity()).isEqualTo(1);
    }

    @Test
    void duplicatesCountTogetherAgainstStock()
    {
        assertThatThrownBy(() -> service.placeOrder(EMAIL, null, List.of(new Item(1L, 3), new Item(1L, 3))))
                .isInstanceOf(InsufficientStockException.class);
        verify(orders, never()).save(any());
    }

    @Test
    void unknownOrDeletedProductIsNotFound()
    {
        assertThatThrownBy(() -> service.placeOrder(EMAIL, null, List.of(new Item(99L, 1)))).isInstanceOf(NotFoundException.class);
        mouse.setActive(false);
        assertThatThrownBy(() -> service.placeOrder(EMAIL, null, List.of(new Item(2L, 1)))).isInstanceOf(NotFoundException.class);
    }

    @Test
    void cancelReturnsStockOnce()
    {
        Order order = new Order(customer, null, null);
        order.addItem(laptop, 2);
        when(orders.findByIdForUpdate(1L)).thenReturn(Optional.of(order));

        assertThat(service.cancelOrder(1L, EMAIL).status()).isEqualTo(OrderStatus.CANCELLED);
        assertThatThrownBy(() -> service.cancelOrder(1L, EMAIL)).isInstanceOf(InvalidOrderStatusException.class);
        assertThat(laptop.getStockQuantity()).isEqualTo(7);
    }

    @Test
    void cannotCancelSomeoneElsesOrder()
    {
        when(orders.findByIdForUpdate(1L)).thenReturn(Optional.of(new Order(customer, null, null)));
        assertThatThrownBy(() -> service.cancelOrder(1L, "b@example.com")).isInstanceOf(NotFoundException.class);
    }

    private static Product product(Long id, String name, String price, int stock)
    {
        Product product = new Product();
        product.setId(id);
        product.setName(name);
        product.setPrice(new BigDecimal(price));
        product.setStockQuantity(stock);
        return product;
    }
}
