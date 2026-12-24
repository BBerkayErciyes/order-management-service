package com.berkay.ordermanagementservice.dto;

/** expiresIn is in seconds. */
public record TokenResponse(String accessToken, String tokenType, long expiresIn)
{
}
