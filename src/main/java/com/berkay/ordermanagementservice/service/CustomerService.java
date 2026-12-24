package com.berkay.ordermanagementservice.service;

import com.berkay.ordermanagementservice.dto.CustomerResponse;
import com.berkay.ordermanagementservice.dto.CustomerUpdateRequest;
import com.berkay.ordermanagementservice.entity.Customer;
import com.berkay.ordermanagementservice.exception.NotFoundException;
import com.berkay.ordermanagementservice.repository.CustomerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerService
{
    private final CustomerRepository customerRepository;

    public CustomerService(CustomerRepository customerRepository)
    {
        this.customerRepository = customerRepository;
    }

    @Transactional(readOnly = true)
    public CustomerResponse getProfile(String email)
    {
        return CustomerResponse.from(findByEmail(email));
    }

    @Transactional
    public CustomerResponse updateProfile(String email, CustomerUpdateRequest request)
    {
        Customer customer = findByEmail(email);
        if (request.firstName() != null)
            customer.setFirstName(request.firstName());

        if (request.lastName() != null)
            customer.setLastName(request.lastName());

        if (request.phone() != null)
            customer.setPhone(request.phone());

        return CustomerResponse.from(customer);
    }

    private Customer findByEmail(String email)
    {
        return customerRepository.findByEmail(email).orElseThrow(() -> new NotFoundException("Customer not found."));
    }
}
