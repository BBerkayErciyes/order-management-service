package com.berkay.ordermanagementservice.dto;

import com.berkay.ordermanagementservice.entity.Customer;

public record CustomerResponse(Long id, String firstName, String lastName, String email, String phone, String role)
{
    public static CustomerResponse from(Customer customer)
    {
        return new CustomerResponse(customer.getId(), customer.getFirstName(), customer.getLastName(),
                customer.getEmail(), customer.getPhone(), customer.getRole());
    }
}
