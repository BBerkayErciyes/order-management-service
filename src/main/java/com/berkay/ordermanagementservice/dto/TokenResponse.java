package com.berkay.ordermanagementservice.dto;

/** expiresIn is the lifetime of the access token in seconds. */
public record TokenResponse(String accessToken, String tokenType, long expiresIn, String refreshToken)
{
}
