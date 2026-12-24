package com.berkay.ordermanagementservice.controller;

import com.berkay.ordermanagementservice.dto.CustomerResponse;
import com.berkay.ordermanagementservice.dto.CustomerUpdateRequest;
import com.berkay.ordermanagementservice.service.CustomerService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import java.security.Principal;

@RestController
@RequestMapping("/api/customers")
public class CustomerController
{
    private final CustomerService customerService;

    public CustomerController(CustomerService customerService)
    {
        this.customerService = customerService;
    }

    @GetMapping("/me")
    public CustomerResponse getMyProfile(Principal principal)
    {
        return customerService.getProfile(principal.getName());
    }

    @PutMapping("/me")
    public CustomerResponse updateMyProfile(Principal principal, @Valid @RequestBody CustomerUpdateRequest request)
    {
        return customerService.updateProfile(principal.getName(), request);
    }
}
