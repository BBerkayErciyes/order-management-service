package com.berkay.ordermanagementservice.repository;

import com.berkay.ordermanagementservice.entity.PaymentEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentEventRepository extends JpaRepository<PaymentEvent, String>
{
}
