package com.berkay.ordermanagementservice.service;

import com.berkay.ordermanagementservice.dto.OrderRequest;
import com.berkay.ordermanagementservice.dto.OrderResponse;
import com.berkay.ordermanagementservice.dto.PageResponse;
import com.berkay.ordermanagementservice.dto.StatusChangeResponse;
import com.berkay.ordermanagementservice.entity.Actor;
import com.berkay.ordermanagementservice.entity.Customer;
import com.berkay.ordermanagementservice.entity.Order;
import com.berkay.ordermanagementservice.entity.OrderItem;
import com.berkay.ordermanagementservice.entity.Product;
import com.berkay.ordermanagementservice.enums.OrderStatus;
import com.berkay.ordermanagementservice.enums.PaymentStatus;
import com.berkay.ordermanagementservice.exception.IdempotencyKeyReusedException;
import com.berkay.ordermanagementservice.exception.InvalidOrderStatusException;
import com.berkay.ordermanagementservice.exception.NotFoundException;
import com.berkay.ordermanagementservice.repository.CustomerRepository;
import com.berkay.ordermanagementservice.repository.OrderRepository;
import com.berkay.ordermanagementservice.repository.ProductRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class OrderService
{
    private static final Sort NEWEST_FIRST = Sort.by("id").descending();

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final CustomerRepository customerRepository;
    private final MockPaymentProvider paymentProvider;
    private final ProductCache productCache;
    private final AppMetrics metrics;
    private final Clock clock;

    public OrderService(OrderRepository orderRepository, ProductRepository productRepository, CustomerRepository customerRepository,
                        MockPaymentProvider paymentProvider, ProductCache productCache, AppMetrics metrics, Clock clock)
    {
        this.metrics = metrics;
        this.productCache = productCache;
        this.paymentProvider = paymentProvider;
        this.clock = clock;
        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
        this.customerRepository = customerRepository;
    }

    @Transactional
    public OrderResponse placeOrder(String email, String idempotencyKey, List<OrderRequest.Item> items)
    {
        // With a key, the lock makes a repeated request wait until the first one is done.
        Customer customer = (idempotencyKey == null ? customerRepository.findByEmail(email) : customerRepository.findByEmailForUpdate(email))
                .orElseThrow(() -> new NotFoundException("Customer not found."));

        // The same product may be listed twice
        Map<Long, Integer> quantities = new TreeMap<>();
        items.forEach(item -> quantities.merge(item.productId(), item.quantity(), Integer::sum));

        if (idempotencyKey != null)
        {
            Optional<Order> existing = orderRepository.findByCustomerIdAndIdempotencyKey(customer.getId(), idempotencyKey);
            if (existing.isPresent())
            {
                return repeat(existing.get(), quantities);
            }
        }

        Map<Long, Product> products = lockProducts(quantities.keySet());
        Order order = new Order(customer, idempotencyKey, paymentProvider.createPayment());
        quantities.forEach((productId, quantity) ->
        {
            Product product = products.get(productId);
            if (product == null || !product.isActive())
            {
                throw new NotFoundException("Product " + productId + " not found.");
            }
            product.removeStock(quantity);
            order.addItem(product, quantity);
        });
        metrics.orderChangedTo(order.getStatus());
        return OrderResponse.from(orderRepository.save(order));
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> getCustomerOrders(String email, int page, int size)
    {
        return PageResponse.from(orderRepository.findByCustomerEmail(email, PageRequest.of(page, size, NEWEST_FIRST)).map(OrderResponse::from));
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> getAllOrders(int page, int size)
    {
        return PageResponse.from(orderRepository.findAll(PageRequest.of(page, size, NEWEST_FIRST)).map(OrderResponse::from));
    }

    /** Someone else's order is reported as missing, so ids can't be probed. */
    @Transactional(readOnly = true)
    public OrderResponse getCustomerOrder(Long id, String email)
    {
        return OrderResponse.from(orderRepository.findByIdAndCustomerEmail(id, email).orElseThrow(() -> notFound(id)));
    }

    @Transactional(readOnly = true)
    public List<StatusChangeResponse> getHistory(Long id, String email, boolean admin)
    {
        Order order = (admin ? orderRepository.findById(id) : orderRepository.findByIdAndCustomerEmail(id, email))
                .orElseThrow(() -> notFound(id));
        return order.getStatusChanges().stream().map(change -> StatusChangeResponse.from(change, admin)).toList();
    }

    @Transactional
    public OrderResponse cancelOrder(Long id, String email)
    {
        Order order = lockOrder(id);
        if (!order.getCustomer().getEmail().equals(email))
        {
            throw notFound(id);
        }
        return changeStatus(order, OrderStatus.CANCELLED, Actor.customer(order.getCustomer()));
    }

    @Transactional
    public OrderResponse updateOrderStatus(Long id, OrderStatus status, String adminEmail)
    {
        if (!status.canBeSetByAdmin())
        {
            throw new InvalidOrderStatusException("Status " + status + " can't be set by hand.");
        }
        Customer admin = customerRepository.findByEmail(adminEmail).orElseThrow(() -> new NotFoundException("Customer not found."));
        return changeStatus(lockOrder(id), status, Actor.admin(admin));
    }

    /** Does nothing if the order was paid or cancelled in the meantime. */
    @Transactional
    public void expireOrder(Long id)
    {
        Order order = lockOrder(id);
        if (order.getStatus() == OrderStatus.NEW && order.getPayment().getDueAt().isBefore(clock.instant()))
        {
            changeStatus(order, OrderStatus.EXPIRED, Actor.SYSTEM);
        }
    }

    private static OrderResponse repeat(Order existing, Map<Long, Integer> quantities)
    {
        if (!existing.getQuantities().equals(quantities))
        {
            throw new IdempotencyKeyReusedException();
        }
        return OrderResponse.from(existing);
    }

    private OrderResponse changeStatus(Order order, OrderStatus status, Actor actor)
    {
        order.changeStatus(status, actor);
        metrics.orderChangedTo(status);
        if (order.getPayment() != null && order.getPayment().getStatus() == PaymentStatus.REFUND_DUE)
        {
            metrics.refundDue();
        }
        if (status.returnsStock())
        {
            returnStock(order);
        }
        return OrderResponse.from(order);
    }

    private void returnStock(Order order)
    {
        List<OrderItem> items = order.getOrderItems();
        Map<Long, Product> products = lockProducts(items.stream().map(item -> item.getProduct().getId()).toList());
        items.forEach(item -> products.get(item.getProduct().getId()).addStock(item.getQuantity()));
    }

    private Order lockOrder(Long id)
    {
        return orderRepository.findByIdForUpdate(id).orElseThrow(() -> notFound(id));
    }

    /** For changing the stock. */
    private Map<Long, Product> lockProducts(Collection<Long> ids)
    {
        productCache.evictAfterCommit(ids);
        return productRepository.findAllByIdForUpdate(ids).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
    }

    private static NotFoundException notFound(Long id)
    {
        return new NotFoundException("Order " + id + " not found.");
    }
}
