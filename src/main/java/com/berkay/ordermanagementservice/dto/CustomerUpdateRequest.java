package com.berkay.ordermanagementservice.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Fields left out (null) keep their current value. */
public record CustomerUpdateRequest(
        @Pattern(regexp = NOT_BLANK, message = "must not be blank") @Size(max = 100) String firstName,
        @Pattern(regexp = NOT_BLANK, message = "must not be blank") @Size(max = 100) String lastName,
        @Pattern(regexp = PHONE, message = "must be a valid phone number") String phone)
{
    static final String PHONE = "\\+?[0-9][0-9 ()-]{5,28}";
    private static final String NOT_BLANK = "(?s).*\\S.*";
}
