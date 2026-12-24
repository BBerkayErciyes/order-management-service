package com.berkay.ordermanagementservice.repository;

import com.berkay.ordermanagementservice.entity.Order;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long>
{
    Page<Order> findByCustomerEmail(String email, Pageable pageable);

    Optional<Order> findByIdAndCustomerEmail(Long id, String email);

    Optional<Order> findByCustomerIdAndIdempotencyKey(Long customerId, String idempotencyKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.id = :id")
    Optional<Order> findByIdForUpdate(Long id);

    /** Only the id: loading the order before it is locked could leave old values in memory. */
    @Query("select o.id from Order o where o.payment.reference = :reference")
    Optional<Long> findIdByPaymentReference(String reference);

    @Query("select o.totalPrice from Order o where o.payment.reference = :reference")
    Optional<BigDecimal> findTotalByPaymentReference(String reference);

    @Query("select o.id from Order o where o.status = OrderStatus.NEW and o.payment.dueAt < :time order by o.payment.dueAt")
    List<Long> findUnpaidDueBefore(Instant time, Limit limit);
}
